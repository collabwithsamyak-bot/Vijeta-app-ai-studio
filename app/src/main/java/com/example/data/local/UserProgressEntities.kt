package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.data.remote.BookmarkRecord
import com.example.data.remote.FlashcardReview
import com.example.data.remote.MistakeRecord
import com.example.data.remote.QuizAttempt
import com.google.firebase.Timestamp
import org.json.JSONArray
import org.json.JSONObject
import java.util.Date

object SyncStatus {
    const val PENDING = "PENDING"
    const val SYNCED = "SYNCED"
}

@Entity(
    tableName = "quiz_attempts",
    indices = [
        Index(value = ["userId", "updatedAtMs"]),
        Index(value = ["userId", "status"]),
        Index(value = ["userId", "syncStatus"])
    ]
)
data class QuizAttemptEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val subjectId: String,
    val topicHi: String,
    val setIndex: Long = 0L,
    val mode: String = "SET",
    val questionIdsJson: String = "[]",
    val answersJson: String = "{}",
    val markedIdsJson: String = "[]",
    val currentIndex: Long = 0L,
    val remainingSeconds: Long = 1500L,
    val durationSeconds: Long = 1500L,
    val status: String = "IN_PROGRESS",
    val score: Long = 0L,
    val netScore: Double = 0.0,
    val maxScore: Double = 0.0,
    val positiveMarks: Double = 2.0,
    val negativeMarks: Double = 2.0 / 3.0,
    val correctCount: Long = 0L,
    val incorrectCount: Long = 0L,
    val skippedCount: Long = 0L,
    val timeConsumedSeconds: Long = 0L,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
    val completedAtMs: Long? = null,
    val syncStatus: String = SyncStatus.PENDING
) {
    fun toDomain(): QuizAttempt {
        val qIds = decodeStringList(questionIdsJson)
        val resolvedMax = if (maxScore > 0.0) maxScore else qIds.size * positiveMarks
        val resolvedNet = if (netScore != 0.0 || score == 0L) netScore else score / 100.0
        return QuizAttempt(
            id = id,
            userId = userId,
            subjectId = subjectId,
            topicHi = topicHi,
            setIndex = setIndex,
            mode = mode,
            questionIds = qIds,
            answers = decodeAnswersMap(answersJson),
            markedIds = decodeStringList(markedIdsJson),
            currentIndex = currentIndex,
            remainingSeconds = remainingSeconds,
            durationSeconds = durationSeconds,
            status = status,
            score = score,
            netScore = resolvedNet,
            maxScore = resolvedMax,
            positiveMarks = positiveMarks,
            negativeMarks = negativeMarks,
            correctCount = correctCount,
            incorrectCount = incorrectCount,
            skippedCount = skippedCount,
            timeConsumedSeconds = timeConsumedSeconds,
            createdAt = Timestamp(Date(createdAtMs)),
            updatedAt = Timestamp(Date(updatedAtMs)),
            completedAt = completedAtMs?.let { Timestamp(Date(it)) }
        )
    }
}

@Entity(
    tableName = "mistake_records",
    indices = [
        Index(value = ["userId", "updatedAtMs"]),
        Index(value = ["userId", "status"]),
        Index(value = ["userId", "syncStatus"])
    ]
)
data class MistakeRecordEntity(
    @PrimaryKey val id: String,
    val remoteDocId: String,
    val userId: String,
    val mcqId: String,
    val subjectId: String,
    val topicHi: String,
    val wrongCount: Long = 1L,
    val lastSelectedIndex: Long = -1L,
    val status: String = "WRONG",
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
    val syncStatus: String = SyncStatus.PENDING
) {
    fun toDomain(): MistakeRecord = MistakeRecord(
        id = remoteDocId,
        userId = userId,
        mcqId = mcqId,
        subjectId = subjectId,
        topicHi = topicHi,
        wrongCount = wrongCount,
        lastSelectedIndex = lastSelectedIndex,
        status = status,
        createdAt = Timestamp(Date(createdAtMs)),
        updatedAt = Timestamp(Date(updatedAtMs))
    )
}

@Entity(
    tableName = "bookmarks",
    indices = [
        Index(value = ["userId", "createdAtMs"]),
        Index(value = ["userId", "isDeleted"]),
        Index(value = ["userId", "syncStatus"])
    ]
)
data class BookmarkEntity(
    @PrimaryKey val id: String,
    val remoteDocId: String,
    val userId: String,
    val itemType: String = "MCQ",
    val itemId: String,
    val subjectId: String,
    val topicHi: String,
    val titlePreview: String,
    val createdAtMs: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
    val syncStatus: String = SyncStatus.PENDING,
    val folderName: String = "रिवीजन"
) {
    fun toDomain(): BookmarkRecord = BookmarkRecord(
        id = remoteDocId,
        userId = userId,
        itemType = itemType,
        itemId = itemId,
        subjectId = subjectId,
        topicHi = topicHi,
        titlePreview = titlePreview,
        folderName = folderName,
        createdAt = Timestamp(Date(createdAtMs))
    )
}

@Entity(
    tableName = "flashcard_reviews",
    indices = [
        Index(value = ["userId", "updatedAtMs"]),
        Index(value = ["userId", "reviewState"]),
        Index(value = ["userId", "syncStatus"])
    ]
)
data class FlashcardReviewEntity(
    @PrimaryKey val id: String,
    val remoteDocId: String,
    val userId: String,
    val cardId: String,
    val subjectId: String,
    val reviewState: String = "AGAIN",
    val repetitionCount: Long = 0L,
    val easeFactor: Double = 2.5,
    val intervalDays: Long = 1L,
    val nextReviewEpochMs: Long = 0L,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
    val syncStatus: String = SyncStatus.PENDING
) {
    fun toDomain(): FlashcardReview = FlashcardReview(
        id = remoteDocId,
        userId = userId,
        cardId = cardId,
        subjectId = subjectId,
        reviewState = reviewState,
        repetitionCount = repetitionCount,
        easeFactor = easeFactor,
        intervalDays = intervalDays,
        nextReviewEpochMs = nextReviewEpochMs,
        createdAt = Timestamp(Date(createdAtMs)),
        updatedAt = Timestamp(Date(updatedAtMs))
    )
}

fun QuizAttempt.toEntity(userIdOverride: String = userId, syncStatus: String = SyncStatus.SYNCED): QuizAttemptEntity {
    val now = System.currentTimeMillis()
    return QuizAttemptEntity(
        id = id,
        userId = userIdOverride.ifBlank { userId },
        subjectId = subjectId,
        topicHi = topicHi,
        setIndex = setIndex,
        mode = mode,
        questionIdsJson = encodeStringList(questionIds),
        answersJson = encodeAnswersMap(answers),
        markedIdsJson = encodeStringList(markedIds),
        currentIndex = currentIndex,
        remainingSeconds = remainingSeconds,
        durationSeconds = durationSeconds,
        status = status,
        score = score,
        netScore = if (netScore != 0.0 || score == 0L) netScore else score / 100.0,
        maxScore = if (maxScore > 0.0) maxScore else questionIds.size * positiveMarks,
        positiveMarks = positiveMarks,
        negativeMarks = negativeMarks,
        correctCount = correctCount,
        incorrectCount = incorrectCount,
        skippedCount = skippedCount,
        timeConsumedSeconds = timeConsumedSeconds,
        createdAtMs = createdAt?.toDate()?.time ?: now,
        updatedAtMs = updatedAt?.toDate()?.time ?: now,
        completedAtMs = completedAt?.toDate()?.time,
        syncStatus = syncStatus
    )
}

fun MistakeRecord.toEntity(userIdOverride: String = userId, syncStatus: String = SyncStatus.SYNCED): MistakeRecordEntity {
    val now = System.currentTimeMillis()
    val uid = userIdOverride.ifBlank { userId }
    val remoteId = id.ifBlank { sanitizeDocId(mcqId) }
    return MistakeRecordEntity(
        id = scopedKey(uid, remoteId),
        remoteDocId = remoteId,
        userId = uid,
        mcqId = mcqId,
        subjectId = subjectId,
        topicHi = topicHi,
        wrongCount = wrongCount,
        lastSelectedIndex = lastSelectedIndex,
        status = status,
        createdAtMs = createdAt?.toDate()?.time ?: now,
        updatedAtMs = updatedAt?.toDate()?.time ?: now,
        syncStatus = syncStatus
    )
}

fun BookmarkRecord.toEntity(
    userIdOverride: String = userId,
    isDeleted: Boolean = false,
    syncStatus: String = SyncStatus.SYNCED
): BookmarkEntity {
    val now = System.currentTimeMillis()
    val uid = userIdOverride.ifBlank { userId }
    val remoteId = id.ifBlank { "${itemType}_${sanitizeDocId(itemId)}".take(120) }
    return BookmarkEntity(
        id = scopedKey(uid, remoteId),
        remoteDocId = remoteId,
        userId = uid,
        itemType = itemType,
        itemId = itemId,
        subjectId = subjectId,
        topicHi = topicHi,
        titlePreview = titlePreview,
        createdAtMs = createdAt?.toDate()?.time ?: now,
        isDeleted = isDeleted,
        syncStatus = syncStatus,
        folderName = folderName.ifBlank { "रिवीजन" }
    )
}

fun FlashcardReview.toEntity(userIdOverride: String = userId, syncStatus: String = SyncStatus.SYNCED): FlashcardReviewEntity {
    val now = System.currentTimeMillis()
    val uid = userIdOverride.ifBlank { userId }
    val remoteId = id.ifBlank { sanitizeDocId(cardId) }
    return FlashcardReviewEntity(
        id = scopedKey(uid, remoteId),
        remoteDocId = remoteId,
        userId = uid,
        cardId = cardId.ifBlank { remoteId },
        subjectId = subjectId,
        reviewState = reviewState,
        repetitionCount = repetitionCount,
        easeFactor = easeFactor,
        intervalDays = intervalDays,
        nextReviewEpochMs = nextReviewEpochMs,
        createdAtMs = createdAt?.toDate()?.time ?: now,
        updatedAtMs = updatedAt?.toDate()?.time ?: now,
        syncStatus = syncStatus
    )
}

fun sanitizeDocId(raw: String): String =
    raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120).ifBlank { "doc" }

fun scopedKey(userId: String, remoteDocId: String): String =
    "${userId}__${remoteDocId}"

fun encodeStringList(list: List<String>): String = JSONArray(list).toString()

fun decodeStringList(json: String): List<String> = runCatching {
    val arr = JSONArray(json)
    List(arr.length()) { idx -> arr.optString(idx) }.filter { it.isNotEmpty() }
}.getOrDefault(emptyList())

fun encodeAnswersMap(map: Map<String, Long>): String = JSONObject().apply {
    map.forEach { (k, v) -> put(k, v) }
}.toString()

fun decodeAnswersMap(json: String): Map<String, Long> = runCatching {
    val obj = JSONObject(json)
    val result = LinkedHashMap<String, Long>(obj.length())
    val keys = obj.keys()
    while (keys.hasNext()) {
        val k = keys.next()
        result[k] = obj.optLong(k, 0L)
    }
    result
}.getOrDefault(emptyMap())
