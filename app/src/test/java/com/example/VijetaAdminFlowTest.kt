package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.Taxonomy
import com.example.data.local.ContentRepository
import com.example.data.local.FlashcardEntity
import com.example.data.local.ImportJobEntity
import com.example.data.local.ImportType
import com.example.data.local.McqEntity
import com.example.data.local.NoteEntity
import com.example.data.local.SubjectInventory
import com.example.data.local.VijetaDatabase
import com.example.data.remote.AdminAuditLog
import com.example.ui.screens.AdminBulkImportTab
import com.example.ui.screens.AdminDataManagementTab
import com.example.ui.screens.AdminOverviewTab
import com.example.ui.theme.VijetaTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VijetaAdminFlowTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: VijetaDatabase
    private lateinit var repo: ContentRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, VijetaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = ContentRepository(context, db)
    }

    @After
    fun tearDown() {
        db.close()
        File(context.filesDir, "import_staging").deleteRecursively()
    }

    @Test
    fun largeScaleImport_notes1020_flashcards1330_mcqs6760_over8Mb_streamsAndPersistsInBatches() = runTest {
        // 1. 1,020 valid Notes + 2 invalid notes
        val notesJson = buildString {
            append("[")
            val subjects = listOf("itihas", "bhugol", "kala_sanskriti", "polity", "economy", "general_knowledge")
            for (i in 0 until 1020) {
                if (i > 0) append(",")
                val sid = subjects[i % subjects.size]
                append("""{"title_hi":"अध्याय तथ्य #$i","content_hi":"राजस्थान GK विस्तृत विवरण क्रमांक $i","title_en":"","content_en":"","subjectId":"$sid","isCurrentAffairs":false}""")
            }
            append(""",{"title_hi":"","content_hi":"missing title","subjectId":"itihas","isCurrentAffairs":false}""")
            append(""",{"title_hi":"bad sub","content_hi":"abc","subjectId":"unknown_sub","isCurrentAffairs":false}""")
            append("]")
        }
        val notesBytes = notesJson.toByteArray(Charsets.UTF_8)
        val notesPrev = repo.analyzeJsonStream(
            inputStream = ByteArrayInputStream(notesBytes),
            estimatedSizeBytes = notesBytes.size.toLong(),
            filename = "notes.json",
            importType = ImportType.NOTES,
            batchSize = 400,
            onReadingProgress = {}
        ).getOrThrow()

        assertEquals(1022, notesPrev.detectedRecords)
        assertEquals(1020, notesPrev.validCount)
        assertEquals(2, notesPrev.invalidCount)
        assertEquals(3, notesPrev.totalBatches)

        val notesJob = repo.runOrResumeImportJob(notesPrev.jobId, skipDuplicates = true).getOrThrow()
        assertEquals("COMPLETED", notesJob.status)
        assertEquals(1020, notesJob.importedCount)
        assertEquals(2, notesJob.failedCount)
        assertEquals(3, notesJob.currentBatch)
        assertEquals(1020, repo.observeTotalNoteCount().first())

        val errorCsv = repo.getErrorReportContent(notesJob)
        assertTrue(errorCsv.contains("RowIndex,ImportType,Reason"))
        assertTrue(errorCsv.contains("unknown_sub"))

        // 2. 1,330 Flashcards
        val cardsJson = buildString {
            append("[")
            for (i in 0 until 1330) {
                if (i > 0) append(",")
                val sid = Taxonomy.SUBJECTS[i % Taxonomy.SUBJECTS.size].id
                append("""{"front_hi":"प्रश्न कार्ड #$i","back_hi":"उत्तर विवरण #$i","front_en":"","back_en":"","subjectId":"$sid"}""")
            }
            append("]")
        }
        val cardsBytes = cardsJson.toByteArray(Charsets.UTF_8)
        val cardsPrev = repo.analyzeJsonStream(
            inputStream = ByteArrayInputStream(cardsBytes),
            estimatedSizeBytes = cardsBytes.size.toLong(),
            filename = "flashcard.json",
            importType = ImportType.FLASHCARDS,
            batchSize = 400,
            onReadingProgress = {}
        ).getOrThrow()
        assertEquals(1330, cardsPrev.validCount)
        assertEquals(4, cardsPrev.totalBatches)

        val cardsJob = repo.runOrResumeImportJob(cardsPrev.jobId).getOrThrow()
        assertEquals("COMPLETED", cardsJob.status)
        assertEquals(1330, cardsJob.importedCount)
        assertEquals(1330, repo.observeTotalFlashcardCount().first())

        // 3. 6,760 MCQs (~8+ MB UTF-8 payload)
        val longPad = "राजस्थान लोक सेवा आयोग एवं कर्मचारी चयन बोर्ड की परीक्षाओं के लिए प्रामाणिक व्याख्यात्मक विश्लेषण। ".repeat(5)
        val mcqsJson = buildString(9_000_000) {
            append("[")
            for (i in 0 until 6760) {
                if (i > 0) append(",")
                val sid = Taxonomy.SUBJECTS[i % Taxonomy.SUBJECTS.size].id
                append(
                    """{"question_hi":"राजस्थान सामान्य ज्ञान प्रश्न संख्या $i किस ऐतिहासिक घटना से संबंधित है?",""" +
                        """"options_hi":["विकल्प अ $i","विकल्प ब $i","विकल्प स $i","विकल्प द $i"],""" +
                        """"correctIndex":${i % 4},""" +
                        """"explanation_hi":"व्याख्या #$i: $longPad",""" +
                        """"subjectId":"$sid","topic_hi":"टॉपिक ${(i % 25) + 1}","question_en":"","options_en":[],"explanation_en":""}"""
                )
            }
            append("]")
        }
        val mcqsBytes = mcqsJson.toByteArray(Charsets.UTF_8)
        assertTrue("Expected >= 7.5 MB test payload, got ${mcqsBytes.size}", mcqsBytes.size >= 7_500_000)

        var lastProgress = 0f
        val mcqsPrev = repo.analyzeJsonStream(
            inputStream = ByteArrayInputStream(mcqsBytes),
            estimatedSizeBytes = mcqsBytes.size.toLong(),
            filename = "mcq_classified.json",
            importType = ImportType.MCQS,
            batchSize = 400,
            onReadingProgress = { p -> lastProgress = p }
        ).getOrThrow()

        assertEquals(1f, lastProgress, 0.01f)
        assertEquals(6760, mcqsPrev.detectedRecords)
        assertEquals(6760, mcqsPrev.validCount)
        assertEquals(17, mcqsPrev.totalBatches)

        val reportedBatches = mutableListOf<Int>()
        val mcqsJob = repo.runOrResumeImportJob(
            jobId = mcqsPrev.jobId,
            skipDuplicates = true,
            onBatchProgress = { j ->
                if (j.currentBatch > 0) reportedBatches.add(j.currentBatch)
            }
        ).getOrThrow()

        assertEquals("COMPLETED", mcqsJob.status)
        assertEquals(6760, mcqsJob.importedCount)
        assertEquals(17, mcqsJob.currentBatch)
        assertTrue(reportedBatches.containsAll(listOf(1, 5, 10, 17)))
        assertEquals(6760, repo.observeTotalMcqCount().first())
    }

    @Test
    fun duplicateProtection_detectsSha256FilenameAndDuplicateMcqStems() = runTest {
        val sampleJson = """
            [
              {"question_hi":"हल्दीघाटी का युद्ध कब हुआ था?","options_hi":["1576","1577","1580","1582"],"correctIndex":0,"explanation_hi":"18 जून 1576","subjectId":"itihas","topic_hi":"मेवाड़"},
              {"question_hi":"हल्दीघाटी का युद्ध कब हुआ था","options_hi":["1576","1577","1580","1582"],"correctIndex":0,"explanation_hi":"डुप्लिकेट स्टेम","subjectId":"itihas","topic_hi":"मेवाड़"},
              {"question_hi":"सांभर झील किस जिले में है?","options_hi":["जयपुर","कोटा","बीकानेर","बांसवाड़ा"],"correctIndex":0,"explanation_hi":"जयपुर","subjectId":"bhugol","topic_hi":"झीलें"}
            ]
        """.trimIndent().toByteArray(Charsets.UTF_8)

        val firstPrev = repo.analyzeJsonStream(
            inputStream = ByteArrayInputStream(sampleJson),
            estimatedSizeBytes = sampleJson.size.toLong(),
            filename = "mcq_classified.json",
            importType = ImportType.MCQS,
            batchSize = 300,
            onReadingProgress = {}
        ).getOrThrow()
        assertEquals(1, firstPrev.duplicateStemCount) // intra-file duplicate stem detected

        val firstJob = repo.runOrResumeImportJob(firstPrev.jobId, skipDuplicates = true).getOrThrow()
        assertEquals(2, firstJob.importedCount)
        assertEquals(1, firstJob.skippedDuplicates)

        // Second upload of identical file triggers SHA-256 duplicate protection warning and blocks unless overridden
        val secondPrev = repo.analyzeJsonStream(
            inputStream = ByteArrayInputStream(sampleJson),
            estimatedSizeBytes = sampleJson.size.toLong(),
            filename = "mcq_classified.json",
            importType = ImportType.MCQS,
            batchSize = 300,
            onReadingProgress = {}
        ).getOrThrow()
        assertNotNull(secondPrev.duplicateFileWarning)
        assertTrue(secondPrev.duplicateFileWarning!!.contains("SHA-256"))
        assertEquals(3, secondPrev.duplicateStemCount) // 2 against DB + 1 intra-file

        val blockedRes = repo.runOrResumeImportJob(secondPrev.jobId, allowDuplicateFile = false)
        assertTrue(blockedRes.isFailure)
        assertEquals(2, repo.observeTotalMcqCount().first())
    }

    @Test
    fun resumableImport_retriesFailedBatchIdempotently_andRecoversAfterRestart() = runTest {
        val dbName = "restart_recovery_test.db"
        context.deleteDatabase(dbName)
        var diskDb = Room.databaseBuilder(context, VijetaDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        var diskRepo = ContentRepository(context, diskDb)

        val mcqsJson = buildString {
            append("[")
            for (i in 0 until 900) {
                if (i > 0) append(",")
                append(
                    """{"question_hi":"पुनः प्रयास परीक्षण प्रश्न #$i?","options_hi":["अ","ब","स","द"],"correctIndex":1,"explanation_hi":"व्याख्या $i","subjectId":"itihas","topic_hi":"परीक्षण"}"""
                )
            }
            append("]")
        }.toByteArray(Charsets.UTF_8)

        val prev = diskRepo.analyzeJsonStream(
            inputStream = ByteArrayInputStream(mcqsJson),
            estimatedSizeBytes = mcqsJson.size.toLong(),
            filename = "mcq_classified.json",
            importType = ImportType.MCQS,
            batchSize = 300,
            onReadingProgress = {}
        ).getOrThrow()
        assertEquals(3, prev.totalBatches)

        // Inject failure on batch 1 (batches 0 and 2 succeed, batch 1 fails)
        val partialJob = diskRepo.runOrResumeImportJob(
            jobId = prev.jobId,
            skipDuplicates = true,
            batchFailureInjector = { idx -> idx == 1 }
        ).getOrThrow()

        assertEquals("PARTIAL_FAILURE", partialJob.status)
        assertEquals(600, partialJob.importedCount)
        assertEquals(300, partialJob.failedCount)
        assertEquals(2, partialJob.currentBatch)
        assertEquals(600, diskRepo.observeTotalMcqCount().first())

        // Simulate app / server restart by closing DB and instantiating fresh Database + Repository
        diskDb.close()
        diskDb = Room.databaseBuilder(context, VijetaDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        diskRepo = ContentRepository(context, diskDb)

        val recoverable = diskRepo.getRecoverableImportJobs()
        assertEquals(1, recoverable.size)
        assertEquals(prev.jobId, recoverable.first().id)

        // Retry only failed batch(es) -> idempotently completes without duplicating batches 0 & 2
        val recoveredJob = diskRepo.runOrResumeImportJob(
            jobId = recoverable.first().id,
            skipDuplicates = true,
            retryFailedOnly = true
        ).getOrThrow()

        assertEquals("COMPLETED", recoveredJob.status)
        assertEquals(900, recoveredJob.importedCount)
        assertEquals(0, recoveredJob.failedCount)
        assertEquals(3, recoveredJob.currentBatch)
        assertEquals(900, diskRepo.observeTotalMcqCount().first())

        diskDb.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun collectionManagement_clearSubject_replaceCollection_andDeleteSelectedRecords() = runTest {
        db.noteDao().upsertAll(
            listOf(
                NoteEntity("n1", "मेवाड़ नोट 1", "विवरण 1", subjectId = "itihas", topicHi = "मेवाड़"),
                NoteEntity("n2", "मेवाड़ नोट 2", "विवरण 2", subjectId = "itihas", topicHi = "मेवाड़"),
                NoteEntity("n3", "नदियाँ नोट 1", "विवरण 3", subjectId = "bhugol", topicHi = "नदियाँ")
            )
        )
        db.mcqDao().upsertAll(
            listOf(
                McqEntity("m1", "Q1?", "a", "b", "c", "d", 0, subjectId = "bhugol", topicHi = "भूगोल"),
                McqEntity("m2", "Q2?", "a", "b", "c", "d", 1, subjectId = "bhugol", topicHi = "भूगोल"),
                McqEntity("m3", "Q3?", "a", "b", "c", "d", 2, subjectId = "itihas", topicHi = "इतिहास")
            )
        )

        // 1. Delete Selected Records
        val deleted = repo.deleteSelectedRecords(ImportType.MCQS, listOf("m1"))
        assertEquals(1, deleted)
        assertEquals(2, repo.observeTotalMcqCount().first())

        // 2. Clear Collection for one subject only
        repo.clearCollection(ImportType.NOTES, subjectId = "itihas")
        assertEquals(1, repo.observeTotalNoteCount().first())
        assertEquals("n3", repo.observeNotes("bhugol").first().first().id)

        // 3. Replace Collection for bhugol MCQs via Bulk Import
        val replaceJson = """
            [
              {"question_hi":"नया भूगोल प्रश्न 1?","options_hi":["अ","ब","स","द"],"correctIndex":0,"explanation_hi":"ई","subjectId":"bhugol","topic_hi":"जलवायु"}
            ]
        """.trimIndent().toByteArray(Charsets.UTF_8)
        val prev = repo.analyzeJsonStream(
            inputStream = ByteArrayInputStream(replaceJson),
            estimatedSizeBytes = replaceJson.size.toLong(),
            filename = "mcq_classified.json",
            importType = ImportType.MCQS
        ) {} .getOrThrow()

        val job = repo.runOrResumeImportJob(
            jobId = prev.jobId,
            replaceCollection = true,
            replaceSubjectId = "bhugol"
        ).getOrThrow()
        assertEquals("COMPLETED", job.status)
        // m2 (bhugol) cleared, m3 (itihas) preserved, new bhugol MCQ added => total 2 MCQs
        assertEquals(2, repo.observeTotalMcqCount().first())
        assertEquals(1, repo.observeMcqTopics("bhugol").first().size)
    }

    @Test
    fun adminDashboardUi_overviewHistoryAndDataManagementDialogsWorkEndToEnd() {
        // Test Overview Tab stats & subject inventory
        val inventories = listOf(
            SubjectInventory("itihas", "राजस्थान का इतिहास", "इतिहास", "", 1015, 250, 1200)
        )
        val audit = listOf(
            AdminAuditLog("log1", "u_admin", "admin@vijeta.in", "BULK_JSON_IMPORT", "MCQS", "Imported 6760 items")
        )

        composeRule.setContent {
            VijetaTheme {
                AdminOverviewTab(
                    totalNotes = 1015,
                    totalCards = 1320,
                    pyqCount = 6746,
                    aiMcqCount = 42,
                    totalUsers = 128,
                    uploadedExamsCount = 6,
                    pendingReviewCount = 14,
                    failedJobsCount = 1,
                    inventories = inventories,
                    auditLogs = audit
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("1015").assertIsDisplayed()
        composeRule.onNodeWithText("1320").assertIsDisplayed()
        composeRule.onNodeWithText("6746").assertIsDisplayed()
        composeRule.onNodeWithText("42").assertIsDisplayed()
        composeRule.onNodeWithText("128").assertIsDisplayed()
        composeRule.onNodeWithText("14").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_overview_lazy_column").performScrollToNode(hasText("नोट्स 1015 • कार्ड 250 • MCQ 1200"))
        composeRule.onNodeWithText("नोट्स 1015 • कार्ड 250 • MCQ 1200").assertIsDisplayed()
    }

    @Test
    fun adminBulkImportUi_displaysUploadHistoryResumeRetryAndErrorReportControls() {
        val partialJob = ImportJobEntity(
            id = "imp_partial_1",
            filename = "mcq_classified.json",
            fileSizeBytes = 8_493_465L,
            sha256Checksum = "deadbeef1234",
            importType = "MCQS",
            totalRecords = 6750,
            processedRecords = 6350,
            importedCount = 6340,
            failedCount = 400,
            skippedDuplicates = 10,
            currentBatch = 16,
            totalBatches = 17,
            status = "PARTIAL_FAILURE",
            errorReportText = "Batch #17: write error",
            stagingDirPath = "/tmp/staging"
        )
        var resumedJobId: String? = null
        var retriedOnlyFlag = false
        var reportRequested = false

        composeRule.setContent {
            VijetaTheme {
                AdminBulkImportTab(
                    isAnalyzing = false,
                    readingProgress = 0f,
                    readingFilename = "",
                    readingFileSizeBytes = 0L,
                    validationPreview = null,
                    isImporting = false,
                    activeImportJob = null,
                    activeImportBatches = emptyList(),
                    recoverableJobs = listOf(partialJob),
                    importJobs = listOf(partialJob),
                    onPickJson = { _, _, _, _, _ -> },
                    onStartImport = { _, _, _, _ -> },
                    onPauseImport = {},
                    onResumeJob = { j, retry ->
                        resumedJobId = j.id
                        retriedOnlyFlag = retry
                    },
                    onDownloadJobErrorReport = { _, _ -> reportRequested = true },
                    onDownloadPreviewErrorReport = { _, _ -> },
                    onCancelPreview = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("resume_job_imp_partial_1").performClick()
        assertEquals("imp_partial_1", resumedJobId)
        assertTrue(retriedOnlyFlag)

        composeRule.onNodeWithTag("bulk_import_lazy_column").performScrollToNode(hasText("त्रुटि रिपोर्ट डाउनलोड"))
        composeRule.onNodeWithText("त्रुटि रिपोर्ट डाउनलोड").performClick()
        assertTrue(reportRequested)
    }

    @Test
    fun adminDataManagementUi_multiSelectDeleteAndClearConfirmationDialogsWork() {
        val mcqs = listOf(
            McqEntity("mcq_row_1", "मेवाड़ की राजधानी क्या थी?", "चित्तौड़", "कोटा", "अजमेर", "जालौर", 0, subjectId = "itihas", topicHi = "मेवाड़"),
            McqEntity("mcq_row_2", "बनास नदी कहाँ से निकलती है?", "खमनौर", "नाग पहाड़", "गोगुन्दा", "बिछा मेड़ा", 0, subjectId = "bhugol", topicHi = "नदियाँ")
        )
        var selected = setOf<String>()
        var deletedIds: Set<String> = emptySet()
        var clearedType: ImportType? = null

        composeRule.setContent {
            VijetaTheme {
                AdminDataManagementTab(
                    totalNotes = 10,
                    totalCards = 5,
                    totalMcqs = 2,
                    pyqCount = 2,
                    aiMcqCount = 0,
                    inventories = listOf(SubjectInventory("itihas", "इतिहास", "इतिहास", "", 5, 2, 1)),
                    browserType = ImportType.MCQS,
                    browserSubjectId = null,
                    browserQuery = "",
                    browserNotes = emptyList<NoteEntity>(),
                    browserFlashcards = emptyList<FlashcardEntity>(),
                    browserMcqs = mcqs,
                    selectedIds = setOf("mcq_row_1"),
                    onSelectBrowserType = {},
                    onSelectBrowserSubject = {},
                    onQueryChange = {},
                    onToggleSelectId = { selected = setOf(it) },
                    onSelectAllVisible = {},
                    onClearCollection = { t, _ -> clearedType = t },
                    onDeleteSelectedRecords = { _, ids -> deletedIds = ids },
                    onLaunchReplaceCollection = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("data_management_lazy_column").performScrollToNode(hasTestTag("delete_selected_records_button"))
        composeRule.onNodeWithTag("delete_selected_records_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_delete_selected_dialog_button").performClick()
        assertEquals(setOf("mcq_row_1"), deletedIds)

        composeRule.onNodeWithTag("data_management_lazy_column").performScrollToNode(hasTestTag("clear_collection_button"))
        composeRule.onNodeWithTag("clear_collection_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_clear_collection_dialog_button").performClick()
        assertEquals(ImportType.MCQS, clearedType)
    }
}
