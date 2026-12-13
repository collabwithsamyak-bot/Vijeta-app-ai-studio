package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        NoteEntity::class,
        FlashcardEntity::class,
        McqEntity::class,
        ImportJobEntity::class,
        ImportBatchEntity::class,
        QuizAttemptEntity::class,
        MistakeRecordEntity::class,
        BookmarkEntity::class,
        FlashcardReviewEntity::class,
        DownloadedPackEntity::class,
        NoteFtsEntity::class,
        McqFtsEntity::class
    ],
    version = 7,
    exportSchema = true
)
abstract class VijetaDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao
    abstract fun flashcardDao(): FlashcardDao
    abstract fun mcqDao(): McqDao
    abstract fun importJobDao(): ImportJobDao
    abstract fun importBatchDao(): ImportBatchDao
    abstract fun quizAttemptDao(): QuizAttemptDao
    abstract fun mistakeRecordDao(): MistakeRecordDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun flashcardReviewDao(): FlashcardReviewDao
    abstract fun downloadedPackDao(): DownloadedPackDao

    companion object {
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE import_jobs ADD COLUMN stagedJsonPath TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE import_jobs ADD COLUMN stagingDirPath TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE import_jobs ADD COLUMN batchSize INTEGER NOT NULL DEFAULT 400")
                db.execSQL("ALTER TABLE import_jobs ADD COLUMN replaceCollection INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE import_jobs ADD COLUMN skipDuplicates INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE import_jobs ADD COLUMN subjectDistributionJson TEXT NOT NULL DEFAULT '{}'")
                db.execSQL("ALTER TABLE import_jobs ADD COLUMN duplicateStemCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE import_jobs ADD COLUMN existingRecordsCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE import_jobs ADD COLUMN errorReportPath TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE import_jobs ADD COLUMN duplicateFileWarning TEXT NOT NULL DEFAULT ''")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS import_batches (
                        batchKey TEXT NOT NULL PRIMARY KEY,
                        jobId TEXT NOT NULL,
                        batchIndex INTEGER NOT NULL,
                        recordCount INTEGER NOT NULL,
                        importedCount INTEGER NOT NULL,
                        skippedCount INTEGER NOT NULL,
                        failedCount INTEGER NOT NULL,
                        chunkFilePath TEXT NOT NULL,
                        status TEXT NOT NULL,
                        errorMessage TEXT NOT NULL,
                        attempts INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_import_batches_jobId ON import_batches(jobId)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_import_batches_jobId_batchIndex ON import_batches(jobId, batchIndex)")
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE mcqs ADD COLUMN option0En TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE mcqs ADD COLUMN option1En TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE mcqs ADD COLUMN option2En TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE mcqs ADD COLUMN option3En TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS quiz_attempts (
                        id TEXT NOT NULL PRIMARY KEY,
                        userId TEXT NOT NULL,
                        subjectId TEXT NOT NULL,
                        topicHi TEXT NOT NULL,
                        setIndex INTEGER NOT NULL,
                        mode TEXT NOT NULL,
                        questionIdsJson TEXT NOT NULL,
                        answersJson TEXT NOT NULL,
                        markedIdsJson TEXT NOT NULL,
                        currentIndex INTEGER NOT NULL,
                        remainingSeconds INTEGER NOT NULL,
                        durationSeconds INTEGER NOT NULL,
                        status TEXT NOT NULL,
                        score INTEGER NOT NULL,
                        correctCount INTEGER NOT NULL,
                        incorrectCount INTEGER NOT NULL,
                        skippedCount INTEGER NOT NULL,
                        timeConsumedSeconds INTEGER NOT NULL,
                        createdAtMs INTEGER NOT NULL,
                        updatedAtMs INTEGER NOT NULL,
                        completedAtMs INTEGER,
                        syncStatus TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_quiz_attempts_userId_updatedAtMs ON quiz_attempts(userId, updatedAtMs)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_quiz_attempts_userId_status ON quiz_attempts(userId, status)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_quiz_attempts_userId_syncStatus ON quiz_attempts(userId, syncStatus)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS mistake_records (
                        id TEXT NOT NULL PRIMARY KEY,
                        remoteDocId TEXT NOT NULL,
                        userId TEXT NOT NULL,
                        mcqId TEXT NOT NULL,
                        subjectId TEXT NOT NULL,
                        topicHi TEXT NOT NULL,
                        wrongCount INTEGER NOT NULL,
                        lastSelectedIndex INTEGER NOT NULL,
                        status TEXT NOT NULL,
                        createdAtMs INTEGER NOT NULL,
                        updatedAtMs INTEGER NOT NULL,
                        syncStatus TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_mistake_records_userId_updatedAtMs ON mistake_records(userId, updatedAtMs)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_mistake_records_userId_status ON mistake_records(userId, status)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_mistake_records_userId_syncStatus ON mistake_records(userId, syncStatus)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS bookmarks (
                        id TEXT NOT NULL PRIMARY KEY,
                        remoteDocId TEXT NOT NULL,
                        userId TEXT NOT NULL,
                        itemType TEXT NOT NULL,
                        itemId TEXT NOT NULL,
                        subjectId TEXT NOT NULL,
                        topicHi TEXT NOT NULL,
                        titlePreview TEXT NOT NULL,
                        createdAtMs INTEGER NOT NULL,
                        isDeleted INTEGER NOT NULL,
                        syncStatus TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_bookmarks_userId_createdAtMs ON bookmarks(userId, createdAtMs)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_bookmarks_userId_isDeleted ON bookmarks(userId, isDeleted)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_bookmarks_userId_syncStatus ON bookmarks(userId, syncStatus)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS flashcard_reviews (
                        id TEXT NOT NULL PRIMARY KEY,
                        remoteDocId TEXT NOT NULL,
                        userId TEXT NOT NULL,
                        cardId TEXT NOT NULL,
                        subjectId TEXT NOT NULL,
                        reviewState TEXT NOT NULL,
                        repetitionCount INTEGER NOT NULL,
                        easeFactor REAL NOT NULL,
                        intervalDays INTEGER NOT NULL,
                        nextReviewEpochMs INTEGER NOT NULL,
                        createdAtMs INTEGER NOT NULL,
                        updatedAtMs INTEGER NOT NULL,
                        syncStatus TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_flashcard_reviews_userId_updatedAtMs ON flashcard_reviews(userId, updatedAtMs)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_flashcard_reviews_userId_reviewState ON flashcard_reviews(userId, reviewState)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_flashcard_reviews_userId_syncStatus ON flashcard_reviews(userId, syncStatus)")
            }
        }

        val MIGRATION_4_5: Migration = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS downloaded_packs (
                        subjectId TEXT NOT NULL PRIMARY KEY,
                        packVersion INTEGER NOT NULL,
                        sha256 TEXT NOT NULL,
                        mcqsCount INTEGER NOT NULL,
                        notesCount INTEGER NOT NULL,
                        flashcardsCount INTEGER NOT NULL,
                        downloadedAtMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_5_6: Migration = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE bookmarks ADD COLUMN folderName TEXT NOT NULL DEFAULT 'रिवीजन'")

                db.execSQL(
                    "CREATE VIRTUAL TABLE IF NOT EXISTS notes_fts USING FTS4(titleHi, contentHi, topicHi, titleEn, contentEn, content='notes')"
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_notes_fts_BEFORE_UPDATE BEFORE UPDATE ON notes BEGIN DELETE FROM notes_fts WHERE docid=OLD.rowid; END"
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_notes_fts_BEFORE_DELETE BEFORE DELETE ON notes BEGIN DELETE FROM notes_fts WHERE docid=OLD.rowid; END"
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_notes_fts_AFTER_UPDATE AFTER UPDATE ON notes BEGIN INSERT INTO notes_fts(docid, titleHi, contentHi, topicHi, titleEn, contentEn) VALUES (NEW.rowid, NEW.titleHi, NEW.contentHi, NEW.topicHi, NEW.titleEn, NEW.contentEn); END"
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_notes_fts_AFTER_INSERT AFTER INSERT ON notes BEGIN INSERT INTO notes_fts(docid, titleHi, contentHi, topicHi, titleEn, contentEn) VALUES (NEW.rowid, NEW.titleHi, NEW.contentHi, NEW.topicHi, NEW.titleEn, NEW.contentEn); END"
                )
                db.execSQL(
                    "INSERT INTO notes_fts(docid, titleHi, contentHi, topicHi, titleEn, contentEn) SELECT rowid, titleHi, contentHi, topicHi, titleEn, contentEn FROM notes"
                )

                db.execSQL(
                    "CREATE VIRTUAL TABLE IF NOT EXISTS mcqs_fts USING FTS4(questionHi, explanationHi, topicHi, questionEn, explanationEn, content='mcqs')"
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_mcqs_fts_BEFORE_UPDATE BEFORE UPDATE ON mcqs BEGIN DELETE FROM mcqs_fts WHERE docid=OLD.rowid; END"
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_mcqs_fts_BEFORE_DELETE BEFORE DELETE ON mcqs BEGIN DELETE FROM mcqs_fts WHERE docid=OLD.rowid; END"
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_mcqs_fts_AFTER_UPDATE AFTER UPDATE ON mcqs BEGIN INSERT INTO mcqs_fts(docid, questionHi, explanationHi, topicHi, questionEn, explanationEn) VALUES (NEW.rowid, NEW.questionHi, NEW.explanationHi, NEW.topicHi, NEW.questionEn, NEW.explanationEn); END"
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_mcqs_fts_AFTER_INSERT AFTER INSERT ON mcqs BEGIN INSERT INTO mcqs_fts(docid, questionHi, explanationHi, topicHi, questionEn, explanationEn) VALUES (NEW.rowid, NEW.questionHi, NEW.explanationHi, NEW.topicHi, NEW.questionEn, NEW.explanationEn); END"
                )
                db.execSQL(
                    "INSERT INTO mcqs_fts(docid, questionHi, explanationHi, topicHi, questionEn, explanationEn) SELECT rowid, questionHi, explanationHi, topicHi, questionEn, explanationEn FROM mcqs"
                )
            }
        }

        val MIGRATION_6_7: Migration = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE quiz_attempts ADD COLUMN netScore REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE quiz_attempts ADD COLUMN maxScore REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE quiz_attempts ADD COLUMN positiveMarks REAL NOT NULL DEFAULT 2.0")
                db.execSQL("ALTER TABLE quiz_attempts ADD COLUMN negativeMarks REAL NOT NULL DEFAULT 0.6666666666666666")
                db.execSQL("UPDATE quiz_attempts SET netScore = CAST(score AS REAL) / 100.0 WHERE netScore = 0.0 AND score > 0")
            }
        }

        @Volatile
        private var INSTANCE: VijetaDatabase? = null

        fun getInstance(context: Context): VijetaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    VijetaDatabase::class.java,
                    "vijeta_gk.db"
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7
                    )
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
