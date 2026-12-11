package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.core.Taxonomy
import com.example.data.ai.AiExamBrainRepository
import com.example.data.ai.AiJobStagingStore
import com.example.data.local.NoteEntity
import com.example.data.remote.AiExamJob
import com.example.data.remote.AiPatternBlueprint
import com.example.data.remote.AiReviewItem
import com.example.ui.screens.AdminAiBrainContent
import com.example.ui.screens.AdminReviewQueueContent
import com.example.ui.theme.VijetaTheme
import com.example.ui.viewmodel.AiPipelineUiState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VijetaAiExamBrainTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var stagingRoot: File
    private lateinit var aiRepo: AiExamBrainRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        stagingRoot = File(context.filesDir, "test_ai_staging")
        stagingRoot.deleteRecursively()
        aiRepo = AiExamBrainRepository()
    }

    @After
    fun tearDown() {
        stagingRoot.deleteRecursively()
    }

    @Test
    fun extractionParser_extractsPageRefQuestionTypeAndFlagsUncertainWithoutInventingAnswer() {
        val rawJson = """
            {
              "questions": [
                {
                  "question_hi": "मेवाड़ प्रजामण्डल की स्थापना किस वर्ष हुई थी?",
                  "options_hi": ["1936", "1938", "1940", "1942"],
                  "correctIndex": 1,
                  "explanation_hi": "अप्रैल 1938 में माणिक्यलाल वर्मा द्वारा स्थापना की गई।",
                  "subjectId": "itihas",
                  "topic_hi": "प्रजामण्डल आन्दोलन",
                  "questionType": "Direct",
                  "pageRef": "पृष्ठ 3 / Q.14",
                  "uncertain": false
                },
                {
                  "question_hi": "निम्नलिखित कथन और कारण का विश्लेषण कीजिए।",
                  "options_hi": ["A व R दोनों सही", "केवल A सही", "केवल R सही", "दोनों गलत"],
                  "correctIndex": -1,
                  "explanation_hi": "",
                  "subjectId": "rajvyavastha",
                  "topic_hi": "राज्यपाल",
                  "questionType": "Assertion-Reason",
                  "pageRef": "पृष्ठ 4 / Q.19",
                  "uncertain": true
                },
                {
                  "question_hi": "जिस प्रश्न की उत्तर कुंजी संदिग्ध हो उसमें AI अनुमान न लगाए।",
                  "options_hi": ["अ", "ब", "स", "द"],
                  "correctIndex": 2,
                  "explanation_hi": "उत्तर कुंजी में तारांकित प्रश्न",
                  "subjectId": "bhugol",
                  "topic_hi": "जलवायु",
                  "questionType": "Statement",
                  "pageRef": "पृष्ठ 5 / Q.27",
                  "uncertain": true
                }
              ],
              "blueprint": {
                "directFactualPct": 45,
                "statementBasedPct": 25,
                "assertionReasonPct": 15,
                "matchFollowingPct": 10,
                "chronologicalPct": 5,
                "easyPct": 25,
                "mediumPct": 50,
                "hardPct": 25,
                "difficultySummary": "मध्यम से कठिन",
                "trapPatterns": "कूट मिलान में वर्ष क्रम बदलना",
                "topicWeightage": "प्रजामण्डल 30%, जलवायु 20%",
                "repeatedConcepts": "1857 क्रांति, संभाग",
                "confidenceLevel": "उच्च"
              },
              "knowledgeGaps": [
                {
                  "subjectId": "itihas",
                  "topic_hi": "प्रजामण्डल आन्दोलन",
                  "title_hi": "मेवाड़ प्रजामण्डल के प्रथम अध्यक्ष बलवंत सिंह मेहता",
                  "content_hi": "1938 में स्थापित मेवाड़ प्रजामण्डल के प्रथम अध्यक्ष बलवंत सिंह मेहता और महामंत्री माणिक्यलाल वर्मा थे।"
                }
              ]
            }
        """.trimIndent()

        val bundle = aiRepo.parseExtractionResponse(
            jsonString = rawJson,
            examName = "RAS Pre",
            examYear = "2024",
            source = "RPSC Official",
            nextBlueprintVersion = 2L,
            adminUid = "admin_1"
        )

        assertEquals(3, bundle.extractedQuestions.size)
        val q1 = bundle.extractedQuestions[0]
        assertEquals(false, q1.uncertain)
        assertEquals(1L, q1.correctIndex)
        assertEquals("पृष्ठ 3 / Q.14", q1.pageRef)
        assertEquals("Direct", q1.questionType)

        // Uncertain questions must retain uncertain=true and NEVER carry a guessed index
        val q2 = bundle.extractedQuestions[1]
        assertTrue(q2.uncertain)
        assertEquals(-1L, q2.correctIndex)
        assertEquals("पृष्ठ 4 / Q.19", q2.pageRef)
        assertEquals("Assertion-Reason", q2.questionType)

        val q3 = bundle.extractedQuestions[2]
        assertTrue(q3.uncertain)
        assertEquals(-1L, q3.correctIndex)

        assertEquals(2L, bundle.blueprint.version)
        assertEquals(25L, bundle.blueprint.easyPct)
        assertEquals(50L, bundle.blueprint.mediumPct)
        assertEquals(25L, bundle.blueprint.hardPct)
        assertEquals(15L, bundle.blueprint.assertionReasonPct)

        assertEquals(1, bundle.knowledgeGaps.size)
        assertEquals("NOTE_GAP", bundle.knowledgeGaps.first().itemType)
        assertEquals("RAS Pre 2024 (RPSC Official)", bundle.knowledgeGaps.first().examSource)
    }

    @Test
    fun groundedMcqValidator_rejectsUnsupportedFakeNoteIdsBlankExplanationsAndDuplicateStems() {
        val approvedNotes = listOf(
            NoteEntity(
                id = "note_approved_1",
                titleHi = "सांभर झील",
                contentHi = "सांभर झील भारत की सबसे बड़ी अंतःस्थलीय खारे पानी की झील है।",
                subjectId = "bhugol",
                topicHi = "झीलें"
            ),
            NoteEntity(
                id = "note_approved_2",
                titleHi = "लूनी नदी",
                contentHi = "लूनी नदी अजमेर के नाग पहाड़ से निकलती है।",
                subjectId = "bhugol",
                topicHi = "नदियाँ"
            )
        )
        val existingStem = Taxonomy.sha256Hex(Taxonomy.normalizeStemForDedup("राजस्थान की सबसे बड़ी खारे पानी की झील कौनसी है?"))

        val generatedJson = """
            {
              "mcqs": [
                {
                  "question_hi": "लूनी नदी का उद्गम स्थल नाग पहाड़ राजस्थान के किस जिले में स्थित है?",
                  "options_hi": ["अजमेर", "उदयपुर", "जोधपुर", "कोटा"],
                  "correctIndex": 0,
                  "explanation_hi": "स्रोत नोट के अनुसार लूनी नदी अजमेर के नाग पहाड़ से निकलती है।",
                  "subjectId": "bhugol",
                  "topic_hi": "नदियाँ",
                  "difficulty": "मध्यम",
                  "sourceNoteIds": ["note_approved_2"]
                },
                {
                  "question_hi": "फर्जी नोट आईडी वाला अप्रमाणित प्रश्न?",
                  "options_hi": ["अ", "ब", "स", "द"],
                  "correctIndex": 1,
                  "explanation_hi": "यह किसी अनुमोदित नोट में नहीं है।",
                  "subjectId": "bhugol",
                  "topic_hi": "नदियाँ",
                  "difficulty": "सरल",
                  "sourceNoteIds": ["hallucinated_note_99"]
                },
                {
                  "question_hi": "बिना किसी स्रोत नोट वाला प्रश्न?",
                  "options_hi": ["अ", "ब", "स", "द"],
                  "correctIndex": 0,
                  "explanation_hi": "स्रोत नोट्स की सूची खाली है।",
                  "subjectId": "bhugol",
                  "topic_hi": "झीलें",
                  "difficulty": "सरल",
                  "sourceNoteIds": []
                },
                {
                  "question_hi": "बिना व्याख्या वाला प्रश्न?",
                  "options_hi": ["अ", "ब", "स", "द"],
                  "correctIndex": 0,
                  "explanation_hi": "कम",
                  "subjectId": "bhugol",
                  "topic_hi": "झीलें",
                  "difficulty": "सरल",
                  "sourceNoteIds": ["note_approved_1"]
                },
                {
                  "question_hi": "राजस्थान की सबसे बड़ी खारे पानी की झील कौनसी है",
                  "options_hi": ["सांभर", "डीडवाना", "पचपदरा", "लूणकरणसर"],
                  "correctIndex": 0,
                  "explanation_hi": "सांभर झील सबसे बड़ी खारे पानी की झील है।",
                  "subjectId": "bhugol",
                  "topic_hi": "झीलें",
                  "difficulty": "सरल",
                  "sourceNoteIds": ["note_approved_1"]
                },
                {
                  "question_hi": "दोहरे विकल्पों वाला अमान्य प्रश्न?",
                  "options_hi": ["अजमेर", "अजमेर", "कोटा", "जयपुर"],
                  "correctIndex": 0,
                  "explanation_hi": "अमान्य विकल्प दोहराव के साथ।",
                  "subjectId": "bhugol",
                  "topic_hi": "नदियाँ",
                  "difficulty": "कठिन",
                  "sourceNoteIds": ["note_approved_2"]
                }
              ]
            }
        """.trimIndent()

        val result = aiRepo.parseAndValidateGeneratedMcqs(
            jsonString = generatedJson,
            subjectId = "bhugol",
            sourceNotes = approvedNotes,
            activeBlueprint = AiPatternBlueprint(id = "bp_v2", version = 2L, examName = "RAS", status = "APPROVED"),
            existingStemHashes = setOf(existingStem),
            adminUid = "admin_1"
        )

        assertEquals(1, result.accepted.size)
        assertEquals(5, result.rejectedCount)
        val validMcq = result.accepted.first()
        assertEquals("AI_MCQ", validMcq.itemType)
        assertEquals(listOf("note_approved_2"), validMcq.sourceNoteIds)
        assertEquals("bp_v2", validMcq.blueprintId)
    }

    @Test
    fun stagingStore_computesDeterministicPaperHashAndPersistsPdfAndTextForRetryRecovery() {
        val store = AiJobStagingStore(stagingRoot)
        val pdfBytes = "%PDF-1.4\nRajasthan GK Paper Content".toByteArray(Charsets.UTF_8)

        val staged1 = store.stagePayload(
            examName = "Patwari",
            examYear = "2024",
            paperShift = "Shift 1",
            source = "RSSB",
            inputType = "PDF",
            rawText = "",
            answerKeyText = "1-A, 2-C",
            pdfFilename = "patwari_2024.pdf",
            pdfBytes = pdfBytes,
            imageBitmap = null
        )
        val staged2 = store.stagePayload(
            examName = "patwari",
            examYear = "2024",
            paperShift = "shift 1",
            source = "RSSB",
            inputType = "PDF",
            rawText = "",
            answerKeyText = "1-A, 2-C",
            pdfFilename = "patwari_2024_copy.pdf",
            pdfBytes = pdfBytes,
            imageBitmap = null
        )
        val stagedDiff = store.stagePayload(
            examName = "Patwari",
            examYear = "2025",
            paperShift = "Shift 1",
            source = "RSSB",
            inputType = "PDF",
            rawText = "",
            answerKeyText = "1-A, 2-C",
            pdfFilename = "patwari_2025.pdf",
            pdfBytes = pdfBytes,
            imageBitmap = null
        )

        // Same paper metadata + PDF bytes yield identical paperHash for duplicate prevention
        assertEquals(staged1.paperHash, staged2.paperHash)
        assertNotEquals(staged1.paperHash, stagedDiff.paperHash)

        // Re-instantiate store (restart simulation) & reload staged payload for retry
        val reloaded = AiJobStagingStore(stagingRoot).loadStagedPayload(staged1.stagingId)
        assertNotNull(reloaded)
        assertEquals("Patwari", reloaded!!.examName)
        assertEquals("PDF", reloaded.inputType)
        assertEquals("1-A, 2-C", reloaded.answerKeyText)
        assertTrue(pdfBytes.contentEquals(reloaded.pdfBytes))
    }

    @Test
    fun adminAiBrainUi_displaysPdfPickerBlueprintComparisonAndJobRetryFailureLogs() {
        val activeBp = AiPatternBlueprint(
            id = "bp_1",
            version = 1L,
            examName = "RAS Pre",
            examYear = "2023",
            status = "APPROVED",
            directFactualPct = 60L,
            statementBasedPct = 20L,
            assertionReasonPct = 10L,
            matchFollowingPct = 5L,
            chronologicalPct = 5L,
            easyPct = 40L,
            mediumPct = 45L,
            hardPct = 15L,
            topicWeightage = "इतिहास 35%"
        )
        val pendingBp = AiPatternBlueprint(
            id = "bp_2",
            version = 2L,
            examName = "RAS Pre",
            examYear = "2025",
            status = "PENDING",
            directFactualPct = 35L,
            statementBasedPct = 35L,
            assertionReasonPct = 15L,
            matchFollowingPct = 10L,
            chronologicalPct = 5L,
            easyPct = 20L,
            mediumPct = 50L,
            hardPct = 30L,
            topicWeightage = "अर्थव्यवस्था 30%, इतिहास 30%",
            trapPatterns = "कथन-कारण में अतिशयोक्तिपूर्ण शब्द"
        )
        val failedJob = AiExamJob(
            id = "job_fail_1",
            examName = "CET",
            examYear = "2025",
            inputType = "PDF",
            status = "FAILED",
            extractedCount = 0L,
            progressPct = 0L,
            stageMessage = "विफल — पुनः प्रयास करें",
            attemptCount = 2L,
            failureLog = "[प्रयास #1 @ 10:12:00] Timeout\n[प्रयास #2 @ 10:15:20] 503 Unavailable",
            errorMessage = "समय सीमा समाप्त (Timeout)"
        )

        var approvedBpId: String? = null
        var retriedJobId: String? = null

        composeRule.setContent {
            VijetaTheme {
                AdminAiBrainContent(
                    aiState = AiPipelineUiState.Idle,
                    aiExamJobs = listOf(failedJob),
                    blueprints = listOf(pendingBp, activeBp),
                    onClearAiState = {},
                    onRunExamExtraction = { _, _, _, _, _, _, _, _, _ -> },
                    onGenerateMcqs = { _, _ -> },
                    onApproveBlueprint = { approvedBpId = it.id },
                    onRetryJob = { retriedJobId = it.id }
                )
            }
        }
        composeRule.waitForIdle()

        // 1. PDF upload control present
        composeRule.onNodeWithTag("ai_pick_paper_pdf_button").performScrollTo().assertIsDisplayed()

        // 2. Old vs New Blueprint Comparison card works and activates v2
        composeRule.onNodeWithTag("ai_brain_lazy_column").performScrollToNode(hasTestTag("blueprint_comparison_card"))
        composeRule.onNodeWithText("ब्लूप्रिंट तुलना: पुराना v1 बनाम नया v2").assertIsDisplayed()
        composeRule.onNodeWithTag("approve_compared_blueprint_button").performScrollTo().performClick()
        assertEquals("bp_2", approvedBpId)

        // 3. Failed job card shows failure log toggle and Retry triggers callback
        composeRule.onNodeWithTag("ai_brain_lazy_column").performScrollToNode(hasTestTag("ai_job_card_job_fail_1"))
        composeRule.onNodeWithTag("toggle_failure_log_job_fail_1").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("[प्रयास #1 @ 10:12:00] Timeout\n[प्रयास #2 @ 10:15:20] 503 Unavailable").assertIsDisplayed()

        composeRule.onNodeWithTag("retry_ai_job_job_fail_1").performScrollTo().performClick()
        assertEquals("job_fail_1", retriedJobId)
    }

    @Test
    fun adminReviewQueueUi_locksUncertainPublishAndAllowsEditVerification() {
        val uncertainItem = AiReviewItem(
            id = "rev_u1",
            itemType = "EXTRACTED_MCQ",
            status = "PENDING",
            subjectId = "itihas",
            topicHi = "प्रजामण्डल",
            uncertain = true,
            questionHi = "जयपुर प्रजामण्डल की स्थापना किसने की?",
            optionsHi = listOf("कपूरचन्द पाटनी", "जयनारायण व्यास", "भोगीलाल पांड्या", "हीरालाल शास्त्री"),
            correctIndex = -1L,
            explanationHi = "आधिकारिक उत्तर कुंजी से सत्यापन आवश्यक",
            questionType = "Direct",
            pageRef = "पृष्ठ 2 / Q.8"
        )
        var savedCorrectIdx: Int? = null

        composeRule.setContent {
            VijetaTheme {
                AdminReviewQueueContent(
                    reviewQueue = listOf(uncertainItem),
                    onApproveItem = { _, _, _, _, _, _, ci, _ ->
                        savedCorrectIdx = ci
                    },
                    onRejectItem = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Page reference & question type visible; direct Publish button locked (must verify)
        composeRule.onNodeWithText("संदर्भ: पृष्ठ 2 / Q.8").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("approve_review_rev_u1").fetchSemanticsNodes().size)

        composeRule.onNodeWithTag("verify_review_rev_u1").performScrollTo().performClick()
        composeRule.waitForIdle()

        // Confirm button disabled until an official answer (0..3) is selected
        composeRule.onNodeWithTag("dialog_save_and_approve_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("dialog_select_answer_0").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dialog_save_and_approve_button").assertIsEnabled()
        composeRule.onNodeWithTag("dialog_save_and_approve_button").performClick()

        assertEquals(0, savedCorrectIdx)
    }
}
