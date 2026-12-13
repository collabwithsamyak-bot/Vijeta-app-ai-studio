package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface QuizAttemptDao {
    @Query("SELECT * FROM quiz_attempts WHERE userId = :userId ORDER BY updatedAtMs DESC")
    fun observeHistory(userId: String): Flow<List<QuizAttemptEntity>>

    @Query("SELECT * FROM quiz_attempts WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): QuizAttemptEntity?

    @Query("SELECT * FROM quiz_attempts WHERE userId = :userId AND syncStatus = 'PENDING' ORDER BY updatedAtMs ASC")
    suspend fun getPendingSync(userId: String): List<QuizAttemptEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(attempt: QuizAttemptEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(attempts: List<QuizAttemptEntity>)

    @Query("UPDATE quiz_attempts SET syncStatus = 'SYNCED' WHERE id IN (:ids)")
    suspend fun markSynced(ids: List<String>)

    @Query("DELETE FROM quiz_attempts WHERE userId = :userId")
    suspend fun deleteAllForUser(userId: String)
}

@Dao
interface MistakeRecordDao {
    @Query("SELECT * FROM mistake_records WHERE userId = :userId ORDER BY updatedAtMs DESC")
    fun observeMistakes(userId: String): Flow<List<MistakeRecordEntity>>

    @Query("SELECT * FROM mistake_records WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<String>): List<MistakeRecordEntity>

    @Query("SELECT * FROM mistake_records WHERE userId = :userId AND syncStatus = 'PENDING' ORDER BY updatedAtMs ASC")
    suspend fun getPendingSync(userId: String): List<MistakeRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: MistakeRecordEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(records: List<MistakeRecordEntity>)

    @Query("UPDATE mistake_records SET syncStatus = 'SYNCED' WHERE id IN (:ids)")
    suspend fun markSynced(ids: List<String>)

    @Query("DELETE FROM mistake_records WHERE userId = :userId")
    suspend fun deleteAllForUser(userId: String)
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks WHERE userId = :userId AND isDeleted = 0 ORDER BY createdAtMs DESC")
    fun observeBookmarks(userId: String): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): BookmarkEntity?

    @Query("SELECT * FROM bookmarks WHERE userId = :userId AND syncStatus = 'PENDING'")
    suspend fun getPendingSync(userId: String): List<BookmarkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(bookmark: BookmarkEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(bookmarks: List<BookmarkEntity>)

    @Query("UPDATE bookmarks SET syncStatus = 'SYNCED' WHERE id IN (:ids)")
    suspend fun markSynced(ids: List<String>)

    @Query("UPDATE bookmarks SET folderName = :folderName, syncStatus = 'PENDING' WHERE id = :id AND isDeleted = 0")
    suspend fun updateFolder(id: String, folderName: String)

    @Query("DELETE FROM bookmarks WHERE id IN (:ids)")
    suspend fun hardDeleteByIds(ids: List<String>)

    @Query("DELETE FROM bookmarks WHERE userId = :userId")
    suspend fun deleteAllForUser(userId: String)
}

@Dao
interface FlashcardReviewDao {
    @Query("SELECT * FROM flashcard_reviews WHERE userId = :userId")
    fun observeReviews(userId: String): Flow<List<FlashcardReviewEntity>>

    @Query("SELECT * FROM flashcard_reviews WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): FlashcardReviewEntity?

    @Query("SELECT * FROM flashcard_reviews WHERE userId = :userId AND syncStatus = 'PENDING'")
    suspend fun getPendingSync(userId: String): List<FlashcardReviewEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(review: FlashcardReviewEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(reviews: List<FlashcardReviewEntity>)

    @Query("UPDATE flashcard_reviews SET syncStatus = 'SYNCED' WHERE id IN (:ids)")
    suspend fun markSynced(ids: List<String>)

    @Query("DELETE FROM flashcard_reviews WHERE userId = :userId")
    suspend fun deleteAllForUser(userId: String)
}
