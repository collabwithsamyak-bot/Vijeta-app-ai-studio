package com.example.data.local

import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "notes",
    indices = [
        Index(value = ["subjectId"]),
        Index(value = ["topicHi"]),
        Index(value = ["isCurrentAffairs"])
    ]
)
data class NoteEntity(
    @PrimaryKey val id: String,
    val titleHi: String,
    val contentHi: String,
    val titleEn: String = "",
    val contentEn: String = "",
    val subjectId: String,
    val topicHi: String,
    val isCurrentAffairs: Boolean = false,
    val isAutoAddedFromExam: Boolean = false,
    val examSource: String = "",
    val source: String = "bundled",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "flashcards",
    indices = [
        Index(value = ["subjectId"]),
        Index(value = ["topicHi"])
    ]
)
data class FlashcardEntity(
    @PrimaryKey val id: String,
    val frontHi: String,
    val backHi: String,
    val frontEn: String = "",
    val backEn: String = "",
    val subjectId: String,
    val topicHi: String = "सामान्य",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "mcqs",
    indices = [
        Index(value = ["subjectId"]),
        Index(value = ["topicHi"]),
        Index(value = ["stemHash"]),
        Index(value = ["isCurrentAffairs"]),
        Index(value = ["isAiGenerated"])
    ]
)
data class McqEntity(
    @PrimaryKey val id: String,
    val questionHi: String,
    val option0Hi: String,
    val option1Hi: String,
    val option2Hi: String,
    val option3Hi: String,
    val correctIndex: Int,
    val explanationHi: String = "",
    val subjectId: String,
    val topicHi: String,
    val questionEn: String = "",
    val explanationEn: String = "",
    val source: String = "bundled",
    val isAiGenerated: Boolean = false,
    val isCurrentAffairs: Boolean = false,
    val examSource: String = "",
    val difficulty: String = "मध्यम",
    val blueprintId: String = "",
    val stemHash: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val option0En: String = "",
    val option1En: String = "",
    val option2En: String = "",
    val option3En: String = ""
) {
    fun optionsList(): List<String> = listOf(option0Hi, option1Hi, option2Hi, option3Hi)
    fun optionsEnList(): List<String> = listOf(option0En, option1En, option2En, option3En)
    fun hasEnglishContent(): Boolean =
        questionEn.isNotBlank() && optionsEnList().all { it.isNotBlank() }
}

@Entity(tableName = "import_jobs")
data class ImportJobEntity(
    @PrimaryKey val id: String,
    val filename: String,
    val fileSizeBytes: Long,
    val sha256Checksum: String,
    val importType: String, // NOTES | FLASHCARDS | MCQS
    val totalRecords: Int,
    val processedRecords: Int,
    val importedCount: Int,
    val failedCount: Int,
    val skippedDuplicates: Int,
    val currentBatch: Int,
    val totalBatches: Int,
    val status: String, // READING | VALIDATING | READY | PROCESSING | PAUSED | PARTIAL_FAILURE | COMPLETED | FAILED
    val errorReportText: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val stagedJsonPath: String = "",
    val stagingDirPath: String = "",
    val batchSize: Int = 400,
    val replaceCollection: Boolean = false,
    val skipDuplicates: Boolean = true,
    val subjectDistributionJson: String = "{}",
    val duplicateStemCount: Int = 0,
    val existingRecordsCount: Int = 0,
    val errorReportPath: String = "",
    val duplicateFileWarning: String = ""
)

@Entity(
    tableName = "import_batches",
    indices = [
        Index(value = ["jobId"]),
        Index(value = ["jobId", "batchIndex"], unique = true)
    ]
)
data class ImportBatchEntity(
    @PrimaryKey val batchKey: String,
    val jobId: String,
    val batchIndex: Int,
    val recordCount: Int,
    val importedCount: Int = 0,
    val skippedCount: Int = 0,
    val failedCount: Int = 0,
    val chunkFilePath: String,
    val status: String, // PENDING | PROCESSING | COMPLETED | FAILED
    val errorMessage: String = "",
    val attempts: Int = 0,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "downloaded_packs")
data class DownloadedPackEntity(
    @PrimaryKey val subjectId: String,
    val packVersion: Long,
    val sha256: String,
    val mcqsCount: Int,
    val notesCount: Int,
    val flashcardsCount: Int,
    val downloadedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "notes_fts")
@Fts4(contentEntity = NoteEntity::class)
data class NoteFtsEntity(
    val titleHi: String,
    val contentHi: String,
    val topicHi: String,
    val titleEn: String = "",
    val contentEn: String = ""
)

@Entity(tableName = "mcqs_fts")
@Fts4(contentEntity = McqEntity::class)
data class McqFtsEntity(
    val questionHi: String,
    val explanationHi: String,
    val topicHi: String,
    val questionEn: String = "",
    val explanationEn: String = ""
)

