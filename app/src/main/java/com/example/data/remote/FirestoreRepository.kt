package com.example.data.remote

import android.annotation.SuppressLint
import android.content.Context
import com.example.core.OperationType
import com.example.core.Taxonomy
import com.example.core.ensureFirebaseInitialized
import com.example.core.handleFirestoreError
import com.example.data.local.ImportJobEntity
import com.example.data.local.McqEntity
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.firestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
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

    private fun requireUserId(): String {
        return auth?.currentUser?.uid
            ?: throw IllegalStateException("Google Sign-In आवश्यक है।")
    }

    suspend fun ensureUserProfile(): Result<Unit> {
        val firestore = db ?: return Result.success(Unit)
        val user = auth?.currentUser
            ?: return Result.failure(IllegalStateException("उपयोगकर्ता साइन-इन नहीं है।"))
        val uid = user.uid
        val path = "users/$uid"
        return try {
            val docRef = firestore.collection("users").document(uid)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to (user.displayName?.takeIf { it.isNotBlank() } ?: "विजेता अभ्यर्थी"),
                    "email" to user.email.orEmpty(),
                    "photoUrl" to (user.photoUrl?.toString().orEmpty()),
                    "totalSolved" to 0L,
                    "totalCorrect" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                val updates = mapOf(
                    "displayName" to (user.displayName?.takeIf { it.isNotBlank() }
                        ?: snap.getString("displayName") ?: "विजेता अभ्यर्थी"),
                    "email" to (user.email ?: snap.getString("email").orEmpty()),
                    "photoUrl" to (user.photoUrl?.toString() ?: snap.getString("photoUrl").orEmpty()),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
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

    suspend fun checkIsAdmin(): Boolean {
        val firestore = db ?: return false
        val user = auth?.currentUser ?: return false
        if (user.isEmailVerified && user.email == "its4samyak@gmail.com") return true
        return try {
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
        if (firestore == null) {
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

    fun observeQuizHistory(userId: String): Flow<List<QuizAttempt>> = flow {
        val firestore = db
        if (firestore == null) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$userId/quiz_attempts"
        emitAll(
            firestore.collection("users").document(userId).collection("quiz_attempts")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(60)
                .snapshots()
                .map { it.toObjects(QuizAttempt::class.java, estimate) }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeMistakes(userId: String): Flow<List<MistakeRecord>> = flow {
        val firestore = db
        if (firestore == null) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$userId/mistakes"
        emitAll(
            firestore.collection("users").document(userId).collection("mistakes")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(MistakeRecord::class.java, estimate) }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeBookmarks(userId: String): Flow<List<BookmarkRecord>> = flow {
        val firestore = db
        if (firestore == null) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$userId/bookmarks"
        emitAll(
            firestore.collection("users").document(userId).collection("bookmarks")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(BookmarkRecord::class.java, estimate) }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeFlashcardReviews(userId: String): Flow<List<FlashcardReview>> = flow {
        val firestore = db
        if (firestore == null) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$userId/flashcard_reviews"
        emitAll(
            firestore.collection("users").document(userId).collection("flashcard_reviews")
                .snapshots()
                .map { it.toObjects(FlashcardReview::class.java, estimate) }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeApprovedPublishedContent(): Flow<List<PublishedContent>> = flow {
        val firestore = db
        if (firestore == null) {
            emit(emptyList())
            return@flow
        }
        val path = "published_content"
        emitAll(
            firestore.collection(path)
                .whereEqualTo("status", "APPROVED")
                .snapshots()
                .map { it.toObjects(PublishedContent::class.java, estimate) }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, auth?.currentUser?.uid.orEmpty())
                    throw error
                }
        )
    }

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
            require(questionIds.isNotEmpty() && questionIds.size <= 100) { "प्रश्नों की संख्या मान्य नहीं है।" }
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

    suspend fun saveQuizProgress(
        attemptId: String,
        answers: Map<String, Int>,
        markedIds: List<String>,
        currentIndex: Int,
        remainingSeconds: Int
    ): Result<Unit> {
        val firestore = db ?: return Result.success(Unit)
        val uid = auth?.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Sign in required"))
        val path = "users/$uid/quiz_attempts/$attemptId"
        return try {
            val answersLong = answers.mapValues { it.value.toLong() }
            firestore.document(path).update(
                mapOf(
                    "answers" to answersLong,
                    "markedIds" to markedIds,
                    "currentIndex" to currentIndex.toLong(),
                    "remainingSeconds" to remainingSeconds.coerceAtLeast(0).toLong(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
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
        // Authoritative calculation against MCQ correctIndex
        var correct = 0
        var incorrect = 0
        var skipped = 0
        for (mcq in mcqs) {
            val chosen = answers[mcq.id]
            if (chosen == null) {
                skipped++
            } else if (chosen == mcq.correctIndex) {
                correct++
            } else {
                incorrect++
            }
        }
        val consumed = (attempt.durationSeconds - remainingSeconds.toLong()).coerceIn(0L, attempt.durationSeconds)
        val answersLong = answers.mapValues { it.value.toLong() }

        val firestore = db
        val firebaseAuth = auth
        if (firestore == null || firebaseAuth == null) {
            return Result.success(
                attempt.copy(
                    answers = answersLong,
                    markedIds = markedIds,
                    remainingSeconds = remainingSeconds.coerceAtLeast(0).toLong(),
                    status = "COMPLETED",
                    score = correct.toLong(),
                    correctCount = correct.toLong(),
                    incorrectCount = incorrect.toLong(),
                    skippedCount = skipped.toLong(),
                    timeConsumedSeconds = consumed
                )
            )
        }

        val uid = firebaseAuth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Sign in required"))
        val attemptPath = "users/$uid/quiz_attempts/${attempt.id}"
        return try {
            // Prevent duplicate submission
            val remote = firestore.document(attemptPath).get().await().toObject(QuizAttempt::class.java, estimate)
            if (remote?.status == "COMPLETED") {
                return Result.success(remote)
            }

            firestore.document(attemptPath).update(
                mapOf(
                    "answers" to answersLong,
                    "markedIds" to markedIds,
                    "remainingSeconds" to remainingSeconds.coerceAtLeast(0).toLong(),
                    "status" to "COMPLETED",
                    "score" to correct.toLong(),
                    "correctCount" to correct.toLong(),
                    "incorrectCount" to incorrect.toLong(),
                    "skippedCount" to skipped.toLong(),
                    "timeConsumedSeconds" to consumed,
                    "completedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // Update user cumulative totals
            val answeredCount = (correct + incorrect).toLong()
            if (answeredCount > 0L) {
                val userRef = firestore.collection("users").document(uid)
                userRef.update(
                    mapOf(
                        "totalSolved" to FieldValue.increment(answeredCount),
                        "totalCorrect" to FieldValue.increment(correct.toLong()),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            // Update mistake bank for wrong or corrected answers
            for (mcq in mcqs) {
                val chosen = answers[mcq.id] ?: continue
                val mistakeId = mcq.id.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
                val mistakeRef = firestore.collection("users").document(uid).collection("mistakes").document(mistakeId)
                val existingSnap = mistakeRef.get().await()
                if (chosen != mcq.correctIndex) {
                    if (existingSnap.exists()) {
                        mistakeRef.update(
                            mapOf(
                                "wrongCount" to FieldValue.increment(1L),
                                "lastSelectedIndex" to chosen.toLong(),
                                "status" to "WRONG",
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    } else {
                        mistakeRef.set(
                            mapOf(
                                "userId" to uid,
                                "mcqId" to mcq.id,
                                "subjectId" to mcq.subjectId,
                                "topicHi" to mcq.topicHi.take(200),
                                "wrongCount" to 1L,
                                "lastSelectedIndex" to chosen.toLong(),
                                "status" to "WRONG",
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                } else if (existingSnap.exists() && existingSnap.getString("status") == "WRONG") {
                    mistakeRef.update(
                        mapOf(
                            "status" to "CORRECTED",
                            "lastSelectedIndex" to chosen.toLong(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            val updatedAttempt = attempt.copy(
                answers = answersLong,
                markedIds = markedIds,
                remainingSeconds = remainingSeconds.coerceAtLeast(0).toLong(),
                status = "COMPLETED",
                score = correct.toLong(),
                correctCount = correct.toLong(),
                incorrectCount = incorrect.toLong(),
                skippedCount = skipped.toLong(),
                timeConsumedSeconds = consumed
            )
            Result.success(updatedAttempt)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, attemptPath)
            Result.failure(e)
        }
    }

    suspend fun toggleBookmark(
        itemType: String,
        itemId: String,
        subjectId: String,
        topicHi: String,
        titlePreview: String,
        currentlyBookmarked: Boolean
    ): Result<Boolean> {
        val firestore = db ?: return Result.success(!currentlyBookmarked)
        val uid = auth?.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Sign in required"))
        val safeItemId = itemId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        val docId = "${itemType}_$safeItemId".take(120)
        val path = "users/$uid/bookmarks/$docId"
        return try {
            val docRef = firestore.document(path)
            if (currentlyBookmarked) {
                docRef.delete().await()
                Result.success(false)
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "itemType" to itemType,
                        "itemId" to itemId.take(120),
                        "subjectId" to (Taxonomy.normalizeSubjectId(subjectId) ?: "samanya_gyan"),
                        "topicHi" to topicHi.take(200).ifBlank { "सामान्य" },
                        "titlePreview" to titlePreview.take(280).ifBlank { itemId },
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                Result.success(true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun recordFlashcardReview(
        cardId: String,
        subjectId: String,
        mastered: Boolean,
        existing: FlashcardReview?
    ): Result<Unit> {
        val firestore = db ?: return Result.success(Unit)
        val uid = auth?.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Sign in required"))
        val safeId = cardId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
        val path = "users/$uid/flashcard_reviews/$safeId"
        return try {
            val prevReps = existing?.repetitionCount ?: 0L
            val prevEase = existing?.easeFactor ?: 2.5
            val prevInterval = existing?.intervalDays ?: 0L

            val newReps = if (mastered) prevReps + 1L else 0L
            val newEase = if (mastered) (prevEase + 0.1).coerceAtMost(3.5) else (prevEase - 0.2).coerceAtLeast(1.3)
            val newInterval = if (!mastered) {
                0L
            } else when (newReps) {
                1L -> 1L
                2L -> 3L
                else -> (prevInterval.coerceAtLeast(1L) * newEase).toLong().coerceAtMost(180L)
            }
            val nextReviewMs = System.currentTimeMillis() + (newInterval * 86_400_000L)
            val state = if (mastered) "MASTERED" else "AGAIN"

            val docRef = firestore.document(path)
            if (existing == null) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "cardId" to safeId,
                        "subjectId" to (Taxonomy.normalizeSubjectId(subjectId) ?: "samanya_gyan"),
                        "reviewState" to state,
                        "repetitionCount" to newReps,
                        "easeFactor" to newEase,
                        "intervalDays" to newInterval,
                        "nextReviewEpochMs" to nextReviewMs,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "reviewState" to state,
                        "repetitionCount" to newReps,
                        "easeFactor" to newEase,
                        "intervalDays" to newInterval,
                        "nextReviewEpochMs" to nextReviewMs,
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

    suspend fun fetchTotalUsersCount(): Int {
        val firestore = db ?: return 0
        return try {
            requireAdminUid()
            firestore.collection("users").get().await().size()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "users")
            0
        }
    }

    suspend fun syncAdminImportJob(job: ImportJobEntity): Result<Unit> {
        val safeId = job.id.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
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
            var query: Query = firestore.collection("published_content")
            if (!contentType.isNullOrBlank()) {
                query = query.whereEqualTo("contentType", contentType)
            }
            if (!subjectId.isNullOrBlank()) {
                query = query.whereEqualTo("subjectId", subjectId)
            }
            val docs = query.get().await().documents
            var deleted = 0
            for (chunk in docs.chunked(400)) {
                val batch = firestore.batch()
                chunk.forEach { doc -> batch.delete(doc.reference) }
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
            for (oldId in currentApprovedIds) {
                if (oldId != blueprintId) {
                    firestore.collection("ai_pattern_blueprints").document(oldId).update(
                        mapOf("status" to "ARCHIVED", "updatedAt" to FieldValue.serverTimestamp())
                    ).await()
                }
            }
            firestore.document(path).update(
                mapOf("status" to "APPROVED", "updatedAt" to FieldValue.serverTimestamp())
            ).await()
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
        var saved = 0
        return try {
            val firestore = requireDb()
            val uid = requireAdminUid()
            for (item in items) {
                val id = "rev_${UUID.randomUUID().toString().replace("-", "").take(14)}"
                val path = "ai_review_queue/$id"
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
                firestore.document(path).set(payload).await()
                saved++
            }
            Result.success(saved)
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

            firestore.document(revPath).update(reviewUpdates).await()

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

            firestore.document(pubPath).set(pubPayload).await()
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
