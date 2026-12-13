package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

data class SubjectCountRow(
    val subjectId: String,
    val totalCount: Int
)

data class TopicCountRow(
    val topicHi: String,
    val totalCount: Int
)

data class TopicSearchRow(
    val subjectId: String,
    val topicHi: String,
    val totalCount: Int
)

@Dao
interface NoteDao {
    @Query("SELECT COUNT(*) FROM notes WHERE (:includeCa = 1 OR isCurrentAffairs = 0)")
    fun observeTotalCount(includeCa: Int = 0): Flow<Int>

    @Query("SELECT COUNT(*) FROM notes WHERE (:includeCa = 1 OR isCurrentAffairs = 0)")
    suspend fun getTotalCount(includeCa: Int = 0): Int

    @Query("SELECT COUNT(*) FROM notes WHERE (:subjectId = '' OR subjectId = :subjectId) AND (:includeCa = 1 OR isCurrentAffairs = 0)")
    suspend fun getCountForSubject(subjectId: String = "", includeCa: Int = 0): Int

    @Query("SELECT subjectId, COUNT(*) AS totalCount FROM notes WHERE (:includeCa = 1 OR isCurrentAffairs = 0) GROUP BY subjectId")
    fun observeCountsBySubject(includeCa: Int = 0): Flow<List<SubjectCountRow>>

    @Query("SELECT topicHi, COUNT(*) AS totalCount FROM notes WHERE subjectId = :subjectId AND (:includeCa = 1 OR isCurrentAffairs = 0) GROUP BY topicHi ORDER BY topicHi ASC")
    fun observeTopicsBySubject(subjectId: String, includeCa: Int = 0): Flow<List<TopicCountRow>>

    @Query("SELECT * FROM notes WHERE subjectId = :subjectId AND (:topicHi = '' OR topicHi = :topicHi) AND (:includeCa = 1 OR isCurrentAffairs = 0) ORDER BY createdAt DESC, titleHi ASC")
    fun observeNotes(subjectId: String, topicHi: String = "", includeCa: Int = 0): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE (:subjectId = '' OR subjectId = :subjectId) AND (:query = '' OR titleHi LIKE '%' || :query || '%' OR topicHi LIKE '%' || :query || '%' OR contentHi LIKE '%' || :query || '%') ORDER BY createdAt DESC, id ASC LIMIT :limit")
    fun observeAdminNotes(subjectId: String = "", query: String = "", limit: Int = 120): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE subjectId = :subjectId AND (:includeCa = 1 OR isCurrentAffairs = 0) LIMIT :limit")
    suspend fun getNotesForSubject(subjectId: String, limit: Int = 25, includeCa: Int = 0): List<NoteEntity>

    @Query("SELECT * FROM notes WHERE id IN (:ids)")
    suspend fun getNotesByIds(ids: List<String>): List<NoteEntity>

    @Query("SELECT * FROM notes WHERE (:includeCa = 1 OR isCurrentAffairs = 0) AND (titleHi LIKE '%' || :query || '%' OR contentHi LIKE '%' || :query || '%') LIMIT 60")
    suspend fun searchNotes(query: String, includeCa: Int = 0): List<NoteEntity>

    @Query(
        "SELECT notes.* FROM notes " +
            "JOIN notes_fts ON notes.rowid = notes_fts.rowid " +
            "WHERE notes_fts MATCH :ftsQuery AND (:includeCa = 1 OR notes.isCurrentAffairs = 0) " +
            "LIMIT 60"
    )
    suspend fun searchNotesFts(ftsQuery: String, includeCa: Int = 0): List<NoteEntity>

    @Query(
        "SELECT notes.* FROM notes " +
            "JOIN notes_fts ON notes.rowid = notes_fts.rowid " +
            "WHERE notes.subjectId = :subjectId AND (:includeCa = 1 OR notes.isCurrentAffairs = 0) " +
            "AND notes_fts MATCH :ftsQuery " +
            "LIMIT :limit"
    )
    suspend fun findBySubjectFts(
        subjectId: String,
        ftsQuery: String,
        limit: Int = 8,
        includeCa: Int = 0
    ): List<NoteEntity>

    @Query(
        "SELECT * FROM notes WHERE subjectId = :subjectId AND (:includeCa = 1 OR isCurrentAffairs = 0) " +
            "AND (topicHi LIKE '%' || :kw1 || '%' OR titleHi LIKE '%' || :kw1 || '%' OR contentHi LIKE '%' || :kw1 || '%' " +
            "OR (:kw2 != '' AND (titleHi LIKE '%' || :kw2 || '%' OR contentHi LIKE '%' || :kw2 || '%'))) " +
            "LIMIT :limit"
    )
    suspend fun findBySubjectAndKeywords(
        subjectId: String,
        kw1: String,
        kw2: String = "",
        limit: Int = 8,
        includeCa: Int = 0
    ): List<NoteEntity>

    @Query("SELECT titleHi FROM notes")
    suspend fun getAllTitles(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(notes: List<NoteEntity>)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM notes WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("DELETE FROM notes WHERE subjectId = :subjectId")
    suspend fun clearSubject(subjectId: String)

    @Query("DELETE FROM notes")
    suspend fun clearAll()
}

@Dao
interface FlashcardDao {
    @Query("SELECT COUNT(*) FROM flashcards")
    fun observeTotalCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM flashcards")
    suspend fun getTotalCount(): Int

    @Query("SELECT COUNT(*) FROM flashcards WHERE (:subjectId = '' OR subjectId = :subjectId)")
    suspend fun getCountForSubject(subjectId: String = ""): Int

    @Query("SELECT subjectId, COUNT(*) AS totalCount FROM flashcards GROUP BY subjectId")
    fun observeCountsBySubject(): Flow<List<SubjectCountRow>>

    @Query("SELECT DISTINCT topicHi FROM flashcards WHERE subjectId = :subjectId ORDER BY topicHi ASC")
    fun observeTopicsBySubject(subjectId: String): Flow<List<String>>

    @Query("SELECT * FROM flashcards WHERE (:subjectId = '' OR subjectId = :subjectId) AND (:topicHi = '' OR topicHi = :topicHi) ORDER BY id ASC")
    fun observeFlashcards(subjectId: String = "", topicHi: String = ""): Flow<List<FlashcardEntity>>

    @Query("SELECT * FROM flashcards WHERE (:subjectId = '' OR subjectId = :subjectId) AND (:query = '' OR frontHi LIKE '%' || :query || '%' OR backHi LIKE '%' || :query || '%' OR topicHi LIKE '%' || :query || '%') ORDER BY createdAt DESC, id ASC LIMIT :limit")
    fun observeAdminFlashcards(subjectId: String = "", query: String = "", limit: Int = 120): Flow<List<FlashcardEntity>>

    @Query("SELECT frontHi FROM flashcards")
    suspend fun getAllFronts(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(cards: List<FlashcardEntity>)

    @Query("DELETE FROM flashcards WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM flashcards WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("DELETE FROM flashcards WHERE subjectId = :subjectId")
    suspend fun clearSubject(subjectId: String)

    @Query("DELETE FROM flashcards")
    suspend fun clearAll()
}

@Dao
interface McqDao {
    @Query("SELECT COUNT(*) FROM mcqs WHERE (:includeCa = 1 OR isCurrentAffairs = 0)")
    fun observeTotalCount(includeCa: Int = 0): Flow<Int>

    @Query("SELECT COUNT(*) FROM mcqs WHERE (:includeCa = 1 OR isCurrentAffairs = 0)")
    suspend fun getTotalCount(includeCa: Int = 0): Int

    @Query("SELECT COUNT(*) FROM mcqs WHERE (:subjectId = '' OR subjectId = :subjectId) AND (:includeCa = 1 OR isCurrentAffairs = 0)")
    suspend fun getCountForSubject(subjectId: String = "", includeCa: Int = 0): Int

    @Query("SELECT COUNT(*) FROM mcqs WHERE isAiGenerated = 1 AND (:includeCa = 1 OR isCurrentAffairs = 0)")
    fun observeAiMcqCount(includeCa: Int = 0): Flow<Int>

    @Query("SELECT COUNT(*) FROM mcqs WHERE isAiGenerated = 0 AND (:includeCa = 1 OR isCurrentAffairs = 0)")
    fun observePyqCount(includeCa: Int = 0): Flow<Int>

    @Query("SELECT subjectId, COUNT(*) AS totalCount FROM mcqs WHERE (:includeCa = 1 OR isCurrentAffairs = 0) GROUP BY subjectId")
    fun observeCountsBySubject(includeCa: Int = 0): Flow<List<SubjectCountRow>>

    @Query("SELECT topicHi, COUNT(*) AS totalCount FROM mcqs WHERE subjectId = :subjectId AND (:aiOnly = 0 OR isAiGenerated = 1) AND (:includeCa = 1 OR isCurrentAffairs = 0) GROUP BY topicHi ORDER BY topicHi ASC")
    fun observeTopicsBySubject(subjectId: String, aiOnly: Int = 0, includeCa: Int = 0): Flow<List<TopicCountRow>>

    @Query("SELECT * FROM mcqs WHERE subjectId = :subjectId AND topicHi = :topicHi AND (:aiOnly = 0 OR isAiGenerated = 1) AND (:includeCa = 1 OR isCurrentAffairs = 0) ORDER BY createdAt ASC, id ASC LIMIT :limit OFFSET :offset")
    suspend fun getTopicSet(
        subjectId: String,
        topicHi: String,
        limit: Int = 25,
        offset: Int = 0,
        aiOnly: Int = 0,
        includeCa: Int = 0
    ): List<McqEntity>

    @Query("SELECT id FROM mcqs WHERE subjectId = :subjectId AND (:topicHi = '' OR topicHi = :topicHi) AND (:aiOnly = 0 OR isAiGenerated = 1) AND (:includeCa = 1 OR isCurrentAffairs = 0)")
    suspend fun getMcqIds(
        subjectId: String,
        topicHi: String = "",
        aiOnly: Int = 0,
        includeCa: Int = 0
    ): List<String>

    @Query("SELECT * FROM mcqs WHERE subjectId = :subjectId AND (:aiOnly = 0 OR isAiGenerated = 1) AND (:includeCa = 1 OR isCurrentAffairs = 0) ORDER BY RANDOM() LIMIT :limit")
    suspend fun getRandomMix(
        subjectId: String,
        limit: Int = 25,
        aiOnly: Int = 0,
        includeCa: Int = 0
    ): List<McqEntity>

    @Query("SELECT * FROM mcqs WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<String>): List<McqEntity>

    @Query("SELECT stemHash FROM mcqs WHERE stemHash != ''")
    suspend fun getAllStemHashes(): List<String>

    @Query("SELECT * FROM mcqs WHERE (:subjectId = '' OR subjectId = :subjectId) AND (:query = '' OR questionHi LIKE '%' || :query || '%' OR topicHi LIKE '%' || :query || '%') ORDER BY createdAt DESC, id ASC LIMIT :limit")
    fun observeAdminMcqs(subjectId: String = "", query: String = "", limit: Int = 120): Flow<List<McqEntity>>

    @Query("SELECT subjectId, topicHi, COUNT(*) AS totalCount FROM mcqs WHERE (:includeCa = 1 OR isCurrentAffairs = 0) AND topicHi LIKE '%' || :query || '%' GROUP BY subjectId, topicHi ORDER BY totalCount DESC LIMIT 20")
    suspend fun searchTopics(query: String, includeCa: Int = 0): List<TopicSearchRow>

    @Query("SELECT * FROM mcqs WHERE (:includeCa = 1 OR isCurrentAffairs = 0) AND (questionHi LIKE '%' || :query || '%' OR topicHi LIKE '%' || :query || '%') LIMIT :limit")
    suspend fun searchMcqs(query: String, limit: Int = 25, includeCa: Int = 0): List<McqEntity>

    @Query(
        "SELECT mcqs.* FROM mcqs " +
            "JOIN mcqs_fts ON mcqs.rowid = mcqs_fts.rowid " +
            "WHERE mcqs_fts MATCH :ftsQuery AND (:includeCa = 1 OR mcqs.isCurrentAffairs = 0) " +
            "LIMIT :limit"
    )
    suspend fun searchMcqsFts(ftsQuery: String, limit: Int = 25, includeCa: Int = 0): List<McqEntity>

    @Query("SELECT * FROM mcqs WHERE (:includeCa = 1 OR isCurrentAffairs = 0) ORDER BY RANDOM() LIMIT :limit")
    suspend fun getRandomAllSubjects(limit: Int = 100, includeCa: Int = 0): List<McqEntity>

    @Query("UPDATE mcqs SET explanationHi = :explanationHi WHERE id = :mcqId")
    suspend fun updateExplanation(mcqId: String, explanationHi: String)

    @Query("UPDATE mcqs SET questionEn = :questionEn, option0En = :o0, option1En = :o1, option2En = :o2, option3En = :o3, explanationEn = :explanationEn WHERE id = :mcqId")
    suspend fun updateEnglishContent(
        mcqId: String,
        questionEn: String,
        o0: String,
        o1: String,
        o2: String,
        o3: String,
        explanationEn: String
    )

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(mcqs: List<McqEntity>)

    @Query("DELETE FROM mcqs WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM mcqs WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("DELETE FROM mcqs WHERE subjectId = :subjectId")
    suspend fun clearSubject(subjectId: String)

    @Query("DELETE FROM mcqs")
    suspend fun clearAll()
}

@Dao
interface ImportJobDao {
    @Query("SELECT * FROM import_jobs ORDER BY createdAt DESC")
    fun observeJobs(): Flow<List<ImportJobEntity>>

    @Query("SELECT * FROM import_jobs WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ImportJobEntity?

    @Query("SELECT * FROM import_jobs WHERE status = 'COMPLETED' AND (sha256Checksum = :checksum OR (filename = :filename AND fileSizeBytes = :fileSizeBytes)) ORDER BY updatedAt DESC LIMIT 5")
    suspend fun findCompletedDuplicates(checksum: String, filename: String, fileSizeBytes: Long): List<ImportJobEntity>

    @Query("SELECT * FROM import_jobs WHERE status IN ('READY', 'PROCESSING', 'PAUSED', 'PARTIAL_FAILURE', 'FAILED') AND stagingDirPath != '' ORDER BY updatedAt DESC")
    suspend fun getRecoverableJobs(): List<ImportJobEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(job: ImportJobEntity)

    @Query("DELETE FROM import_jobs WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM import_jobs")
    suspend fun clearAll()
}

@Dao
interface ImportBatchDao {
    @Query("SELECT * FROM import_batches WHERE jobId = :jobId ORDER BY batchIndex ASC")
    fun observeBatchesForJob(jobId: String): Flow<List<ImportBatchEntity>>

    @Query("SELECT * FROM import_batches WHERE jobId = :jobId ORDER BY batchIndex ASC")
    suspend fun getBatchesForJob(jobId: String): List<ImportBatchEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(batches: List<ImportBatchEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(batch: ImportBatchEntity)

    @Query("DELETE FROM import_batches WHERE jobId = :jobId")
    suspend fun deleteForJob(jobId: String)
}

@Dao
interface DownloadedPackDao {
    @Query("SELECT * FROM downloaded_packs ORDER BY downloadedAtMs DESC")
    fun observeAll(): Flow<List<DownloadedPackEntity>>

    @Query("SELECT * FROM downloaded_packs")
    suspend fun getAll(): List<DownloadedPackEntity>

    @Query("SELECT * FROM downloaded_packs WHERE subjectId = :subjectId LIMIT 1")
    suspend fun getBySubject(subjectId: String): DownloadedPackEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(pack: DownloadedPackEntity)

    @Query("DELETE FROM downloaded_packs WHERE subjectId = :subjectId")
    suspend fun deleteBySubject(subjectId: String)

    @Query("DELETE FROM downloaded_packs")
    suspend fun clearAll()
}

