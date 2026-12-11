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
        ImportBatchEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class VijetaDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao
    abstract fun flashcardDao(): FlashcardDao
    abstract fun mcqDao(): McqDao
    abstract fun importJobDao(): ImportJobDao
    abstract fun importBatchDao(): ImportBatchDao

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

        @Volatile
        private var INSTANCE: VijetaDatabase? = null

        fun getInstance(context: Context): VijetaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    VijetaDatabase::class.java,
                    "vijeta_gk.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
