package com.example.data.remote

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val photoUrl: String = "",
    val totalSolved: Long = 0L,
    val totalCorrect: Long = 0L,
    val activeSessionId: String = "",
    val targetExams: List<String> = emptyList(),
    val dailyGoal: Long = 25L,
    val positiveMarks: Double = 2.0,
    val negativeMarks: Double = 2.0 / 3.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class QuizAttempt(
    @DocumentId val id: String = "",
    val userId: String = "",
    val subjectId: String = "",
    val topicHi: String = "",
    val setIndex: Long = 0L,
    val mode: String = "SET", // SET | MIX | MISTAKES | AI_NEW
    val questionIds: List<String> = emptyList(),
    val answers: Map<String, Long> = emptyMap(),
    val markedIds: List<String> = emptyList(),
    val currentIndex: Long = 0L,
    val remainingSeconds: Long = 1500L,
    val durationSeconds: Long = 1500L,
    val status: String = "IN_PROGRESS", // IN_PROGRESS | COMPLETED
    val score: Long = 0L,
    val netScore: Double = 0.0,
    val maxScore: Double = 0.0,
    val positiveMarks: Double = 2.0,
    val negativeMarks: Double = 2.0 / 3.0,
    val correctCount: Long = 0L,
    val incorrectCount: Long = 0L,
    val skippedCount: Long = 0L,
    val timeConsumedSeconds: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    val completedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MistakeRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val mcqId: String = "",
    val subjectId: String = "",
    val topicHi: String = "",
    val wrongCount: Long = 1L,
    val lastSelectedIndex: Long = -1L,
    val status: String = "WRONG", // WRONG | CORRECTED
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BookmarkRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val itemType: String = "MCQ", // MCQ | NOTE
    val itemId: String = "",
    val subjectId: String = "",
    val topicHi: String = "",
    val titlePreview: String = "",
    val folderName: String = "रिवीजन",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FlashcardReview(
    @DocumentId val id: String = "",
    val userId: String = "",
    val cardId: String = "",
    val subjectId: String = "",
    val reviewState: String = "AGAIN", // AGAIN | MASTERED
    val repetitionCount: Long = 0L,
    val easeFactor: Double = 2.5,
    val intervalDays: Long = 1L,
    val nextReviewEpochMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PublishedContent(
    @DocumentId val id: String = "",
    val contentType: String = "NOTE", // NOTE | MCQ | FLASHCARD
    val subjectId: String = "",
    val topicHi: String = "",
    val status: String = "APPROVED",
    val source: String = "ai_exam_brain",
    @get:PropertyName("isAutoAddedFromExam") @PropertyName("isAutoAddedFromExam")
    val isAutoAddedFromExam: Boolean = false,
    @get:PropertyName("isAiGenerated") @PropertyName("isAiGenerated")
    val isAiGenerated: Boolean = false,
    @get:PropertyName("isCurrentAffairs") @PropertyName("isCurrentAffairs")
    val isCurrentAffairs: Boolean = false,
    val titleHi: String? = null,
    val contentHi: String? = null,
    val titleEn: String? = null,
    val contentEn: String? = null,
    val frontHi: String? = null,
    val backHi: String? = null,
    val frontEn: String? = null,
    val backEn: String? = null,
    val questionHi: String? = null,
    val optionsHi: List<String> = emptyList(),
    val correctIndex: Long? = null,
    val explanationHi: String? = null,
    val questionEn: String? = null,
    val optionsEn: List<String> = emptyList(),
    val explanationEn: String? = null,
    val examSource: String? = null,
    val difficulty: String? = null,
    val pageRef: String? = null,
    val blueprintId: String? = null,
    val stemHash: String? = null,
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AiExamJob(
    @DocumentId val id: String = "",
    val examName: String = "",
    val examYear: String = "",
    val paperShift: String = "",
    val source: String = "",
    val inputType: String = "TEXT", // TEXT | JSON | IMAGE | PDF
    val status: String = "QUEUED", // QUEUED | PROCESSING | REVIEW_REQUIRED | COMPLETED | FAILED
    val extractedCount: Long = 0L,
    val progressPct: Long = 0L,
    val stageMessage: String = "",
    val paperHash: String = "",
    val attemptCount: Long = 1L,
    val failureLog: String = "",
    val localStagingId: String = "",
    val errorMessage: String? = null,
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AiPatternBlueprint(
    @DocumentId val id: String = "",
    val version: Long = 1L,
    val examName: String = "",
    val examYear: String = "",
    val status: String = "PENDING", // PENDING | APPROVED | ARCHIVED
    val directFactualPct: Long = 0L,
    val statementBasedPct: Long = 0L,
    val assertionReasonPct: Long = 0L,
    val matchFollowingPct: Long = 0L,
    val chronologicalPct: Long = 0L,
    val easyPct: Long = 30L,
    val mediumPct: Long = 50L,
    val hardPct: Long = 20L,
    val difficultySummary: String = "",
    val trapPatterns: String = "",
    val topicWeightage: String = "",
    val repeatedConcepts: String = "",
    val confidenceLevel: String = "",
    val sourcePaper: String = "",
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AiReviewItem(
    @DocumentId val id: String = "",
    val itemType: String = "AI_MCQ", // NOTE_GAP | AI_MCQ | EXTRACTED_MCQ
    val status: String = "PENDING", // PENDING | APPROVED | REJECTED
    val subjectId: String = "",
    val topicHi: String = "",
    val uncertain: Boolean = false,
    val titleHi: String? = null,
    val contentHi: String? = null,
    val questionHi: String? = null,
    val optionsHi: List<String> = emptyList(),
    val correctIndex: Long? = null,
    val explanationHi: String? = null,
    val examSource: String? = null,
    val questionType: String? = null,
    val difficulty: String? = null,
    val pageRef: String? = null,
    val blueprintId: String? = null,
    val stemHash: String? = null,
    val sourceNoteIds: List<String> = emptyList(),
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AdminAuditLog(
    @DocumentId val id: String = "",
    val actorUid: String = "",
    val actorEmail: String = "",
    val action: String = "",
    val targetCollection: String = "",
    val details: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AdminImportJob(
    @DocumentId val id: String = "",
    val filename: String = "",
    val fileSizeBytes: Long = 0L,
    val sha256Checksum: String = "",
    val importType: String = "MCQS",
    val totalRecords: Long = 0L,
    val processedRecords: Long = 0L,
    val importedCount: Long = 0L,
    val failedCount: Long = 0L,
    val skippedDuplicates: Long = 0L,
    val currentBatch: Long = 0L,
    val totalBatches: Long = 0L,
    val replaceCollection: Boolean = false,
    val status: String = "READY",
    val errorSummary: String = "",
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
