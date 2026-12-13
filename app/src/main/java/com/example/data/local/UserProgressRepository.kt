package com.example.data.local

import android.util.Log
import androidx.room.withTransaction
import com.example.core.Taxonomy
import com.example.data.remote.BookmarkRecord
import com.example.data.remote.FirestoreRepository
import com.example.data.remote.FlashcardReview
import com.example.data.remote.MistakeRecord
import com.example.data.remote.QuizAttempt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Offline-first Single Source of Truth for user quiz history, mistakes, bookmarks,
 * and flashcard SRS reviews. Writes locally to Room immediately with `PENDING` status
 * and reconciles with Firestore in batched operations whenever online.
 */
class UserProgressRepository(
    private val db: VijetaDatabase,
    private val firestoreRepo: FirestoreRepository
) {
    private val quizAttemptDao = db.quizAttemptDao()
    private val mistakeRecordDao = db.mistakeRecordDao()
    private val bookmarkDao = db.bookmarkDao()
    private val flashcardReviewDao = db.flashcardReviewDao()
    private val syncMutex = Mutex()

    fun observeQuizHistory(userId: String): Flow<List<QuizAttempt>> =
        quizAttemptDao.observeHistory(userId).map { rows -> rows.map { it.toDomain() } }

    fun observeMistakes(userId: String): Flow<List<MistakeRecord>> =
        mistakeRecordDao.observeMistakes(userId).map { rows -> rows.map { it.toDomain() } }

    fun observeBookmarks(userId: String): Flow<List<BookmarkRecord>> =
        bookmarkDao.observeBookmarks(userId).map { rows -> rows.map { it.toDomain() } }

    fun observeFlashcardReviews(userId: String): Flow<Map<String, FlashcardReview>> =
        flashcardReviewDao.observeReviews(userId).map { rows ->
            rows.associate { row ->
                val domain = row.toDomain()
                domain.cardId to domain
            }
        }

    suspend fun startQuizAttempt(
        userId: String,
        subjectId: String,
        topicHi: String,
        setIndex: Int,
        mode: String,
        questionIds: List<String>,
        durationSeconds: Int,
        positiveMarksPerQ: Double = 2.0,
        negativeMarksPerQ: Double = 2.0 / 3.0
    ): Result<QuizAttempt> = withContext(Dispatchers.IO) {
        if (questionIds.isEmpty() || questionIds.size > 200) {
            return@withContext Result.failure(IllegalArgumentException("प्रश्नों की संख्या मान्य नहीं है।"))
        }
        val attemptId = "quiz_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val now = System.currentTimeMillis()
        val normSubject = Taxonomy.normalizeSubjectId(subjectId) ?: "samanya_gyan"
        val cleanTopic = topicHi.take(200).ifBlank { "मिश्रित अभ्यास" }
        val safePos = positiveMarksPerQ.coerceIn(0.5, 10.0)
        val safeNeg = negativeMarksPerQ.coerceIn(0.0, safePos)

        val entity = QuizAttemptEntity(
            id = attemptId,
            userId = userId,
            subjectId = normSubject,
            topicHi = cleanTopic,
            setIndex = setIndex.toLong(),
            mode = mode,
            questionIdsJson = encodeStringList(questionIds),
            answersJson = "{}",
            markedIdsJson = "[]",
            currentIndex = 0L,
            remainingSeconds = durationSeconds.toLong(),
            durationSeconds = durationSeconds.toLong(),
            status = "IN_PROGRESS",
            score = 0L,
            netScore = 0.0,
            maxScore = questionIds.size * safePos,
            positiveMarks = safePos,
            negativeMarks = safeNeg,
            correctCount = 0L,
            incorrectCount = 0L,
            skippedCount = 0L,
            timeConsumedSeconds = 0L,
            createdAtMs = now,
            updatedAtMs = now,
            completedAtMs = null,
            syncStatus = SyncStatus.PENDING
        )
        quizAttemptDao.upsert(entity)
        Result.success(entity.toDomain())
    }

    suspend fun saveQuizProgress(
        userId: String,
        attemptId: String,
        answers: Map<String, Int>,
        markedIds: List<String>,
        currentIndex: Int,
        remainingSeconds: Int
    ) = withContext(Dispatchers.IO) {
        val existing = quizAttemptDao.getById(attemptId) ?: return@withContext
        if (existing.userId != userId || existing.status == "COMPLETED") return@withContext
        val answersLong = answers.mapValues { it.value.toLong() }
        val updated = existing.copy(
            answersJson = encodeAnswersMap(answersLong),
            markedIdsJson = encodeStringList(markedIds),
            currentIndex = currentIndex.coerceAtLeast(0).toLong(),
            remainingSeconds = remainingSeconds.coerceAtLeast(0).toLong(),
            updatedAtMs = System.currentTimeMillis(),
            syncStatus = SyncStatus.PENDING
        )
        quizAttemptDao.upsert(updated)
    }

    suspend fun submitQuizAttempt(
        userId: String,
        attempt: QuizAttempt,
        mcqs: List<McqEntity>,
        answers: Map<String, Int>,
        markedIds: List<String>,
        remainingSeconds: Int
    ): Result<QuizAttempt> = withContext(Dispatchers.IO) {
        val existingLocal = quizAttemptDao.getById(attempt.id)
        if (existingLocal?.status == "COMPLETED") {
            return@withContext Result.success(existingLocal.toDomain())
        }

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
        val posPerQ = (existingLocal?.positiveMarks ?: attempt.positiveMarks).coerceIn(0.5, 10.0)
        val negPerQ = (existingLocal?.negativeMarks ?: attempt.negativeMarks).coerceIn(0.0, posPerQ)
        val positiveMarks = correct * posPerQ
        val negativeDeduction = incorrect * negPerQ
        val netScore = positiveMarks - negativeDeduction
        val maxMarks = (existingLocal?.maxScore?.takeIf { it > 0.0 })
            ?: (attempt.maxScore.takeIf { it > 0.0 })
            ?: (mcqs.size * posPerQ)
        val scaledScore = (netScore.coerceAtLeast(0.0) * 100.0).toLong()

        val consumed = (attempt.durationSeconds - remainingSeconds.toLong()).coerceIn(0L, attempt.durationSeconds)
        val answersLong = answers.mapValues { it.value.toLong() }
        val now = System.currentTimeMillis()
        val normSubject = Taxonomy.normalizeSubjectId(attempt.subjectId) ?: "samanya_gyan"

        val completedEntity = QuizAttemptEntity(
            id = attempt.id,
            userId = userId,
            subjectId = normSubject,
            topicHi = attempt.topicHi.take(200).ifBlank { "मिश्रित अभ्यास" },
            setIndex = attempt.setIndex,
            mode = attempt.mode,
            questionIdsJson = encodeStringList(attempt.questionIds),
            answersJson = encodeAnswersMap(answersLong),
            markedIdsJson = encodeStringList(markedIds),
            currentIndex = attempt.currentIndex,
            remainingSeconds = remainingSeconds.coerceAtLeast(0).toLong(),
            durationSeconds = attempt.durationSeconds,
            status = "COMPLETED",
            score = scaledScore,
            netScore = netScore,
            maxScore = maxMarks,
            positiveMarks = posPerQ,
            negativeMarks = negPerQ,
            correctCount = correct.toLong(),
            incorrectCount = incorrect.toLong(),
            skippedCount = skipped.toLong(),
            timeConsumedSeconds = consumed,
            createdAtMs = existingLocal?.createdAtMs ?: attempt.createdAt?.toDate()?.time ?: now,
            updatedAtMs = now,
            completedAtMs = now,
            syncStatus = SyncStatus.PENDING
        )

        val candidateMcqs = mcqs.filter { answers.containsKey(it.id) }
        val mistakeScopedIds = candidateMcqs.map { scopedKey(userId, sanitizeDocId(it.id)) }
        val existingMistakes = if (mistakeScopedIds.isEmpty()) emptyMap() else {
            mistakeScopedIds.chunked(400).flatMap { mistakeRecordDao.getByIds(it) }.associateBy { it.id }
        }

        val updatedMistakes = mutableListOf<MistakeRecordEntity>()
        for (mcq in candidateMcqs) {
            val chosen = answers[mcq.id] ?: continue
            if (chosen !in 0..3) continue
            val remoteDocId = sanitizeDocId(mcq.id)
            val key = scopedKey(userId, remoteDocId)
            val prev = existingMistakes[key]
            val subjectNormalized = Taxonomy.normalizeSubjectId(mcq.subjectId) ?: normSubject

            if (chosen != mcq.correctIndex) {
                if (prev != null) {
                    updatedMistakes.add(
                        prev.copy(
                            wrongCount = (prev.wrongCount + 1L).coerceAtMost(10_000L),
                            lastSelectedIndex = chosen.toLong(),
                            status = "WRONG",
                            updatedAtMs = now,
                            syncStatus = SyncStatus.PENDING
                        )
                    )
                } else {
                    updatedMistakes.add(
                        MistakeRecordEntity(
                            id = key,
                            remoteDocId = remoteDocId,
                            userId = userId,
                            mcqId = mcq.id.take(128),
                            subjectId = subjectNormalized,
                            topicHi = mcq.topicHi.take(200).ifBlank { "सामान्य" },
                            wrongCount = 1L,
                            lastSelectedIndex = chosen.toLong(),
                            status = "WRONG",
                            createdAtMs = now,
                            updatedAtMs = now,
                            syncStatus = SyncStatus.PENDING
                        )
                    )
                }
            } else if (prev != null && prev.status == "WRONG") {
                updatedMistakes.add(
                    prev.copy(
                        status = "CORRECTED",
                        lastSelectedIndex = chosen.toLong(),
                        updatedAtMs = now,
                        syncStatus = SyncStatus.PENDING
                    )
                )
            }
        }

        // Single atomic local Room transaction -> instant UI & analytics update
        db.withTransaction {
            quizAttemptDao.upsert(completedEntity)
            if (updatedMistakes.isNotEmpty()) {
                mistakeRecordDao.upsertAll(updatedMistakes)
            }
        }

        // Attempt batched background sync if Firebase is available (failure never blocks instant results)
        if (canSyncToCloud(userId)) {
            runCatching {
                firestoreRepo.syncCompletedQuizAndMistakesBatched(
                    uid = userId,
                    attempt = completedEntity,
                    mistakes = updatedMistakes
                ).onSuccess { (attemptSynced, syncedMistakeIds) ->
                    db.withTransaction {
                        if (attemptSynced) quizAttemptDao.markSynced(listOf(completedEntity.id))
                        if (syncedMistakeIds.isNotEmpty()) mistakeRecordDao.markSynced(syncedMistakeIds)
                    }
                }
            }
        }

        Result.success(completedEntity.toDomain())
    }

    suspend fun toggleBookmark(
        userId: String,
        itemType: String,
        itemId: String,
        subjectId: String,
        topicHi: String,
        titlePreview: String,
        currentlyBookmarked: Boolean,
        folderName: String = "रिवीजन"
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        val remoteId = "${itemType}_${sanitizeDocId(itemId)}".take(120)
        val key = scopedKey(userId, remoteId)
        val now = System.currentTimeMillis()
        val nextSaved = !currentlyBookmarked
        val existing = bookmarkDao.getById(key)
        val resolvedFolder = folderName.trim().take(60).ifBlank {
            existing?.folderName?.ifBlank { "रिवीजन" } ?: "रिवीजन"
        }

        val entity = BookmarkEntity(
            id = key,
            remoteDocId = remoteId,
            userId = userId,
            itemType = if (itemType == "NOTE") "NOTE" else "MCQ",
            itemId = itemId.take(120),
            subjectId = Taxonomy.normalizeSubjectId(subjectId) ?: "samanya_gyan",
            topicHi = topicHi.take(200).ifBlank { "सामान्य" },
            titlePreview = titlePreview.take(280).ifBlank { itemId },
            createdAtMs = now,
            isDeleted = !nextSaved,
            syncStatus = SyncStatus.PENDING,
            folderName = resolvedFolder
        )
        bookmarkDao.upsert(entity)

        if (canSyncToCloud(userId)) {
            runCatching {
                firestoreRepo.syncBookmarksBatch(userId, listOf(entity)).onSuccess { synced ->
                    if (synced.isNotEmpty()) {
                        if (entity.isDeleted) bookmarkDao.hardDeleteByIds(synced)
                        else bookmarkDao.markSynced(synced)
                    }
                }
            }
        }
        Result.success(nextSaved)
    }

    suspend fun updateBookmarkFolder(
        userId: String,
        itemType: String,
        itemId: String,
        folderName: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val remoteId = "${itemType}_${sanitizeDocId(itemId)}".take(120)
        val key = scopedKey(userId, remoteId)
        val cleanFolder = folderName.trim().take(60).ifBlank { "रिवीजन" }
        val existing = bookmarkDao.getById(key) ?: return@withContext Result.failure(
            IllegalStateException("बुकमार्क नहीं मिला।")
        )
        val updated = existing.copy(folderName = cleanFolder, syncStatus = SyncStatus.PENDING)
        bookmarkDao.upsert(updated)
        if (canSyncToCloud(userId)) {
            runCatching {
                firestoreRepo.syncBookmarksBatch(userId, listOf(updated)).onSuccess { synced ->
                    if (synced.isNotEmpty()) bookmarkDao.markSynced(synced)
                }
            }
        }
        Result.success(Unit)
    }

    suspend fun recordFlashcardReview(
        userId: String,
        cardId: String,
        subjectId: String,
        mastered: Boolean
    ): Result<FlashcardReview> = withContext(Dispatchers.IO) {
        val safeId = sanitizeDocId(cardId)
        val key = scopedKey(userId, safeId)
        val existing = flashcardReviewDao.getById(key)
        val now = System.currentTimeMillis()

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
        val nextReviewMs = now + (newInterval * 86_400_000L)
        val state = if (mastered) "MASTERED" else "AGAIN"

        val entity = FlashcardReviewEntity(
            id = key,
            remoteDocId = safeId,
            userId = userId,
            cardId = safeId,
            subjectId = Taxonomy.normalizeSubjectId(subjectId) ?: "samanya_gyan",
            reviewState = state,
            repetitionCount = newReps,
            easeFactor = newEase,
            intervalDays = newInterval,
            nextReviewEpochMs = nextReviewMs,
            createdAtMs = existing?.createdAtMs ?: now,
            updatedAtMs = now,
            syncStatus = SyncStatus.PENDING
        )
        flashcardReviewDao.upsert(entity)

        if (canSyncToCloud(userId)) {
            runCatching {
                firestoreRepo.syncFlashcardReviewsBatch(userId, listOf(entity)).onSuccess { synced ->
                    if (synced.isNotEmpty()) flashcardReviewDao.markSynced(synced)
                }
            }
        }
        Result.success(entity.toDomain())
    }

    /**
     * Pushes all locally pending user progress records to Firestore in batched writes,
     * then pulls any missing/newer remote progress records into Room (without overwriting
     * items still marked `PENDING` locally).
     */
    suspend fun syncAndReconcile(userId: String) = withContext(Dispatchers.IO) {
        if (!canSyncToCloud(userId)) return@withContext
        syncMutex.withLock {
            try {
                pushPendingToCloudLocked(userId)
                pullRemoteProgressIntoRoomLocked(userId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("UserProgressRepo", "Background sync skipped/retrying later", e)
            }
        }
    }

    suspend fun syncPendingOnly(userId: String) = withContext(Dispatchers.IO) {
        if (!canSyncToCloud(userId)) return@withContext
        syncMutex.withLock {
            try {
                pushPendingToCloudLocked(userId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("UserProgressRepo", "Pending push skipped/retrying later", e)
            }
        }
    }

    private suspend fun pushPendingToCloudLocked(userId: String) {
        val pendingAttempts = quizAttemptDao.getPendingSync(userId)
        if (pendingAttempts.isNotEmpty()) {
            firestoreRepo.syncQuizAttemptsBatch(userId, pendingAttempts).onSuccess { syncedIds ->
                if (syncedIds.isNotEmpty()) quizAttemptDao.markSynced(syncedIds)
            }
        }

        val pendingMistakes = mistakeRecordDao.getPendingSync(userId)
        if (pendingMistakes.isNotEmpty()) {
            firestoreRepo.syncMistakesBatch(userId, pendingMistakes).onSuccess { syncedIds ->
                if (syncedIds.isNotEmpty()) mistakeRecordDao.markSynced(syncedIds)
            }
        }

        val pendingBookmarks = bookmarkDao.getPendingSync(userId)
        if (pendingBookmarks.isNotEmpty()) {
            val toDelete = pendingBookmarks.filter { it.isDeleted }.map { it.id }.toSet()
            firestoreRepo.syncBookmarksBatch(userId, pendingBookmarks).onSuccess { syncedIds ->
                if (syncedIds.isNotEmpty()) {
                    val delIds = syncedIds.filter { it in toDelete }
                    val keepIds = syncedIds.filter { it !in toDelete }
                    if (delIds.isNotEmpty()) bookmarkDao.hardDeleteByIds(delIds)
                    if (keepIds.isNotEmpty()) bookmarkDao.markSynced(keepIds)
                }
            }
        }

        val pendingReviews = flashcardReviewDao.getPendingSync(userId)
        if (pendingReviews.isNotEmpty()) {
            firestoreRepo.syncFlashcardReviewsBatch(userId, pendingReviews).onSuccess { syncedIds ->
                if (syncedIds.isNotEmpty()) flashcardReviewDao.markSynced(syncedIds)
            }
        }
    }

    private suspend fun pullRemoteProgressIntoRoomLocked(userId: String) {
        val remoteAttempts = firestoreRepo.fetchRemoteQuizAttempts(userId).getOrNull()
        val remoteMistakes = firestoreRepo.fetchRemoteMistakes(userId).getOrNull()
        val remoteBookmarks = firestoreRepo.fetchRemoteBookmarks(userId).getOrNull()
        val remoteReviews = firestoreRepo.fetchRemoteFlashcardReviews(userId).getOrNull()

        val pendingAttemptIds = quizAttemptDao.getPendingSync(userId).mapTo(hashSetOf()) { it.id }
        val pendingMistakeIds = mistakeRecordDao.getPendingSync(userId).mapTo(hashSetOf()) { it.id }
        val pendingBookmarkIds = bookmarkDao.getPendingSync(userId).mapTo(hashSetOf()) { it.id }
        val pendingReviewIds = flashcardReviewDao.getPendingSync(userId).mapTo(hashSetOf()) { it.id }

        db.withTransaction {
            remoteAttempts?.let { list ->
                val toUpsert = list
                    .map { it.toEntity(userIdOverride = userId, syncStatus = SyncStatus.SYNCED) }
                    .filter { it.id !in pendingAttemptIds }
                if (toUpsert.isNotEmpty()) quizAttemptDao.upsertAll(toUpsert)
            }
            remoteMistakes?.let { list ->
                val toUpsert = list
                    .map { it.toEntity(userIdOverride = userId, syncStatus = SyncStatus.SYNCED) }
                    .filter { it.id !in pendingMistakeIds }
                if (toUpsert.isNotEmpty()) mistakeRecordDao.upsertAll(toUpsert)
            }
            remoteBookmarks?.let { list ->
                val toUpsert = list
                    .map { it.toEntity(userIdOverride = userId, isDeleted = false, syncStatus = SyncStatus.SYNCED) }
                    .filter { it.id !in pendingBookmarkIds }
                if (toUpsert.isNotEmpty()) bookmarkDao.upsertAll(toUpsert)
            }
            remoteReviews?.let { list ->
                val toUpsert = list
                    .map { it.toEntity(userIdOverride = userId, syncStatus = SyncStatus.SYNCED) }
                    .filter { it.id !in pendingReviewIds }
                if (toUpsert.isNotEmpty()) flashcardReviewDao.upsertAll(toUpsert)
            }
        }
    }

    suspend fun clearUserProgressLocal(userId: String) = withContext(Dispatchers.IO) {
        if (userId.isBlank()) return@withContext
        db.withTransaction {
            quizAttemptDao.deleteAllForUser(userId)
            mistakeRecordDao.deleteAllForUser(userId)
            bookmarkDao.deleteAllForUser(userId)
            flashcardReviewDao.deleteAllForUser(userId)
        }
    }

    private fun canSyncToCloud(userId: String): Boolean {
        return userId.isNotBlank() &&
            userId != "offline_demo_user" &&
            firestoreRepo.isFirebaseAvailable
    }
}
