package com.example.data.remote

import android.annotation.SuppressLint
import android.content.Context
import com.example.core.OperationType
import com.example.core.Taxonomy
import com.example.core.ensureFirebaseInitialized
import com.example.core.handleFirestoreError
import com.example.data.local.BookmarkEntity
import com.example.data.local.FlashcardEntity
import com.example.data.local.FlashcardReviewEntity
import com.example.data.local.ImportJobEntity
import com.example.data.local.ImportType
import com.example.data.local.McqEntity
import com.example.data.local.MistakeRecordEntity
import com.example.data.local.NoteEntity
import com.example.data.local.QuizAttemptEntity
import com.example.data.local.decodeAnswersMap
import com.example.data.local.decodeStringList
import com.example.data.local.sanitizeDocId
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.WriteBatch
import com.google.firebase.firestore.firestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Date
import java.util.UUID

class FirestoreRepository(
    private val db: FirebaseFirestore?,
    private val auth: FirebaseAuth?
) {
    constructor(context: Context) : this(
        db = resolveFirestoreOrNull(context),
        auth = resolveAuthOrNull(context)
    )

    companion object {
        private const val MAX_WRITE_BATCH_OPS = 450
        private const val WHERE_IN_LIMIT = 30

        @SuppressLint("DiscouragedApi")
        private fun resolveFirestoreOrNull(context: Context): FirebaseFirestore? {
            if (!ensureFirebaseInitialized(context)) return null
            return try {
                val appCtx = context.applicationContext ?: context
                val resId = appCtx.resources.getIdentifier(
                    "firestore_database_id",
                    "string",
                    appCtx.packageName
                )
                val dbId = if (resId != 0) appCtx.getString(resId) else ""
                if (dbId.isNotBlank()) FirebaseFirestore.getInstance(dbId) else Firebase.firestore
            } catch (_: Exception) {
                null
            }
        }

        private fun resolveAuthOrNull(context: Context): FirebaseAuth? {
            if (!ensureFirebaseInitialized(context)) return null
            return try {
                Firebase.auth
            } catch (_: Exception) {
                null
            }
        }
    }

    val isFirebaseAvailable: Boolean
        get() = db != null && auth != null

    private val estimate = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE

    private fun requireDb(): FirebaseFirestore {
        return db ?: throw IllegalStateException("Firebase कॉन्फ़िगरेशन (google-services.json) आवश्यक है।")
    }

    private fun requireAuth(): FirebaseAuth {
        return auth ?: throw IllegalStateException("Firebase कॉन्फ़िगरेशन (google-services.json) आवश्यक है।")
    }

    suspend fun ensureUserProfile(activeSessionId: String? = null): Result<Unit> {
        val firestore = db ?: return Result.success(Unit)
        val user = auth?.currentUser
            ?: return Result.failure(IllegalStateException("उपयोगकर्ता साइन-इन नहीं है।"))
        val uid = user.uid
        val path = "users/$uid"
        return try {
            val docRef = firestore.collection("users").document(uid)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "displayName" to (user.displayName?.takeIf { it.isNotBlank() } ?: "विजेता अभ्यर्थी"),
                    "email" to user.email.orEmpty(),
                    "photoUrl" to (user.photoUrl?.toString().orEmpty()),
                    "totalSolved" to 0L,
                    "totalCorrect" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!activeSessionId.isNullOrBlank()) {
                    payload["activeSessionId"] = activeSessionId.take(128)
                }
                docRef.set(payload).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "displayName" to (user.displayName?.takeIf { it.isNotBlank() }
                        ?: snap.getString("displayName") ?: "विजेता अभ्यर्थी"),
                    "email" to (user.email ?: snap.getString("email").orEmpty()),
                    "photoUrl" to (user.photoUrl?.toString() ?: snap.getString("photoUrl").orEmpty()),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!activeSessionId.isNullOrBlank()) {
                    updates["activeSessionId"] = activeSessionId.take(128)
                }
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserSettingsOnCloud(
        targetExams: List<String>? = null,
        dailyGoal: Int? = null,
        positiveMarks: Double? = null,
        negativeMarks: Double? = null,
        activeSessionId: String? = null
    ): Result<Unit> {
        val firestore = db ?: return Result.success(Unit)
        val uid = auth?.currentUser?.uid ?: return Result.success(Unit)
        val path = "users/$uid"
        return try {
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            if (targetExams != null) updates["targetExams"] = targetExams.take(12)
            if (dailyGoal != null) updates["dailyGoal"] = dailyGoal.coerceIn(10, 200).toLong()
            if (positiveMarks != null) updates["positiveMarks"] = positiveMarks.coerceIn(0.5, 10.0)
            if (negativeMarks != null) updates["negativeMarks"] = negativeMarks.coerceIn(0.0, 10.0)
            if (!activeSessionId.isNullOrBlank()) updates["activeSessionId"] = activeSessionId.take(128)
            firestore.document(path).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteUserAccountAndCloudData(): Result<Unit> {
        val firestore = db
        val firebaseAuth = auth
        val user = firebaseAuth?.currentUser
        if (firestore == null || user == null) {
            return Result.success(Unit)
        }
        val uid = user.uid
        return try {
            val userDocRef = firestore.collection("users").document(uid)
            val subcollections = listOf("quiz_attempts", "mistakes", "bookmarks", "flashcard_reviews")
            val deleteOps = mutableListOf<(WriteBatch) -> Unit>()
            for (sub in subcollections) {
                val snap = userDocRef.collection(sub).limit(400).get().await()
                for (doc in snap.documents) {
                    val ref = doc.reference
                    deleteOps.add { batch -> batch.delete(ref) }
                }
            }
            deleteOps.add { batch -> batch.delete(userDocRef) }
            commitBatchOpsWithRetry(firestore, deleteOps)
            user.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$uid")
            Result.failure(e)
        }
    }

    /**
     * Checks Firebase Auth Custom Claim (`admin == true`) first, then protected `/admins/{uid}` marker doc.
     * No hardcoded email bypasses exist in client or security rules.
     */
    suspend fun checkIsAdmin(): Boolean {
        val firebaseAuth = auth ?: return false
        val user = firebaseAuth.currentUser ?: return false
        return try {
            val tokenClaims = runCatching { user.getIdToken(false).await().claims }.getOrNull()
            if (tokenClaims?.get("admin") == true) return true
            val firestore = db ?: return false
            firestore.collection("admins").document(user.uid).get().await().exists()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "admins/${user.uid}")
            false
        }
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val firestore = db
        if (firestore == null || userId == "offline_demo_user") {
            emit(UserProfile(userId = userId, displayName = "विजेता अभ्यर्थी (ऑफ़लाइन डेमो)"))
            return@flow
        }
        val path = "users/$userId"
        emitAll(
            firestore.collection("users").document(userId)
                .snapshots()
                .map { it.toObject(UserProfile::class.java, estimate) }
                .catch { error ->
                    unwrapAndLog(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    /**
     * Delta cursor pagination for `published_content`: fetches only APPROVED documents updated after [since]
     * in bounded pages of [pageSize] (<= 200), persisting each page via [onPage] and returning the highest cursor.
     */
    suspend fun syncPublishedContentDelta(
        since: Timestamp?,
        pageSize: Int = 200,
        onPage: suspend (List<PublishedContent>, Timestamp?) -> Unit
    ): Result<Timestamp?> {
        val firestore = db ?: return Result.success(since)
        if (auth?.currentUser == null) return Result.success(since)
        val boundedPageSize = pageSize.coerceIn(20, 200)
        var cursor = since
        return try {
            while (true) {
                var query: Query = firestore.collection("published_content")
                    .whereEqualTo("status", "APPROVED")
                if (cursor != null) {
                    query = query.whereGreaterThan("updatedAt", cursor)
                }
                query = query.orderBy("updatedAt", Query.Direction.ASCENDING)
                    .limit(boundedPageSize.toLong())

                val snap = query.get().await()
                if (snap.isEmpty) break

                val items = snap.toObjects(PublishedContent::class.java, estimate)
                val maxUpdatedAt = snap.documents
                    .mapNotNull { it.getTimestamp("updatedAt") }
                    .maxWithOrNull(compareBy<Timestamp> { it.seconds }.thenBy { it.nanoseconds })

                if (items.isNotEmpty()) {
                    onPage(items, maxUpdatedAt)
                }

                if (maxUpdatedAt != null && (cursor == null || compareTimestamps(maxUpdatedAt, cursor) > 0)) {
                    cursor = maxUpdatedAt
                } else {
                    break
                }

                if (snap.size() < boundedPageSize) break
            }
            Result.success(cursor)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "published_content")
            Result.failure(e)
        }
    }

    /**
     * Bounded real-time listener for newly approved/updated items strictly after [since].
     */
    fun observePublishedContentDeltaTail(
        since: Timestamp?,
        tailLimit: Long = 100L
    ): Flow<Pair<List<PublishedContent>, Timestamp?>> = flow {
        val firestore = db
        if (firestore == null || auth?.currentUser == null) {
            emit(emptyList<PublishedContent>() to since)
            return@flow
        }
        var query: Query = firestore.collection("published_content")
            .whereEqualTo("status", "APPROVED")
        if (since != null) {
            query = query.whereGreaterThan("updatedAt", since)
        }
        query = query.orderBy("updatedAt", Query.Direction.ASCENDING)
            .limit(tailLimit.coerceIn(10L, 200L))

        emitAll(
            query.snapshots()
                .map { snap ->
                    val items = snap.toObjects(PublishedContent::class.java, estimate)
                    val maxTs = snap.documents
                        .mapNotNull { it.getTimestamp("updatedAt") }
                        .maxWithOrNull(compareBy<Timestamp> { it.seconds }.thenBy { it.nanoseconds })
                    items to maxTs
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, "published_content", auth?.currentUser?.uid.orEmpty())
                    throw error
                }
        )
    }

    // --- Batched User Progress Sync & Reconciliation ---

    suspend fun fetchRemoteQuizAttempts(userId: String): Result<List<QuizAttempt>> {
        val firestore = db ?: return Result.success(emptyList())
        if (auth?.currentUser?.uid != userId) return Result.success(emptyList())
        val path = "users/$userId/quiz_attempts"
        return try {
            val docs = firestore.collection(path)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(500)
                .get()
                .await()
            Result.success(docs.toObjects(QuizAttempt::class.java, estimate))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun fetchRemoteMistakes(userId: String): Result<List<MistakeRecord>> {
        val firestore = db ?: return Result.success(emptyList())
        if (auth?.currentUser?.uid != userId) return Result.success(emptyList())
        val path = "users/$userId/mistakes"
        return try {
            val docs = firestore.collection(path)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(1000)
                .get()
                .await()
            Result.success(docs.toObjects(MistakeRecord::class.java, estimate))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun fetchRemoteBookmarks(userId: String): Result<List<BookmarkRecord>> {
        val firestore = db ?: return Result.success(emptyList())
        if (auth?.currentUser?.uid != userId) return Result.success(emptyList())
        val path = "users/$userId/bookmarks"
        return try {
            val docs = firestore.collection(path)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(1000)
                .get()
                .await()
            Result.success(docs.toObjects(BookmarkRecord::class.java, estimate))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun fetchRemoteFlashcardReviews(userId: String): Result<List<FlashcardReview>> {
        val firestore = db ?: return Result.success(emptyList())
        if (auth?.currentUser?.uid != userId) return Result.success(emptyList())
        val path = "users/$userId/flashcard_reviews"
        return try {
            val docs = firestore.collection(path)
                .limit(2000)
                .get()
                .await()
            Result.success(docs.toObjects(FlashcardReview::class.java, estimate))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    private suspend fun fetchExistingDocsMap(
        colRef: com.google.firebase.firestore.CollectionReference,
        docIds: List<String>
    ): Map<String, DocumentSnapshot> {
        if (docIds.isEmpty()) return emptyMap()
        val result = HashMap<String, DocumentSnapshot>(docIds.size)
        for (chunk in docIds.distinct().chunked(WHERE_IN_LIMIT)) {
            val snap = colRef.whereIn(FieldPath.documentId(), chunk).get().await()
            for (doc in snap.documents) {
                result[doc.id] = doc
            }
        }
        return result
    }

    suspend fun syncCompletedQuizAndMistakesBatched(
        uid: String,
        attempt: QuizAttemptEntity,
        mistakes: List<MistakeRecordEntity>
    ): Result<Pair<Boolean, List<String>>> {
        val firestore = db ?: return Result.success(false to emptyList())
        if (auth?.currentUser?.uid != uid) return Result.failure(IllegalStateException("Sign in required"))
        return try {
            ensureUserProfile()

            val attemptsCol = firestore.collection("users").document(uid).collection("quiz_attempts")
            val attemptRef = attemptsCol.document(sanitizeDocId(attempt.id))
            val remoteAttemptSnap = attemptRef.get().await()
            val remoteCompleted = remoteAttemptSnap.exists() && remoteAttemptSnap.getString("status") == "COMPLETED"

            val mistakesCol = firestore.collection("users").document(uid).collection("mistakes")
            val existingMistakes = fetchExistingDocsMap(mistakesCol, mistakes.map { it.remoteDocId })

            val ops = mutableListOf<(WriteBatch) -> Unit>()
            var attemptWritten = remoteCompleted

            if (!remoteCompleted) {
                val answersLong = decodeAnswersMap(attempt.answersJson)
                val markedIds = decodeStringList(attempt.markedIdsJson)
                val qIds = decodeStringList(attempt.questionIdsJson)
                if (remoteAttemptSnap.exists()) {
                    ops.add { batch ->
                        batch.update(
                            attemptRef,
                            mapOf(
                                "answers" to answersLong,
                                "markedIds" to markedIds,
                                "currentIndex" to attempt.currentIndex,
                                "remainingSeconds" to attempt.remainingSeconds.coerceAtLeast(0L),
                                "status" to "COMPLETED",
                                "score" to attempt.score,
                                "netScore" to attempt.netScore,
                                "maxScore" to attempt.maxScore,
                                "positiveMarks" to attempt.positiveMarks,
                                "negativeMarks" to attempt.negativeMarks,
                                "correctCount" to attempt.correctCount,
                                "incorrectCount" to attempt.incorrectCount,
                                "skippedCount" to attempt.skippedCount,
                                "timeConsumedSeconds" to attempt.timeConsumedSeconds,
                                "completedAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                } else {
                    ops.add { batch ->
                        batch.set(
                            attemptRef,
                            mapOf(
                                "userId" to uid,
                                "subjectId" to (Taxonomy.normalizeSubjectId(attempt.subjectId) ?: "samanya_gyan"),
                                "topicHi" to attempt.topicHi.take(200).ifBlank { "मिश्रित अभ्यास" },
                                "setIndex" to attempt.setIndex,
                                "mode" to attempt.mode,
                                "questionIds" to qIds,
                                "answers" to answersLong,
                                "markedIds" to markedIds,
                                "currentIndex" to attempt.currentIndex.coerceIn(0L, (qIds.size - 1).coerceAtLeast(0).toLong()),
                                "remainingSeconds" to attempt.remainingSeconds.coerceAtLeast(0L),
                                "durationSeconds" to attempt.durationSeconds.coerceAtLeast(1L),
                                "status" to "COMPLETED",
                                "score" to attempt.score,
                                "netScore" to attempt.netScore,
                                "maxScore" to attempt.maxScore,
                                "positiveMarks" to attempt.positiveMarks,
                                "negativeMarks" to attempt.negativeMarks,
                                "correctCount" to attempt.correctCount,
                                "incorrectCount" to attempt.incorrectCount,
                                "skippedCount" to attempt.skippedCount,
                                "timeConsumedSeconds" to attempt.timeConsumedSeconds,
                                "createdAt" to Timestamp(Date(attempt.createdAtMs)),
                                "completedAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }

                val answeredCount = attempt.correctCount + attempt.incorrectCount
                if (answeredCount > 0L) {
                    val userRef = firestore.collection("users").document(uid)
                    ops.add { batch ->
                        batch.update(
                            userRef,
                            mapOf(
                                "totalSolved" to FieldValue.increment(answeredCount),
                                "totalCorrect" to FieldValue.increment(attempt.correctCount),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
                attemptWritten = true
            }

            val syncedMistakeIds = mutableListOf<String>()
            for (mistake in mistakes) {
                val docRef = mistakesCol.document(mistake.remoteDocId)
                val existingSnap = existingMistakes[mistake.remoteDocId]
                if (existingSnap != null && existingSnap.exists()) {
                    if (mistake.status == "WRONG") {
                        ops.add { batch ->
                            batch.update(
                                docRef,
                                mapOf(
                                    "wrongCount" to FieldValue.increment(1L),
                                    "lastSelectedIndex" to mistake.lastSelectedIndex,
                                    "status" to "WRONG",
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                        syncedMistakeIds.add(mistake.id)
                    } else if (existingSnap.getString("status") == "WRONG") {
                        ops.add { batch ->
                            batch.update(
                                docRef,
                                mapOf(
                                    "status" to "CORRECTED",
                                    "lastSelectedIndex" to mistake.lastSelectedIndex,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                        syncedMistakeIds.add(mistake.id)
                    } else {
                        syncedMistakeIds.add(mistake.id)
                    }
                } else if (mistake.status == "WRONG") {
                    ops.add { batch ->
                        batch.set(
                            docRef,
                            mapOf(
                                "userId" to uid,
                                "mcqId" to mistake.mcqId.take(128),
                                "subjectId" to (Taxonomy.normalizeSubjectId(mistake.subjectId) ?: "samanya_gyan"),
                                "topicHi" to mistake.topicHi.take(200).ifBlank { "सामान्य" },
                                "wrongCount" to mistake.wrongCount.coerceAtLeast(1L),
                                "lastSelectedIndex" to mistake.lastSelectedIndex.coerceIn(-1L, 4L),
                                "status" to "WRONG",
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    syncedMistakeIds.add(mistake.id)
                } else {
                    syncedMistakeIds.add(mistake.id)
                }
            }

            commitBatchOpsWithRetry(firestore, ops)
            Result.success(attemptWritten to syncedMistakeIds)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid/quiz_attempts/${attempt.id}")
            Result.failure(e)
        }
    }

    suspend fun syncQuizAttemptsBatch(uid: String, attempts: List<QuizAttemptEntity>): Result<List<String>> {
        if (attempts.isEmpty()) return Result.success(emptyList())
        val firestore = db ?: return Result.success(emptyList())
        if (auth?.currentUser?.uid != uid) return Result.failure(IllegalStateException("Sign in required"))
        return try {
            ensureUserProfile()
            val col = firestore.collection("users").document(uid).collection("quiz_attempts")
            val existingMap = fetchExistingDocsMap(col, attempts.map { sanitizeDocId(it.id) })

            val ops = mutableListOf<(WriteBatch) -> Unit>()
            val syncedIds = mutableListOf<String>()

            for (attempt in attempts) {
                val docId = sanitizeDocId(attempt.id)
                val docRef = col.document(docId)
                val existing = existingMap[docId]
                val answersLong = decodeAnswersMap(attempt.answersJson)
                val markedIds = decodeStringList(attempt.markedIdsJson)
                val qIds = decodeStringList(attempt.questionIdsJson)
                if (qIds.isEmpty()) {
                    syncedIds.add(attempt.id)
                    continue
                }
                val safeCurrentIdx = attempt.currentIndex.coerceIn(0L, (qIds.size - 1).toLong())

                if (existing != null && existing.exists()) {
                    if (existing.getString("status") == "COMPLETED") {
                        syncedIds.add(attempt.id)
                        continue
                    }
                    val updateMap = mutableMapOf<String, Any>(
                        "answers" to answersLong,
                        "markedIds" to markedIds,
                        "currentIndex" to safeCurrentIdx,
                        "remainingSeconds" to attempt.remainingSeconds.coerceAtLeast(0L),
                        "status" to attempt.status,
                        "score" to attempt.score,
                        "netScore" to attempt.netScore,
                        "maxScore" to attempt.maxScore,
                        "positiveMarks" to attempt.positiveMarks,
                        "negativeMarks" to attempt.negativeMarks,
                        "correctCount" to attempt.correctCount,
                        "incorrectCount" to attempt.incorrectCount,
                        "skippedCount" to attempt.skippedCount,
                        "timeConsumedSeconds" to attempt.timeConsumedSeconds,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (attempt.status == "COMPLETED") {
                        updateMap["completedAt"] = FieldValue.serverTimestamp()
                    }
                    ops.add { batch -> batch.update(docRef, updateMap) }
                } else {
                    val createMap = mutableMapOf<String, Any>(
                        "userId" to uid,
                        "subjectId" to (Taxonomy.normalizeSubjectId(attempt.subjectId) ?: "samanya_gyan"),
                        "topicHi" to attempt.topicHi.take(200).ifBlank { "मिश्रित अभ्यास" },
                        "setIndex" to attempt.setIndex,
                        "mode" to attempt.mode,
                        "questionIds" to qIds,
                        "answers" to answersLong,
                        "markedIds" to markedIds,
                        "currentIndex" to safeCurrentIdx,
                        "remainingSeconds" to attempt.remainingSeconds.coerceAtLeast(0L),
                        "durationSeconds" to attempt.durationSeconds.coerceAtLeast(1L),
                        "status" to attempt.status,
                        "score" to attempt.score,
                        "netScore" to attempt.netScore,
                        "maxScore" to attempt.maxScore,
                        "positiveMarks" to attempt.positiveMarks,
                        "negativeMarks" to attempt.negativeMarks,
                        "correctCount" to attempt.correctCount,
                        "incorrectCount" to attempt.incorrectCount,
                        "skippedCount" to attempt.skippedCount,
                        "timeConsumedSeconds" to attempt.timeConsumedSeconds,
                        "createdAt" to Timestamp(Date(attempt.createdAtMs)),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (attempt.status == "COMPLETED") {
                        createMap["completedAt"] = FieldValue.serverTimestamp()
                    }
                    ops.add { batch -> batch.set(docRef, createMap) }
                }
                syncedIds.add(attempt.id)
            }

            commitBatchOpsWithRetry(firestore, ops)
            Result.success(syncedIds)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid/quiz_attempts")
            Result.failure(e)
        }
    }

    suspend fun syncMistakesBatch(uid: String, mistakes: List<MistakeRecordEntity>): Result<List<String>> {
        if (mistakes.isEmpty()) return Result.success(emptyList())
        val firestore = db ?: return Result.success(emptyList())
        if (auth?.currentUser?.uid != uid) return Result.failure(IllegalStateException("Sign in required"))
        return try {
            val col = firestore.collection("users").document(uid).collection("mistakes")
            val existingMap = fetchExistingDocsMap(col, mistakes.map { it.remoteDocId })

            val ops = mutableListOf<(WriteBatch) -> Unit>()
            val syncedIds = mutableListOf<String>()

            for (m in mistakes) {
                val docRef = col.document(m.remoteDocId)
                val existing = existingMap[m.remoteDocId]
                if (existing != null && existing.exists()) {
                    ops.add { batch ->
                        batch.update(
                            docRef,
                            mapOf(
                                "wrongCount" to m.wrongCount.coerceAtLeast(1L),
                                "lastSelectedIndex" to m.lastSelectedIndex.coerceIn(-1L, 4L),
                                "status" to m.status,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                } else {
                    ops.add { batch ->
                        batch.set(
                            docRef,
                            mapOf(
                                "userId" to uid,
                                "mcqId" to m.mcqId.take(128),
                                "subjectId" to (Taxonomy.normalizeSubjectId(m.subjectId) ?: "samanya_gyan"),
                                "topicHi" to m.topicHi.take(200).ifBlank { "सामान्य" },
                                "wrongCount" to m.wrongCount.coerceAtLeast(1L),
                                "lastSelectedIndex" to m.lastSelectedIndex.coerceIn(-1L, 4L),
                                "status" to m.status,
                                "createdAt" to Timestamp(Date(m.createdAtMs)),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
                syncedIds.add(m.id)
            }

            commitBatchOpsWithRetry(firestore, ops)
            Result.success(syncedIds)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid/mistakes")
            Result.failure(e)
        }
    }

    suspend fun syncBookmarksBatch(uid: String, bookmarks: List<BookmarkEntity>): Result<List<String>> {
        if (bookmarks.isEmpty()) return Result.success(emptyList())
        val firestore = db ?: return Result.success(emptyList())
        if (auth?.currentUser?.uid != uid) return Result.failure(IllegalStateException("Sign in required"))
        return try {
            val col = firestore.collection("users").document(uid).collection("bookmarks")
            val ops = mutableListOf<(WriteBatch) -> Unit>()
            val syncedIds = mutableListOf<String>()
            for (b in bookmarks) {
                val docRef = col.document(b.remoteDocId)
                if (b.isDeleted) {
                    ops.add { batch -> batch.delete(docRef) }
                } else {
                    ops.add { batch ->
                        batch.set(
                            docRef,
                            mapOf(
                                "userId" to uid,
                                "itemType" to b.itemType,
                                "itemId" to b.itemId.take(120),
                                "subjectId" to (Taxonomy.normalizeSubjectId(b.subjectId) ?: "samanya_gyan"),
                                "topicHi" to b.topicHi.take(200).ifBlank { "सामान्य" },
                                "titlePreview" to b.titlePreview.take(280).ifBlank { b.itemId },
                                "folderName" to b.folderName.take(60).ifBlank { "रिवीजन" },
                                "createdAt" to Timestamp(Date(b.createdAtMs))
                            )
                        )
                    }
                }
                syncedIds.add(b.id)
            }
            commitBatchOpsWithRetry(firestore, ops)
            Result.success(syncedIds)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid/bookmarks")
            Result.failure(e)
        }
    }

    suspend fun syncFlashcardReviewsBatch(uid: String, reviews: List<FlashcardReviewEntity>): Result<List<String>> {
        if (reviews.isEmpty()) return Result.success(emptyList())
        val firestore = db ?: return Result.success(emptyList())
        if (auth?.currentUser?.uid != uid) return Result.failure(IllegalStateException("Sign in required"))
        return try {
            val col = firestore.collection("users").document(uid).collection("flashcard_reviews")
            val existingMap = fetchExistingDocsMap(col, reviews.map { it.remoteDocId })
            val ops = mutableListOf<(WriteBatch) -> Unit>()
            val syncedIds = mutableListOf<String>()

            for (r in reviews) {
                val docRef = col.document(r.remoteDocId)
                val existing = existingMap[r.remoteDocId]
                if (existing != null && existing.exists()) {
                    ops.add { batch ->
                        batch.update(
                            docRef,
                            mapOf(
                                "reviewState" to r.reviewState,
                                "repetitionCount" to r.repetitionCount,
                                "easeFactor" to r.easeFactor,
                                "intervalDays" to r.intervalDays,
                                "nextReviewEpochMs" to r.nextReviewEpochMs,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                } else {
                    ops.add { batch ->
                        batch.set(
                            docRef,
                            mapOf(
                                "userId" to uid,
                                "cardId" to r.cardId,
                                "subjectId" to (Taxonomy.normalizeSubjectId(r.subjectId) ?: "samanya_gyan"),
                                "reviewState" to r.reviewState,
                                "repetitionCount" to r.repetitionCount,
                                "easeFactor" to r.easeFactor,
                                "intervalDays" to r.intervalDays,
                                "nextReviewEpochMs" to r.nextReviewEpochMs,
                                "createdAt" to Timestamp(Date(r.createdAtMs)),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
                syncedIds.add(r.id)
            }
            commitBatchOpsWithRetry(firestore, ops)
            Result.success(syncedIds)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid/flashcard_reviews")
            Result.failure(e)
        }
    }

    // Legacy compatibility helpers preserved & upgraded to batched writes (no N+1 sequential awaits)

    suspend fun startQuizAttempt(
        subjectId: String,
        topicHi: String,
        setIndex: Int,
        mode: String,
        questionIds: List<String>,
        durationSeconds: Int
    ): Result<String> {
        val attemptId = "quiz_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val firestore = db
        val firebaseAuth = auth
        if (firestore == null || firebaseAuth == null) {
            return Result.success(attemptId)
        }
        val uid = firebaseAuth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Google Sign-In आवश्यक है।"))
        val path = "users/$uid/quiz_attempts/$attemptId"
        return try {
            require(questionIds.isNotEmpty() && questionIds.size <= 200) { "प्रश्नों की संख्या मान्य नहीं है।" }
            val normSubject = Taxonomy.normalizeSubjectId(subjectId) ?: "samanya_gyan"
            val payload = mapOf(
                "userId" to uid,
                "subjectId" to normSubject,
                "topicHi" to topicHi.take(200).ifBlank { "मिश्रित अभ्यास" },
                "setIndex" to setIndex.toLong(),
                "mode" to mode,
                "questionIds" to questionIds,
                "answers" to emptyMap<String, Long>(),
                "markedIds" to emptyList<String>(),
                "currentIndex" to 0L,
                "remainingSeconds" to durationSeconds.toLong(),
                "durationSeconds" to durationSeconds.toLong(),
                "status" to "IN_PROGRESS",
                "score" to 0L,
                "correctCount" to 0L,
                "incorrectCount" to 0L,
                "skippedCount" to 0L,
                "timeConsumedSeconds" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            firestore.document(path).set(payload).await()
            Result.success(attemptId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun fetchOpenQuestionReports(status: String = "OPEN"): Result<List<com.example.data.remote.api.AdminReportDto>> {
        val firestore = db ?: return Result.success(emptyList())
        return try {
            requireAdminUid()
            val snap = firestore.collection("question_reports")
                .whereEqualTo("status", status)
                .limit(100)
                .get()
                .await()
            val list = snap.documents.map { doc ->
                com.example.data.remote.api.AdminReportDto(
                    id = doc.id,
                    userId = doc.getString("userId").orEmpty(),
                    mcqId = doc.getString("mcqId").orEmpty(),
                    subjectId = doc.getString("subjectId").orEmpty(),
                    topicHi = doc.getString("topicHi").orEmpty(),
                    reason = doc.getString("reason").orEmpty(),
                    details = doc.getString("details").orEmpty(),
                    status = doc.getString("status").orEmpty().ifBlank { "OPEN" }
                )
            }
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "question_reports")
            Result.failure(e)
        }
    }

    suspend fun resolveQuestionReport(reportId: String, resolutionNote: String = ""): Result<Unit> {
        val firestore = db ?: return Result.success(Unit)
        val path = "question_reports/$reportId"
        return try {
            val uid = requireAdminUid()
            firestore.document(path).update(
                mapOf(
                    "status" to "RESOLVED",
                    "resolutionNote" to resolutionNote.take(500),
                    "resolvedBy" to uid,
                    "resolvedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAdminAction("RESOLVE_REPORT", "question_reports", "Resolved $reportId")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun submitQuizAttempt(
        attempt: QuizAttempt,
        mcqs: List<McqEntity>,
        answers: Map<String, Int>,
        markedIds: List<String>,
        remainingSeconds: Int
    ): Result<QuizAttempt> {
        var correct = 0
        var incorrect = 0
        var skipped = 0
        for (mcq in mcqs) {
            val chosen = answers[mcq.id]
            when {
                chosen == null || chosen < 0 || chosen == 4 -> skipped++
                chosen == mcq.correctIndex -> correct++
                chosen in 0..3 -> incorrect++
                else -> skipped++
            }
        }
        val consumed = (attempt.durationSeconds - remainingSeconds.toLong()).coerceIn(0L, attempt.durationSeconds)
        val answersLong = answers.mapValues { it.value.toLong() }
        val netScore = (correct * attempt.positiveMarks) - (incorrect * attempt.negativeMarks)
        val maxScore = attempt.maxScore.takeIf { it > 0.0 } ?: (mcqs.size * attempt.positiveMarks)
        val scaledScore = (netScore.coerceAtLeast(0.0) * 100.0).toLong()

        val updatedAttempt = attempt.copy(
            answers = answersLong,
            markedIds = markedIds,
            remainingSeconds = remainingSeconds.coerceAtLeast(0).toLong(),
            status = "COMPLETED",
            score = scaledScore,
            netScore = netScore,
            maxScore = maxScore,
            correctCount = correct.toLong(),
            incorrectCount = incorrect.toLong(),
            skippedCount = skipped.toLong(),
            timeConsumedSeconds = consumed
        )

        if (db == null || auth == null) {
            return Result.success(updatedAttempt)
        }
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Sign in required"))
        val now = System.currentTimeMillis()
        val attemptEntity = QuizAttemptEntity(
            id = attempt.id,
            userId = uid,
            subjectId = attempt.subjectId,
            topicHi = attempt.topicHi,
            setIndex = attempt.setIndex,
            mode = attempt.mode,
            questionIdsJson = com.example.data.local.encodeStringList(attempt.questionIds),
            answersJson = com.example.data.local.encodeAnswersMap(answersLong),
            markedIdsJson = com.example.data.local.encodeStringList(markedIds),
            currentIndex = attempt.currentIndex,
            remainingSeconds = remainingSeconds.coerceAtLeast(0).toLong(),
            durationSeconds = attempt.durationSeconds,
            status = "COMPLETED",
            score = scaledScore,
            netScore = netScore,
            maxScore = maxScore,
            positiveMarks = attempt.positiveMarks,
            negativeMarks = attempt.negativeMarks,
            correctCount = correct.toLong(),
            incorrectCount = incorrect.toLong(),
            skippedCount = skipped.toLong(),
            timeConsumedSeconds = consumed,
            createdAtMs = attempt.createdAt?.toDate()?.time ?: now,
            updatedAtMs = now,
            completedAtMs = now
        )
        val mistakeEntities = mcqs.mapNotNull { mcq ->
            val chosen = answers[mcq.id] ?: return@mapNotNull null
            if (chosen !in 0..3) return@mapNotNull null
            val remoteId = sanitizeDocId(mcq.id)
            MistakeRecordEntity(
                id = "${uid}__${remoteId}",
                remoteDocId = remoteId,
                userId = uid,
                mcqId = mcq.id.take(128),
                subjectId = Taxonomy.normalizeSubjectId(mcq.subjectId) ?: "samanya_gyan",
                topicHi = mcq.topicHi.take(200).ifBlank { "सामान्य" },
                wrongCount = 1L,
                lastSelectedIndex = chosen.toLong(),
                status = if (chosen == mcq.correctIndex) "CORRECTED" else "WRONG",
                createdAtMs = now,
                updatedAtMs = now
            )
        }
        return syncCompletedQuizAndMistakesBatched(uid, attemptEntity, mistakeEntities).map { updatedAttempt }
    }

    suspend fun submitQuestionReport(
        mcqId: String,
        subjectId: String,
        topicHi: String,
        reason: String,
        details: String
    ): Result<Unit> {
        val firestore = db ?: return Result.success(Unit)
        val uid = auth?.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Sign in required"))
        val reportId = "rep_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val path = "question_reports/$reportId"
        return try {
            firestore.document(path).set(
                mapOf(
                    "userId" to uid,
                    "mcqId" to mcqId.take(120),
                    "subjectId" to (Taxonomy.normalizeSubjectId(subjectId) ?: "samanya_gyan"),
                    "topicHi" to topicHi.take(190).ifBlank { "सामान्य" },
                    "reason" to reason.take(150).ifBlank { "त्रुटि रिपोर्ट" },
                    "details" to details.take(950),
                    "status" to "OPEN",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- Admin & AI Exam Brain Operations ---

    fun observeAiExamJobs(): Flow<List<AiExamJob>> = flow {
        val firestore = db
        if (firestore == null) {
            emit(emptyList())
            return@flow
        }
        val path = "ai_exam_jobs"
        emitAll(
            firestore.collection(path)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(50)
                .snapshots()
                .map { it.toObjects(AiExamJob::class.java, estimate) }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, auth?.currentUser?.uid.orEmpty())
                    throw error
                }
        )
    }

    fun observeBlueprints(): Flow<List<AiPatternBlueprint>> = flow {
        val firestore = db
        if (firestore == null) {
            emit(emptyList())
            return@flow
        }
        val path = "ai_pattern_blueprints"
        emitAll(
            firestore.collection(path)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(30)
                .snapshots()
                .map { it.toObjects(AiPatternBlueprint::class.java, estimate) }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, auth?.currentUser?.uid.orEmpty())
                    throw error
                }
        )
    }

    fun observeReviewQueue(): Flow<List<AiReviewItem>> = flow {
        val firestore = db
        if (firestore == null) {
            emit(emptyList())
            return@flow
        }
        val path = "ai_review_queue"
        emitAll(
            firestore.collection(path)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { it.toObjects(AiReviewItem::class.java, estimate) }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, auth?.currentUser?.uid.orEmpty())
                    throw error
                }
        )
    }

    fun observeAuditLogs(): Flow<List<AdminAuditLog>> = flow {
        val firestore = db
        if (firestore == null) {
            emit(emptyList())
            return@flow
        }
        val path = "admin_audit_logs"
        emitAll(
            firestore.collection(path)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(50)
                .snapshots()
                .map { it.toObjects(AdminAuditLog::class.java, estimate) }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, auth?.currentUser?.uid.orEmpty())
                    throw error
                }
        )
    }

    private suspend fun requireAdminUid(): String {
        val user = requireAuth().currentUser
            ?: throw SecurityException("Admin sign-in required")
        if (!checkIsAdmin()) {
            throw SecurityException("केवल अधिकृत एडमिन ही यह कार्य कर सकते हैं।")
        }
        return user.uid
    }

    fun observeAdminImportJobs(): Flow<List<AdminImportJob>> = flow {
        val firestore = db
        if (firestore == null) {
            emit(emptyList())
            return@flow
        }
        val path = "admin_import_jobs"
        emitAll(
            firestore.collection(path)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(50)
                .snapshots()
                .map { it.toObjects(AdminImportJob::class.java, estimate) }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, auth?.currentUser?.uid.orEmpty())
                    throw error
                }
        )
    }

    /**
     * Server-side aggregation query for total registered learners (1 read cost instead of N document reads).
     */
    suspend fun fetchTotalUsersCount(): Int {
        val firestore = db ?: return 0
        return try {
            requireAdminUid()
            firestore.collection("users")
                .count()
                .get(AggregateSource.SERVER)
                .await()
                .count
                .toInt()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "users")
            0
        }
    }

    /**
     * Publishes bulk-imported Notes, Flashcards, or MCQs directly to Firestore `published_content`
     * in bounded WriteBatch chunks (<= 450 ops) with automatic retry/backoff so students receive
     * all admin-imported content across devices.
     */
    suspend fun publishImportedBatchToFirestore(
        importType: ImportType,
        notes: List<NoteEntity> = emptyList(),
        flashcards: List<FlashcardEntity> = emptyList(),
        mcqs: List<McqEntity> = emptyList(),
        maxBatchOps: Int = MAX_WRITE_BATCH_OPS,
        maxRetries: Int = 3
    ): Result<Int> {
        val firestore = db
        val firebaseAuth = auth
        if (firestore == null || firebaseAuth == null) {
            return Result.success(0)
        }
        return try {
            val uid = requireAdminUid()
            val payloads = mutableListOf<Pair<DocumentReference, Map<String, Any>>>()
            val collection = firestore.collection("published_content")

            when (importType) {
                ImportType.NOTES -> {
                    for (note in notes) {
                        val docId = sanitizeDocId(note.id)
                        val data = mutableMapOf<String, Any>(
                            "contentType" to "NOTE",
                            "subjectId" to (Taxonomy.normalizeSubjectId(note.subjectId) ?: "samanya_gyan"),
                            "topicHi" to note.topicHi.take(200).ifBlank { "सामान्य" },
                            "status" to "APPROVED",
                            "source" to note.source.take(120).ifBlank { "bulk_json" },
                            "isAutoAddedFromExam" to note.isAutoAddedFromExam,
                            "isAiGenerated" to false,
                            "isCurrentAffairs" to note.isCurrentAffairs,
                            "titleHi" to note.titleHi.take(500).ifBlank { "नोट" },
                            "contentHi" to note.contentHi.take(20000).ifBlank { note.titleHi.take(500) },
                            "createdBy" to uid,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        if (note.titleEn.isNotBlank()) data["titleEn"] = note.titleEn.take(500)
                        if (note.contentEn.isNotBlank()) data["contentEn"] = note.contentEn.take(20000)
                        if (note.examSource.isNotBlank()) data["examSource"] = note.examSource.take(200)
                        payloads.add(collection.document(docId) to data)
                    }
                }
                ImportType.FLASHCARDS -> {
                    for (card in flashcards) {
                        val docId = sanitizeDocId(card.id)
                        val data = mutableMapOf<String, Any>(
                            "contentType" to "FLASHCARD",
                            "subjectId" to (Taxonomy.normalizeSubjectId(card.subjectId) ?: "samanya_gyan"),
                            "topicHi" to card.topicHi.take(200).ifBlank { "सामान्य" },
                            "status" to "APPROVED",
                            "source" to "bulk_json",
                            "isAutoAddedFromExam" to false,
                            "isAiGenerated" to false,
                            "isCurrentAffairs" to false,
                            "frontHi" to card.frontHi.take(2000).ifBlank { "फ्लैशकार्ड" },
                            "backHi" to card.backHi.take(4000).ifBlank { card.frontHi.take(2000) },
                            "createdBy" to uid,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        if (card.frontEn.isNotBlank()) data["frontEn"] = card.frontEn.take(2000)
                        if (card.backEn.isNotBlank()) data["backEn"] = card.backEn.take(4000)
                        payloads.add(collection.document(docId) to data)
                    }
                }
                ImportType.MCQS -> {
                    for (mcq in mcqs) {
                        val docId = sanitizeDocId(mcq.id)
                        val optsHi = mcq.optionsList().map { it.take(500).ifBlank { "-" } }
                        if (optsHi.size != 4) continue
                        val data = mutableMapOf<String, Any>(
                            "contentType" to "MCQ",
                            "subjectId" to (Taxonomy.normalizeSubjectId(mcq.subjectId) ?: "samanya_gyan"),
                            "topicHi" to mcq.topicHi.take(200).ifBlank { "सामान्य" },
                            "status" to "APPROVED",
                            "source" to mcq.source.take(120).ifBlank { "bulk_json" },
                            "isAutoAddedFromExam" to false,
                            "isAiGenerated" to mcq.isAiGenerated,
                            "isCurrentAffairs" to mcq.isCurrentAffairs,
                            "questionHi" to mcq.questionHi.take(2000).ifBlank { "प्रश्न" },
                            "optionsHi" to optsHi,
                            "correctIndex" to mcq.correctIndex.coerceIn(0, 3).toLong(),
                            "explanationHi" to mcq.explanationHi.take(10000),
                            "createdBy" to uid,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        if (mcq.questionEn.isNotBlank()) data["questionEn"] = mcq.questionEn.take(2000)
                        val optsEn = mcq.optionsEnList()
                        if (optsEn.size == 4 && optsEn.all { it.isNotBlank() }) {
                            data["optionsEn"] = optsEn.map { it.take(500) }
                        }
                        if (mcq.explanationEn.isNotBlank()) data["explanationEn"] = mcq.explanationEn.take(10000)
                        if (mcq.examSource.isNotBlank()) data["examSource"] = mcq.examSource.take(200)
                        if (mcq.difficulty.isNotBlank()) data["difficulty"] = mcq.difficulty.take(40)
                        if (mcq.blueprintId.isNotBlank()) data["blueprintId"] = mcq.blueprintId.take(128)
                        if (mcq.stemHash.isNotBlank()) data["stemHash"] = mcq.stemHash.take(128)
                        payloads.add(collection.document(docId) to data)
                    }
                }
            }

            if (payloads.isEmpty()) return Result.success(0)

            val ops = payloads.map { (ref, data) ->
                { batch: WriteBatch -> batch.set(ref, data); Unit }
            }
            commitBatchOpsWithRetry(
                firestore = firestore,
                ops = ops,
                maxBatchOps = maxBatchOps.coerceIn(1, MAX_WRITE_BATCH_OPS),
                maxRetries = maxRetries.coerceIn(1, 5)
            )
            Result.success(payloads.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "published_content")
            Result.failure(e)
        }
    }

    suspend fun syncAdminImportJob(job: ImportJobEntity): Result<Unit> {
        val safeId = sanitizeDocId(job.id)
        val path = "admin_import_jobs/$safeId"
        return try {
            val firestore = requireDb()
            val uid = requireAdminUid()
            val docRef = firestore.document(path)
            val snap = docRef.get().await()
            val normalizedStatus = job.status.takeIf {
                it in setOf("READING", "VALIDATING", "READY", "PROCESSING", "PAUSED", "PARTIAL_FAILURE", "COMPLETED", "FAILED")
            } ?: "PROCESSING"
            val normalizedType = job.importType.takeIf {
                it in setOf("NOTES", "FLASHCARDS", "MCQS")
            } ?: "MCQS"

            if (!snap.exists()) {
                docRef.set(
                    mapOf(
                        "filename" to job.filename.take(250).ifBlank { "upload.json" },
                        "fileSizeBytes" to job.fileSizeBytes.coerceAtLeast(0L),
                        "sha256Checksum" to job.sha256Checksum.take(120).ifBlank { "na" },
                        "importType" to normalizedType,
                        "totalRecords" to job.totalRecords.toLong().coerceAtLeast(0L),
                        "processedRecords" to job.processedRecords.toLong().coerceAtLeast(0L),
                        "importedCount" to job.importedCount.toLong().coerceAtLeast(0L),
                        "failedCount" to job.failedCount.toLong().coerceAtLeast(0L),
                        "skippedDuplicates" to job.skippedDuplicates.toLong().coerceAtLeast(0L),
                        "currentBatch" to job.currentBatch.toLong().coerceAtLeast(0L),
                        "totalBatches" to job.totalBatches.toLong().coerceAtLeast(0L),
                        "replaceCollection" to job.replaceCollection,
                        "status" to normalizedStatus,
                        "errorSummary" to job.errorReportText.take(1900),
                        "createdBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "totalRecords" to job.totalRecords.toLong().coerceAtLeast(0L),
                        "processedRecords" to job.processedRecords.toLong().coerceAtLeast(0L),
                        "importedCount" to job.importedCount.toLong().coerceAtLeast(0L),
                        "failedCount" to job.failedCount.toLong().coerceAtLeast(0L),
                        "skippedDuplicates" to job.skippedDuplicates.toLong().coerceAtLeast(0L),
                        "currentBatch" to job.currentBatch.toLong().coerceAtLeast(0L),
                        "totalBatches" to job.totalBatches.toLong().coerceAtLeast(0L),
                        "status" to normalizedStatus,
                        "errorSummary" to job.errorReportText.take(1900),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deletePublishedContentByIds(recordIds: List<String>): Result<Int> {
        if (recordIds.isEmpty()) return Result.success(0)
        return try {
            val firestore = requireDb()
            requireAdminUid()
            val candidateDocIds = recordIds
                .map { it.removePrefix("pub_") }
                .distinct()
                .filter { it.matches(Regex("^[a-zA-Z0-9_\\-]{1,128}$")) }
            var deleted = 0
            for (chunk in candidateDocIds.chunked(400)) {
                val batch = firestore.batch()
                chunk.forEach { docId ->
                    batch.delete(firestore.collection("published_content").document(docId))
                }
                batch.commit().await()
                deleted += chunk.size
            }
            Result.success(deleted)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "published_content")
            Result.failure(e)
        }
    }

    suspend fun clearPublishedContent(contentType: String?, subjectId: String?): Result<Int> {
        return try {
            val firestore = requireDb()
            requireAdminUid()
            var baseQuery: Query = firestore.collection("published_content")
            if (!contentType.isNullOrBlank()) {
                baseQuery = baseQuery.whereEqualTo("contentType", contentType)
            }
            if (!subjectId.isNullOrBlank()) {
                baseQuery = baseQuery.whereEqualTo("subjectId", subjectId)
            }
            var deleted = 0
            while (true) {
                val docs = baseQuery.limit(400).get().await().documents
                if (docs.isEmpty()) break
                val batch = firestore.batch()
                docs.forEach { doc -> batch.delete(doc.reference) }
                batch.commit().await()
                deleted += docs.size
                if (docs.size < 400) break
            }
            Result.success(deleted)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "published_content")
            Result.failure(e)
        }
    }

    suspend fun findDuplicateNonFailedAiExamJob(paperHash: String): AiExamJob? {
        if (paperHash.isBlank()) return null
        val firestore = db ?: return null
        return try {
            requireAdminUid()
            val docs = firestore.collection("ai_exam_jobs")
                .whereEqualTo("paperHash", paperHash)
                .get()
                .await()
                .toObjects(AiExamJob::class.java, estimate)
            docs.firstOrNull { it.status != "FAILED" }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "ai_exam_jobs")
            null
        }
    }

    suspend fun createAiExamJob(
        examName: String,
        examYear: String,
        paperShift: String,
        source: String,
        inputType: String,
        paperHash: String = "",
        localStagingId: String = ""
    ): Result<String> {
        val jobId = "job_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val path = "ai_exam_jobs/$jobId"
        return try {
            val firestore = requireDb()
            val uid = requireAdminUid()
            firestore.document(path).set(
                mapOf(
                    "examName" to examName.take(150),
                    "examYear" to examYear.take(18),
                    "paperShift" to paperShift.take(90),
                    "source" to source.take(190),
                    "inputType" to inputType,
                    "status" to "QUEUED",
                    "extractedCount" to 0L,
                    "progressPct" to 5L,
                    "stageMessage" to "कतार में प्रतीक्षारत",
                    "paperHash" to paperHash.take(120),
                    "attemptCount" to 1L,
                    "failureLog" to "",
                    "localStagingId" to localStagingId.take(120),
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(jobId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateAiExamJobStatus(
        jobId: String,
        status: String,
        extractedCount: Int,
        progressPct: Int? = null,
        stageMessage: String? = null,
        attemptCount: Long? = null,
        failureLog: String? = null,
        errorMessage: String? = null
    ): Result<Unit> {
        val path = "ai_exam_jobs/$jobId"
        return try {
            val firestore = requireDb()
            requireAdminUid()
            val map = mutableMapOf<String, Any>(
                "status" to status,
                "extractedCount" to extractedCount.toLong().coerceAtLeast(0L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (progressPct != null) {
                map["progressPct"] = progressPct.toLong().coerceIn(0L, 100L)
            }
            if (!stageMessage.isNullOrBlank()) {
                map["stageMessage"] = stageMessage.take(280)
            }
            if (attemptCount != null) {
                map["attemptCount"] = attemptCount.coerceIn(1L, 100L)
            }
            if (failureLog != null) {
                map["failureLog"] = failureLog.take(3900)
            }
            if (errorMessage != null) {
                map["errorMessage"] = errorMessage.take(950)
            }
            firestore.document(path).update(map).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun savePendingBlueprint(bp: AiPatternBlueprint): Result<String> {
        val id = "bp_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val path = "ai_pattern_blueprints/$id"
        return try {
            val firestore = requireDb()
            val uid = requireAdminUid()
            firestore.document(path).set(
                mapOf(
                    "version" to bp.version.coerceAtLeast(1L),
                    "examName" to bp.examName.take(150),
                    "examYear" to bp.examYear.take(18),
                    "status" to "PENDING",
                    "directFactualPct" to bp.directFactualPct.coerceIn(0L, 100L),
                    "statementBasedPct" to bp.statementBasedPct.coerceIn(0L, 100L),
                    "assertionReasonPct" to bp.assertionReasonPct.coerceIn(0L, 100L),
                    "matchFollowingPct" to bp.matchFollowingPct.coerceIn(0L, 100L),
                    "chronologicalPct" to bp.chronologicalPct.coerceIn(0L, 100L),
                    "easyPct" to bp.easyPct.coerceIn(0L, 100L),
                    "mediumPct" to bp.mediumPct.coerceIn(0L, 100L),
                    "hardPct" to bp.hardPct.coerceIn(0L, 100L),
                    "difficultySummary" to bp.difficultySummary.take(950),
                    "trapPatterns" to bp.trapPatterns.take(1900),
                    "topicWeightage" to bp.topicWeightage.take(1900),
                    "repeatedConcepts" to bp.repeatedConcepts.take(1900),
                    "confidenceLevel" to bp.confidenceLevel.take(55),
                    "sourcePaper" to bp.sourcePaper.take(190),
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun approveBlueprint(blueprintId: String, currentApprovedIds: List<String>): Result<Unit> {
        val path = "ai_pattern_blueprints/$blueprintId"
        return try {
            val firestore = requireDb()
            requireAdminUid()
            val batch = firestore.batch()
            for (oldId in currentApprovedIds) {
                if (oldId != blueprintId) {
                    batch.update(
                        firestore.collection("ai_pattern_blueprints").document(oldId),
                        mapOf("status" to "ARCHIVED", "updatedAt" to FieldValue.serverTimestamp())
                    )
                }
            }
            batch.update(
                firestore.document(path),
                mapOf("status" to "APPROVED", "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.commit().await()
            logAdminAction("APPROVE_BLUEPRINT", "ai_pattern_blueprints", "Approved blueprint $blueprintId")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun enqueueReviewItems(items: List<AiReviewItem>): Result<Int> {
        if (items.isEmpty()) return Result.success(0)
        return try {
            val firestore = requireDb()
            val uid = requireAdminUid()
            val ops = items.map { item ->
                val id = "rev_${UUID.randomUUID().toString().replace("-", "").take(14)}"
                val docRef = firestore.document("ai_review_queue/$id")
                @Suppress("UNCHECKED_CAST")
                val payload = mutableMapOf<String, Any?>(
                    "itemType" to item.itemType,
                    "status" to "PENDING",
                    "subjectId" to (Taxonomy.normalizeSubjectId(item.subjectId) ?: "samanya_gyan"),
                    "topicHi" to item.topicHi.take(190).ifBlank { "सामान्य" },
                    "uncertain" to item.uncertain,
                    "titleHi" to item.titleHi?.take(490),
                    "contentHi" to item.contentHi?.take(19000),
                    "questionHi" to item.questionHi?.take(1900),
                    "optionsHi" to item.optionsHi.takeIf { it.size == 4 },
                    "correctIndex" to item.correctIndex?.coerceIn(-1L, 3L),
                    "explanationHi" to item.explanationHi?.take(9500),
                    "examSource" to item.examSource?.take(190),
                    "questionType" to item.questionType?.take(55),
                    "difficulty" to item.difficulty?.take(35),
                    "pageRef" to item.pageRef?.take(95),
                    "blueprintId" to item.blueprintId?.take(120),
                    "stemHash" to item.stemHash?.take(120),
                    "sourceNoteIds" to item.sourceNoteIds.takeIf { it.isNotEmpty() }?.take(15),
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                { batch: WriteBatch -> batch.set(docRef, payload); Unit }
            }
            commitBatchOpsWithRetry(firestore, ops)
            Result.success(items.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "ai_review_queue")
            Result.failure(e)
        }
    }

    suspend fun approveReviewItem(
        item: AiReviewItem,
        editedTitleHi: String? = null,
        editedContentHi: String? = null,
        editedTopicHi: String? = null,
        editedQuestionHi: String? = null,
        editedOptionsHi: List<String>? = null,
        editedCorrectIndex: Int? = null,
        editedExplanationHi: String? = null
    ): Result<Unit> {
        val revPath = "ai_review_queue/${item.id}"
        val pubId = "pub_${item.id}"
        val pubPath = "published_content/$pubId"
        return try {
            val firestore = requireDb()
            val uid = requireAdminUid()
            val isNote = item.itemType == "NOTE_GAP"
            val topicHi = (editedTopicHi ?: item.topicHi).trim().ifBlank { "सामान्य" }
            val titleHi = (editedTitleHi ?: item.titleHi)?.trim()
            val contentHi = (editedContentHi ?: item.contentHi)?.trim()
            val questionHi = (editedQuestionHi ?: item.questionHi)?.trim()
            val optionsHi = (editedOptionsHi ?: item.optionsHi).map { it.trim() }
            val resolvedCi = editedCorrectIndex?.toLong() ?: (item.correctIndex ?: -1L)
            val explanationHi = (editedExplanationHi ?: item.explanationHi)?.trim()

            if (isNote) {
                require(!titleHi.isNullOrBlank() && !contentHi.isNullOrBlank()) {
                    "नोट्स का शीर्षक और सामग्री रिक्त नहीं हो सकती।"
                }
            } else {
                if (item.uncertain && editedCorrectIndex == null) {
                    return Result.failure(
                        IllegalStateException("संदिग्ध उत्तर वाले प्रश्न को प्रकाशित करने से पहले संपादित कर सही उत्तर सत्यापित करें।")
                    )
                }
                if (questionHi.isNullOrBlank() || optionsHi.size != 4 || optionsHi.any { it.isBlank() } || resolvedCi !in 0L..3L) {
                    return Result.failure(
                        IllegalStateException("मान्य प्रश्न, ठीक 4 गैर-रिक्त विकल्प और सत्यापित सही उत्तर (0-3) आवश्यक हैं।")
                    )
                }
            }

            val reviewUpdates = mutableMapOf<String, Any>(
                "status" to "APPROVED",
                "topicHi" to topicHi.take(190),
                "uncertain" to false,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (titleHi != null) reviewUpdates["titleHi"] = titleHi.take(490)
            if (contentHi != null) reviewUpdates["contentHi"] = contentHi.take(19000)
            if (questionHi != null) reviewUpdates["questionHi"] = questionHi.take(1900)
            if (optionsHi.size == 4) reviewUpdates["optionsHi"] = optionsHi
            if (!isNote) reviewUpdates["correctIndex"] = resolvedCi.coerceIn(0L, 3L)
            if (explanationHi != null) reviewUpdates["explanationHi"] = explanationHi.take(9500)

            @Suppress("UNCHECKED_CAST")
            val pubPayload = mutableMapOf<String, Any?>(
                "contentType" to if (isNote) "NOTE" else "MCQ",
                "subjectId" to (Taxonomy.normalizeSubjectId(item.subjectId) ?: "samanya_gyan"),
                "topicHi" to topicHi.take(190),
                "status" to "APPROVED",
                "source" to if (item.itemType == "AI_MCQ") "ai_generated" else "ai_exam_brain",
                "isAutoAddedFromExam" to isNote,
                "isAiGenerated" to (item.itemType == "AI_MCQ"),
                "isCurrentAffairs" to false,
                "titleHi" to titleHi?.take(490),
                "contentHi" to contentHi?.take(19000),
                "questionHi" to questionHi?.take(1900),
                "optionsHi" to optionsHi.takeIf { !isNote && it.size == 4 },
                "correctIndex" to if (!isNote) resolvedCi.coerceIn(0L, 3L) else null,
                "explanationHi" to explanationHi?.take(9500),
                "examSource" to item.examSource?.take(190),
                "difficulty" to (item.difficulty ?: item.questionType)?.take(35),
                "pageRef" to item.pageRef?.take(95),
                "blueprintId" to item.blueprintId?.take(120),
                "stemHash" to questionHi?.let { Taxonomy.sha256Hex(Taxonomy.normalizeStemForDedup(it)) },
                "createdBy" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            val batch = firestore.batch()
            batch.update(firestore.document(revPath), reviewUpdates)
            batch.set(firestore.document(pubPath), pubPayload)
            batch.commit().await()
            logAdminAction("APPROVE_${item.itemType}", "ai_review_queue", "Published $pubId to learners")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, revPath)
            Result.failure(e)
        }
    }

    suspend fun rejectReviewItem(itemId: String): Result<Unit> {
        val path = "ai_review_queue/$itemId"
        return try {
            val firestore = requireDb()
            requireAdminUid()
            firestore.document(path).update(
                mapOf("status" to "REJECTED", "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            logAdminAction("REJECT_REVIEW_ITEM", "ai_review_queue", "Rejected $itemId")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePublishedContentMcq(mcq: McqEntity): Result<Unit> {
        val firestore = db ?: return Result.success(Unit)
        return try {
            requireAdminUid()
            val candidateIds = listOf(mcq.id, mcq.id.removePrefix("pub_")).distinct()
            val updates = mapOf(
                "questionHi" to mcq.questionHi.take(1900),
                "optionsHi" to mcq.optionsList(),
                "correctIndex" to mcq.correctIndex.toLong().coerceIn(0L, 3L),
                "explanationHi" to mcq.explanationHi.take(9500),
                "topicHi" to mcq.topicHi.take(190).ifBlank { "विविध" },
                "stemHash" to mcq.stemHash,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            for (docId in candidateIds) {
                val docRef = firestore.collection("published_content").document(docId)
                val snap = docRef.get().await()
                if (snap.exists()) {
                    docRef.update(updates).await()
                    break
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "published_content/${mcq.id}")
            Result.failure(e)
        }
    }

    suspend fun logAdminAction(action: String, targetCollection: String, details: String) {
        val firestore = db ?: return
        val user = auth?.currentUser ?: return
        val logId = "log_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val path = "admin_audit_logs/$logId"
        try {
            requireAdminUid()
            firestore.document(path).set(
                mapOf(
                    "actorUid" to user.uid,
                    "actorEmail" to user.email.orEmpty(),
                    "action" to action.take(115),
                    "targetCollection" to targetCollection.take(115),
                    "details" to details.take(980),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
        }
    }

    private suspend fun commitBatchOpsWithRetry(
        firestore: FirebaseFirestore,
        ops: List<(WriteBatch) -> Unit>,
        maxBatchOps: Int = MAX_WRITE_BATCH_OPS,
        maxRetries: Int = 3
    ) {
        if (ops.isEmpty()) return
        val safeChunkSize = maxBatchOps.coerceIn(1, MAX_WRITE_BATCH_OPS)
        for (chunk in ops.chunked(safeChunkSize)) {
            var attempt = 0
            while (true) {
                attempt++
                try {
                    val batch = firestore.batch()
                    chunk.forEach { op -> op(batch) }
                    batch.commit().await()
                    break
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val nonRetryable = e is FirebaseFirestoreException && e.code in setOf(
                        FirebaseFirestoreException.Code.PERMISSION_DENIED,
                        FirebaseFirestoreException.Code.UNAUTHENTICATED,
                        FirebaseFirestoreException.Code.INVALID_ARGUMENT
                    )
                    if (nonRetryable || attempt >= maxRetries) throw e
                    delay(350L * attempt)
                }
            }
        }
    }

    private fun compareTimestamps(a: Timestamp, b: Timestamp): Int {
        val secCmp = a.seconds.compareTo(b.seconds)
        return if (secCmp != 0) secCmp else a.nanoseconds.compareTo(b.nanoseconds)
    }

    private fun unwrapAndLog(error: Throwable, op: OperationType, path: String, expectedUid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth?.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }
}
