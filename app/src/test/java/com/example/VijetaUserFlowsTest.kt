package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.FeatureFlags
import com.example.core.Taxonomy
import com.example.data.ai.AiExamBrainRepository
import com.example.data.local.ContentRepository
import com.example.data.local.FlashcardEntity
import com.example.data.local.ImportType
import com.example.data.local.McqEntity
import com.example.data.local.NoteEntity
import com.example.data.local.SubjectInventory
import com.example.data.local.TopicCountRow
import com.example.data.local.VijetaDatabase
import com.example.data.remote.BookmarkRecord
import com.example.data.remote.FlashcardReview
import com.example.data.remote.MistakeRecord
import com.example.data.remote.QuizAttempt
import com.example.data.remote.UserProfile
import com.example.ui.screens.FlashcardDeckContent
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.NotesScreenContent
import com.example.ui.screens.QuizAndResultHost
import com.example.ui.screens.QuizIntroScreen
import com.example.ui.screens.TopicSetsScreen
import com.example.ui.screens.parseStructuredSolution
import com.example.ui.theme.VijetaTheme
import com.example.core.ThemeMode
import com.example.ui.viewmodel.ActiveQuizUiState
import com.example.ui.viewmodel.QuizIntroUiState
import com.example.ui.viewmodel.RevisionProgress
import com.example.ui.viewmodel.SubjectAnalytics
import com.example.ui.viewmodel.TopicAnalytics
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class VijetaUserFlowsTest {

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
    }

    @Test
    fun jsonCompatibility_normalizesAliases_validatesMcqRules_andPreservesSpecialTopics() {
        // 1. Notes format + aliases + Current Affairs preservation
        val notesJson = """
            [
              {"title_hi":"राजस्थान विधान सभा","content_hi":"कुल 200 सीटें हैं।","title_en":"","content_en":"","subjectId":"polity","isCurrentAffairs":false},
              {"title_hi":"रिफाइनरी परियोजना","content_hi":"पचपदरा बाड़मेर में।","title_en":"","content_en":"","subjectId":"economy","isCurrentAffairs":false},
              {"title_hi":"","content_hi":"","title_en":"General Fact","content_en":"Fallback content","subjectId":"general_knowledge","isCurrentAffairs":true}
            ]
        """.trimIndent()
        val notesPreview = repo.validateAndParseJsonText(notesJson, "notes.json", importType = ImportType.NOTES)
        assertEquals(3, notesPreview.validNotes.size)
        assertEquals(0, notesPreview.invalidCount)
        assertEquals("rajvyavastha", notesPreview.validNotes[0].subjectId)
        assertEquals("arthvyavastha", notesPreview.validNotes[1].subjectId)
        assertEquals("samanya_gyan", notesPreview.validNotes[2].subjectId)
        assertEquals("General Fact", notesPreview.validNotes[2].titleHi)
        assertTrue(notesPreview.validNotes[2].isCurrentAffairs)

        // 2. Flashcards format
        val cardsJson = """
            [
              {"front_hi":"राजस्थान दिवस","back_hi":"30 मार्च","front_en":"","back_en":"","subjectId":"history"}
            ]
        """.trimIndent()
        val cardsPreview = repo.validateAndParseJsonText(cardsJson, "cards.json", importType = ImportType.FLASHCARDS)
        assertEquals(1, cardsPreview.validFlashcards.size)
        assertEquals("itihas", cardsPreview.validFlashcards[0].subjectId)
        assertEquals("30 मार्च", cardsPreview.validFlashcards[0].backHi)

        // 3. MCQs format: valid + options_en fallback + slash topic + invalid options/index
        val specialTopic = "राजस्थान की नदियाँ / झीलें (खारे व मीठे पानी की) & बाँध"
        val mcqsJson = """
            [
              {
                "question_hi":"सांभर झील किस जिले समूह में है?",
                "options_hi":["जयपुर/अजमेर/नागौर","उदयपुर","कोटा","जालौर"],
                "correctIndex":0,
                "explanation_hi":"सांभर भारत की सबसे बड़ी खारे पानी की अंतःस्थलीय झील है।",
                "subjectId":"bhugol",
                "topic_hi":"$specialTopic",
                "question_en":"","options_en":[],"explanation_en":""
              },
              {
                "question_hi":"रंगमहल सभ्यता कहाँ स्थित है?",
                "options_hi":[],
                "correctIndex":2,
                "explanation_hi":"",
                "subjectId":"history",
                "topic_hi":"सभ्यताएँ",
                "question_en":"Rangmahal site?",
                "options_en":["Jaipur","Udaipur","Hanumangarh","Kota"],
                "explanation_en":"Located on Ghaggar bank."
              },
              {
                "question_hi":"केवल तीन विकल्प वाला अमान्य प्रश्न",
                "options_hi":["अ","ब","स"],
                "correctIndex":1,
                "subjectId":"itihas",
                "topic_hi":"अमान्य"
              },
              {
                "question_hi":"अमान्य correctIndex वाला प्रश्न",
                "options_hi":["अ","ब","स","द"],
                "correctIndex":4,
                "subjectId":"itihas",
                "topic_hi":"अमान्य"
              }
            ]
        """.trimIndent()
        val mcqPreview = repo.validateAndParseJsonText(mcqsJson, "mcqs.json", importType = ImportType.MCQS)
        assertEquals(2, mcqPreview.validMcqs.size)
        assertEquals(2, mcqPreview.invalidCount)
        assertEquals(specialTopic, mcqPreview.validMcqs[0].topicHi)
        assertEquals("Hanumangarh", mcqPreview.validMcqs[1].option2Hi)
        assertEquals("Located on Ghaggar bank.", mcqPreview.validMcqs[1].explanationHi)

        // 4. Safe URL encoding round-trip preserving slashes and special characters
        val encoded = Taxonomy.encodeTopicParam(specialTopic)
        assertFalse(encoded.contains("/"))
        assertEquals(specialTopic, Taxonomy.decodeTopicParam(encoded))
    }

    @Test
    fun practiceSets_splitsInto25AndSmallerFinalSet_andFiltersAiOnlyTopics() = runTest {
        val specialTopic = "मेवाड़ / मारवाड़ इतिहास (1857-1949)"
        val mcqs = (0 until 55).map { idx ->
            McqEntity(
                id = "test_m_$idx",
                questionHi = "राजस्थान इतिहास प्रश्न क्रमांक $idx?",
                option0Hi = "विकल्प 1",
                option1Hi = "विकल्प 2",
                option2Hi = "विकल्प 3",
                option3Hi = "विकल्प 4",
                correctIndex = idx % 4,
                explanationHi = "व्याख्या $idx",
                subjectId = "itihas",
                topicHi = specialTopic,
                isAiGenerated = idx >= 50,
                stemHash = "hash_$idx",
                createdAt = 1000L + idx
            )
        }
        db.mcqDao().upsertAll(mcqs)

        val set0 = repo.getMcqSet("itihas", specialTopic, setIndex = 0, setSize = 25)
        val set1 = repo.getMcqSet("itihas", specialTopic, setIndex = 1, setSize = 25)
        val set2 = repo.getMcqSet("itihas", specialTopic, setIndex = 2, setSize = 25)
        assertEquals(25, set0.size)
        assertEquals(25, set1.size)
        assertEquals(5, set2.size)

        val allTopics = repo.observeMcqTopics("itihas", aiOnly = false).first()
        assertEquals(1, allTopics.size)
        assertEquals(55, allTopics[0].totalCount)

        val aiTopics = repo.observeMcqTopics("itihas", aiOnly = true).first()
        assertEquals(1, aiTopics.size)
        assertEquals(5, aiTopics[0].totalCount)

        val mix = repo.getRandomMixMcqs("itihas", limit = 25, aiOnly = false)
        assertEquals(25, mix.size)
    }

    @Test
    fun bundledAssets_seedCleanlyAndRespectFeatureFlags() = runTest {
        assertFalse(FeatureFlags.ENABLE_CURRENT_AFFAIRS)
        assertTrue(FeatureFlags.ENABLE_POST_QUIZ_INTERSTITIAL)

        val bundledAssets = context.assets.list("").orEmpty().toSet()
        assertFalse(bundledAssets.contains("notes_seed.json"))
        assertFalse(bundledAssets.contains("flashcards_seed.json"))
        assertFalse(bundledAssets.contains("mcqs_seed.json"))

        repo.ensureSeeded()
        val inventories = repo.observeSubjectInventories().first()
        assertEquals(6, inventories.size)
        assertEquals(0, inventories.sumOf { it.notesCount })
        assertEquals(0, inventories.sumOf { it.flashcardsCount })
        assertEquals(0, inventories.sumOf { it.mcqsCount })
    }

    @Test
    fun practiceTopicSetsUi_creates25AndRemainderSets_andFiltersAttemptedUnattempted() {
        val topic = TopicCountRow("मेवाड़ / मारवाड़ इतिहास", 55)
        val completed = listOf(
            QuizAttempt(
                id = "done_0",
                subjectId = "itihas",
                topicHi = "मेवाड़ / मारवाड़ इतिहास",
                setIndex = 0L,
                mode = "SET",
                questionIds = List(25) { "q$it" },
                correctCount = 20L,
                status = "COMPLETED"
            )
        )
        var launchedSet = -1

        composeRule.setContent {
            VijetaTheme {
                TopicSetsScreen(
                    subjectId = "itihas",
                    topic = topic,
                    completedAttempts = completed,
                    onBack = {},
                    onStartSet = { launchedSet = it }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("सेट 1").assertIsDisplayed()
        composeRule.onNodeWithText("सेट 2").assertIsDisplayed()
        composeRule.onNodeWithText("सेट 3").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("सेट 1 — 25 प्रश्न").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("कुल प्रश्न: 55").fetchSemanticsNodes().isEmpty())

        // Filter to Attempted only -> shows Set 1 only
        composeRule.onNodeWithTag("set_filter_ATTEMPTED").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("सेट 1").assertIsDisplayed()
        composeRule.onNodeWithTag("start_set_0").performClick()
        assertEquals(0, launchedSet)

        // Filter to Unattempted -> shows Set 2 & Set 3
        composeRule.onNodeWithTag("set_filter_UNATTEMPTED").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("सेट 2").assertIsDisplayed()
        composeRule.onNodeWithText("सेट 3").assertIsDisplayed()
    }

    @Test
    fun quizAndResultUi_rendersPaletteStatesAndInstantExplanationsWithFilters() {
        val sampleMcqs = listOf(
            McqEntity("q1", "राजस्थान का राज्य पक्षी कौन-सा है?", "मोर", "गोडावण", "सारस", "कबूतर", 1, "गोडावण राज्य पक्षी है।", "samanya_gyan", "प्रतीक चिह्न"),
            McqEntity("q2", "अरावली की सर्वोच्च चोटी?", "गुरु शिखर", "सेर", "जरगा", "अचलगढ़", 0, "गुरु शिखर 1722 मी. है।", "bhugol", "भौतिक प्रदेश"),
            McqEntity("q3", "हल्दीघाटी युद्ध कब हुआ?", "1576", "1527", "1544", "1582", 0, "18 जून 1576।", "itihas", "मेवाड़")
        )

        var selectedOptRecorded: Pair<String, Int>? = null
        val activeState = ActiveQuizUiState(
            attempt = QuizAttempt(id = "att_1", subjectId = "samanya_gyan", topicHi = "मिश्रित", questionIds = listOf("q1", "q2", "q3")),
            mcqs = sampleMcqs,
            currentIndex = 0,
            answers = mapOf("q1" to 1),
            markedIds = setOf("q2"),
            visitedIds = setOf("q1", "q2"),
            remainingSeconds = 120
        )

        composeRule.setContent {
            VijetaTheme {
                QuizAndResultHost(
                    quizState = activeState,
                    bookmarks = emptyList(),
                    onSelectAnswer = { id, opt -> selectedOptRecorded = id to opt },
                    onToggleMark = {},
                    onGoToQuestion = {},
                    onSaveAndNext = {},
                    onSubmitQuiz = {},
                    onToggleBookmark = { _, _, _, _, _ -> },
                    onExit = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Q1. राजस्थान का राज्य पक्षी कौन-सा है?").assertIsDisplayed()
        composeRule.onNodeWithText("SUBMIT").assertIsDisplayed()
        composeRule.onNodeWithTag("quiz_lang_toggle").assertIsDisplayed()
        composeRule.onNodeWithTag("strip_q_2").assertIsDisplayed()
        composeRule.onNodeWithTag("quiz_option_1").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("q1" to 1, selectedOptRecorded)

        // Option E ("प्रयास नहीं किया (Not Attempted)") selects index 4
        composeRule.onNodeWithTag("quiz_option_4").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("q1" to 4, selectedOptRecorded)

        // Report Question modal opens
        composeRule.onNodeWithTag("quiz_report_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Report Question!").assertIsDisplayed()
        composeRule.onNodeWithText("रद्द करें").performClick()
        composeRule.waitForIdle()

        // Open palette and verify Grid View / List View tabs + Answered/Marked/Unanswered/Unseen legend
        composeRule.onNodeWithTag("quiz_palette_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("palette_grid_tab").assertIsDisplayed()
        composeRule.onNodeWithTag("palette_list_tab").assertIsDisplayed()
        composeRule.onNodeWithText("उत्तरित").assertIsDisplayed()
        composeRule.onAllNodesWithText("समीक्षा").onLast().assertIsDisplayed()
        composeRule.onNodeWithText("अनुत्तरित").assertIsDisplayed()
        composeRule.onNodeWithText("अदेखा").assertIsDisplayed()
        composeRule.onNodeWithText("बंद करें").performClick()
        composeRule.waitForIdle()

        // Verify Submit Modal shows Time Left, Attempted, Unattempted, Marked
        composeRule.onNodeWithTag("quiz_submit_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Time Left").assertIsDisplayed()
        composeRule.onNodeWithText("Attempted").assertIsDisplayed()
        composeRule.onNodeWithText("Unattempted").assertIsDisplayed()
        composeRule.onNodeWithText("Marked").assertIsDisplayed()
        composeRule.onNodeWithText("Yes").assertIsDisplayed()
    }

    @Test
    fun instantResultsUi_showsScoreBreakdownWeakTopicsAndExplanationFilters() {
        val sampleMcqs = listOf(
            McqEntity("q1", "सही उत्तर वाला प्रश्न?", "अ", "ब", "स", "द", 0, "मेवाड़ के इतिहास का यह तथ्य परीक्षाओं में पूछा जाता है।", "itihas", "मेवाड़"),
            McqEntity(
                id = "q2",
                questionHi = "गलत उत्तर वाला प्रश्न?",
                option0Hi = "अ",
                option1Hi = "ब",
                option2Hi = "स",
                option3Hi = "द",
                correctIndex = 1,
                explanationHi = "मुख्य बिंदु:\n• बनास व चम्बल राजस्थान की प्रमुख नदियाँ हैं।\nअतिरिक्त जानकारी:\n• चम्बल नदी जानापाव पहाड़ी से निकलती है।",
                subjectId = "bhugol",
                topicHi = "नदियाँ"
            )
        )
        val completed = QuizAttempt(
            id = "att_done",
            subjectId = "itihas",
            topicHi = "मिश्रित",
            questionIds = listOf("q1", "q2"),
            answers = mapOf("q1" to 0L, "q2" to 2L),
            status = "COMPLETED",
            score = 1L,
            correctCount = 1L,
            incorrectCount = 1L,
            skippedCount = 0L,
            timeConsumedSeconds = 95L
        )
        val resultState = ActiveQuizUiState(
            attempt = completed,
            mcqs = sampleMcqs,
            currentIndex = 0,
            answers = mapOf("q1" to 0, "q2" to 2),
            markedIds = emptySet(),
            visitedIds = setOf("q1", "q2"),
            remainingSeconds = 25,
            completedAttempt = completed
        )
        val bookmarks = listOf(
            BookmarkRecord(id = "MCQ_q1", userId = "u1", itemType = "MCQ", itemId = "q1", subjectId = "itihas", topicHi = "मेवाड़", titlePreview = "सही उत्तर")
        )

        composeRule.setContent {
            VijetaTheme {
                QuizAndResultHost(
                    quizState = resultState,
                    bookmarks = bookmarks,
                    onSelectAnswer = { _, _ -> },
                    onToggleMark = {},
                    onGoToQuestion = {},
                    onSaveAndNext = {},
                    onSubmitQuiz = {},
                    onToggleBookmark = { _, _, _, _, _ -> },
                    onExit = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Analysis tab metrics
        composeRule.onNodeWithText("1.33 / 4.00").assertIsDisplayed()
        composeRule.onNodeWithTag("results_lazy_column").performScrollToNode(hasAnyDescendant(hasText("50%")))
        composeRule.onNodeWithText("50%").assertIsDisplayed()
        composeRule.onNodeWithText("01:35").assertIsDisplayed()
        composeRule.onNodeWithTag("results_lazy_column").performScrollToNode(
            hasAnyDescendant(hasText("सुधार के क्षेत्र (कमजोर टॉपिक): नदियाँ (1 गलत)"))
        )
        composeRule.onNodeWithText("सुधार के क्षेत्र (कमजोर टॉपिक): नदियाँ (1 गलत)").assertIsDisplayed()

        // Switch to Solutions tab and filter Saved / Wrong
        composeRule.onNodeWithTag("result_tab_SOLUTIONS").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("solution_filter_SAVED").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("1. सही उत्तर वाला प्रश्न?").assertIsDisplayed()

        composeRule.onNodeWithTag("solution_filter_WRONG").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("1. गलत उत्तर वाला प्रश्न?").assertIsDisplayed()

        // Open Question-by-Question Explanation Viewer for Wrong Q2
        composeRule.onNodeWithTag("view_solution_link_2").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("toggle_solution_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Hide Solution").assertIsDisplayed()
        composeRule.onNodeWithText("SOLUTION").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("मुख्य बिंदु (Key Points)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("बनास व चम्बल राजस्थान की प्रमुख नदियाँ हैं।").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("अतिरिक्त जानकारी (Additional Info)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Reattempt Mode").assertIsDisplayed()

        // Collapse Solution with Hide Solution button
        composeRule.onNodeWithTag("toggle_solution_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("View Solution").performScrollTo().assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("SOLUTION").fetchSemanticsNodes().isEmpty())

        // Toggle Reattempt Mode ON and re-answer Q2 correctly
        composeRule.onNodeWithTag("reattempt_mode_switch").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("solution_option_1").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("SOLUTION").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun flashcardDeckUi_flipsShufflesNavigatesAndRecordsReviews() {
        val cards = listOf(
            FlashcardEntity("fc1", "राजस्थान दिवस कब मनाया जाता है?", "30 मार्च", subjectId = "itihas"),
            FlashcardEntity("fc2", "राजस्थान का राज्य वृक्ष?", "खेजड़ी", subjectId = "samanya_gyan")
        )
        val reviews = mapOf(
            "fc2" to FlashcardReview(id = "fc2", userId = "u1", cardId = "fc2", subjectId = "samanya_gyan", reviewState = "MASTERED", nextReviewEpochMs = System.currentTimeMillis() + 86_400_000L)
        )
        var lastReviewRecorded: Pair<String, Boolean>? = null

        composeRule.setContent {
            VijetaTheme {
                FlashcardDeckContent(
                    rawCards = cards,
                    reviewMap = reviews,
                    selectedSubjectId = "",
                    onSelectSubject = {},
                    onReview = { card, mastered -> lastReviewRecorded = card.id to mastered }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("कार्ड 1").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("1 / 2").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("flashcard_shuffle_button").assertIsDisplayed()
        composeRule.onNodeWithText("शफ़ल करें").assertIsDisplayed()
        composeRule.onNodeWithText("राजस्थान दिवस कब मनाया जाता है?").assertIsDisplayed()

        // Flip 3D card and verify back content
        composeRule.onNodeWithTag("flashcard_surface").performClick()
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("30 मार्च").assertIsDisplayed()

        // Record Revise Again -> advances to card 2
        composeRule.onNodeWithTag("flashcard_again_button").performClick()
        composeRule.waitForIdle()
        assertEquals("fc1" to false, lastReviewRecorded)
        composeRule.onNodeWithText("कार्ड 2").assertIsDisplayed()

        // Go back to card 1 & Got It
        composeRule.onNodeWithTag("flashcard_prev_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("कार्ड 1").assertIsDisplayed()
        composeRule.onNodeWithTag("flashcard_mastered_button").performClick()
        assertEquals("fc1" to true, lastReviewRecorded)

        // Filter Due only -> fc2 is future mastered, so only fc1 remains
        composeRule.onNodeWithTag("flashcard_due_filter").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("कार्ड 1").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("1 / 1").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("flashcard_daily_target").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("Spaced Repetition सक्रिय", substring = true).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun homeAnalyticsUi_displaysStatsResumeRevisionProgressAndSixSubjects() {
        val inventories = Taxonomy.SUBJECTS.map {
            SubjectInventory(it.id, it.titleHi, it.shortTitleHi, it.subtitleHi, 100, 150, 500)
        }
        val unfinished = QuizAttempt(
            id = "att_resume",
            subjectId = "itihas",
            topicHi = "सभ्यताएँ",
            questionIds = listOf("m1", "m2", "m3"),
            answers = mapOf("m1" to 0L),
            remainingSeconds = 180L,
            status = "IN_PROGRESS"
        )
        val revision = RevisionProgress(
            mistakeCorrectedCount = 3,
            mistakePendingCount = 2,
            flashcardMasteredCount = 12,
            flashcardAgainCount = 4
        )
        val mistakes = listOf(
            MistakeRecord(id = "m1", userId = "u1", mcqId = "m1", subjectId = "itihas", topicHi = "सभ्यताएँ", status = "WRONG"),
            MistakeRecord(id = "m2", userId = "u1", mcqId = "m2", subjectId = "bhugol", topicHi = "नदियाँ", status = "WRONG")
        )

        composeRule.setContent {
            VijetaTheme {
                HomeScreen(
                    userProfile = UserProfile(userId = "u1", displayName = "टेस्ट अभ्यर्थी", totalSolved = 40L, totalCorrect = 32L),
                    isAdmin = false,
                    subjectInventories = inventories,
                    unfinishedAttempt = unfinished,
                    completedAttempts = emptyList(),
                    mistakes = mistakes,
                    subjectAnalytics = listOf(SubjectAnalytics("itihas", "राजस्थान का इतिहास", 40, 32, 80)),
                    topicAnalytics = listOf(TopicAnalytics("itihas", "सभ्यताएँ", 20, 16, 80)),
                    revisionProgress = revision,
                    onResumeAttempt = {},
                    onStartMistakeRevision = {},
                    onSubjectClick = {},
                    onOpenAttemptResult = {},
                    onOpenAdmin = {},
                    onSignOut = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("home_search_button").assertIsDisplayed()
        composeRule.onNodeWithTag("home_lazy_column")
            .performScrollToNode(hasAnyDescendant(hasText("40")))
        composeRule.onNodeWithText("40").assertIsDisplayed()
        composeRule.onNodeWithText("80%").assertIsDisplayed()
        composeRule.onNodeWithText("3/5").assertIsDisplayed()
        composeRule.onNodeWithTag("home_lazy_column")
            .performScrollToNode(hasTestTag("quick_action_daily"))
        composeRule.onNodeWithTag("quick_action_daily").assertIsDisplayed()
        composeRule.onNodeWithTag("quick_action_notes").assertIsDisplayed()
        composeRule.onNodeWithTag("quick_action_flashcards").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("AI नए टेस्ट").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("PYQ प्रश्न").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("home_lazy_column")
            .performScrollToNode(hasAnyDescendant(hasTestTag("resume_last_test_button")))
        composeRule.onNodeWithTag("resume_last_test_button").assertIsDisplayed()

        // Raw DB inventory counts must never appear on student Home cards
        assertTrue(composeRule.onAllNodesWithText("नोट्स 100", substring = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("फ्लैशकार्ड 150", substring = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("MCQ 500", substring = true).fetchSemanticsNodes().isEmpty())

        // Scroll Home LazyColumn to verify 6-subject grid renders cleanly
        composeRule.onNodeWithTag("home_lazy_column")
            .performScrollToNode(hasTestTag("subject_card_samanya_gyan"))
        composeRule.onNodeWithTag("subject_card_samanya_gyan").assertIsDisplayed()

        // Scroll back up to open Analytics Dialog
        composeRule.onNodeWithTag("home_lazy_column")
            .performScrollToNode(hasTestTag("open_analytics_button"))
        composeRule.onNodeWithTag("open_analytics_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("analytics_lazy_column")
            .performScrollToNode(hasText("पुनरावृत्ति प्रगति (Revision Progress)"))
        composeRule.onNodeWithText("गलत प्रश्न सुधारे गए: 3 / 5 (60%)").assertIsDisplayed()
        composeRule.onNodeWithText("फ्लैशकार्ड याद हुए: 12 • दोहराना शेष: 4").assertIsDisplayed()
    }

    @Test
    fun explanationEnrichment_detectsCrossReferences_andBuildsNoteGroundedExplanation() {
        assertTrue(Taxonomy.needsExplanationEnrichment("उपर्युक्त प्रश्न की व्याख्या देखें।"))
        assertTrue(Taxonomy.needsExplanationEnrichment("व्याख्या इसी पुस्तक के पृष्ठ 10 पर देखें।"))
        assertTrue(Taxonomy.needsExplanationEnrichment("अग्रलिखित सारणी में देखें।"))
        assertTrue(Taxonomy.needsExplanationEnrichment(""))
        assertFalse(Taxonomy.needsExplanationEnrichment("कालीबंगा हनुमानगढ़ जिले में घग्घर नदी के किनारे स्थित प्राचीन स्थल है।"))

        val mcq = McqEntity(
            id = "mcq_kalibanga",
            questionHi = "कालीबंगा सभ्यता किस नदी के किनारे विकसित हुई?",
            option0Hi = "बनास",
            option1Hi = "घग्घर",
            option2Hi = "लूणी",
            option3Hi = "चम्बल",
            correctIndex = 1,
            explanationHi = "उपर्युक्त प्रश्न की व्याख्या देखें।",
            subjectId = "itihas",
            topicHi = "प्राचीन सभ्यताएँ"
        )
        val groundingNote = NoteEntity(
            id = "note_kalibanga",
            titleHi = "कालीबंगा सभ्यता",
            contentHi = "कालीबंगा हनुमानगढ़ जिले में प्राचीन सरस्वती (घग्घर) नदी के बाएँ तट पर स्थित हड़प्पा कालीन स्थल है। यहाँ से जूते हुए खेत के साक्ष्य मिले हैं।",
            subjectId = "itihas",
            topicHi = "प्राचीन सभ्यताएँ"
        )
        val enriched = AiExamBrainRepository().buildNoteGroundedExplanation(mcq, listOf(groundingNote))
        assertFalse(Taxonomy.needsExplanationEnrichment(enriched))
        assertTrue(enriched.contains("घग्घर"))
        assertTrue(enriched.contains("कालीबंगा"))
    }

    @Test
    fun quizIntroScreen_displaysQuestionsMarksTimeHindiAndStartsQuiz() {
        val sampleMcqs = List(15) { i ->
            McqEntity("m_$i", "प्रश्न $i?", "अ", "ब", "स", "द", 0, "व्याख्या $i", "itihas", "मेवाड़ का इतिहास")
        }
        var started = false
        composeRule.setContent {
            VijetaTheme {
                QuizIntroScreen(
                    introState = QuizIntroUiState(
                        subjectId = "itihas",
                        topicHi = "मेवाड़ का इतिहास",
                        setIndex = 0,
                        mode = "SET",
                        mcqs = sampleMcqs
                    ),
                    onStartQuiz = { started = true },
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("QUESTIONS").assertIsDisplayed()
        composeRule.onNodeWithText("MARKS").assertIsDisplayed()
        composeRule.onNodeWithText("TOTAL TIME").assertIsDisplayed()
        composeRule.onNodeWithText("Hindi • हिंदी").assertIsDisplayed()
        composeRule.onNodeWithText("15 Min").assertIsDisplayed()
        composeRule.onNodeWithTag("intro_start_quiz_button").performClick()
        assertTrue(started)
    }

    @Test
    fun mainNavigation_hasFourTabs_includingNotes() {
        assertEquals(4, MainTab.entries.size)
        assertTrue(MainTab.entries.any { it == MainTab.NOTES && it.labelHi == "नोट्स" && it.route == "notes" })
    }

    @Test
    fun notesScreenContent_navigatesTopicsToReaderAdjustsFontAndJumpsToPractice() {
        val sampleNote = NoteEntity(
            id = "n_mewar_1",
            titleHi = "महाराणा प्रताप व हल्दीघाटी",
            contentHi = "18 जून 1576 को हल्दीघाटी का ऐतिहासिक युद्ध लड़ा गया। चेतक उनकी स्वामिभक्त सवारी था।",
            titleEn = "Maharana Pratap & Haldighati",
            contentEn = "The battle of Haldighati was fought in June 1576.",
            subjectId = "itihas",
            topicHi = "मेवाड़ का इतिहास"
        )
        var selectedTopic: String? = null
        var selectedNote: NoteEntity? = null
        var fontDeltaApplied = 0f
        var jumpedToPractice: Pair<String, String?>? = null

        composeRule.setContent {
            VijetaTheme {
                NotesScreenContent(
                    selectedSubjectId = "itihas",
                    selectedTopicHi = "मेवाड़ का इतिहास",
                    selectedNote = sampleNote,
                    searchQuery = "",
                    searchResults = emptyList(),
                    topics = listOf(TopicCountRow("मेवाड़ का इतिहास", 1)),
                    notesInTopic = listOf(sampleNote),
                    savedNoteIds = emptySet(),
                    readerFontSizeSp = 17f,
                    onSelectSubject = {},
                    onSelectTopic = { selectedTopic = it },
                    onSelectNote = { selectedNote = it },
                    onClearNote = { selectedNote = null },
                    onClearTopic = { selectedTopic = null },
                    onSearchQueryChange = {},
                    onAdjustFontSize = { fontDeltaApplied = it },
                    onToggleBookmark = {},
                    onPracticeSubjectTopic = { sid, t -> jumpedToPractice = sid to t },
                    onOpenFlashcards = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("महाराणा प्रताप व हल्दीघाटी").assertIsDisplayed()
        composeRule.onNodeWithTag("note_font_increase").performClick()
        assertEquals(1.5f, fontDeltaApplied)

        composeRule.onNodeWithTag("note_reader_lang_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Maharana Pratap & Haldighati").assertIsDisplayed()

        composeRule.onNodeWithTag("note_to_practice_button").performScrollTo().performClick()
        assertEquals("itihas" to "मेवाड़ का इतिहास", jumpedToPractice)
    }

    @Test
    fun solutionDetail_showsMarkingAndNoEnglishLabel_withZeroStudentAi() {
        val mcq = McqEntity(
            id = "m_no_en",
            questionHi = "हल्दीघाटी युद्ध किस वर्ष हुआ?",
            option0Hi = "1576",
            option1Hi = "1527",
            option2Hi = "1544",
            option3Hi = "1582",
            correctIndex = 0,
            explanationHi = "हल्दीघाटी का युद्ध 1576 में लड़ा गया।",
            subjectId = "itihas",
            topicHi = "मेवाड़"
        )
        val completed = QuizAttempt(
            id = "att_no_en",
            subjectId = "itihas",
            topicHi = "मेवाड़",
            questionIds = listOf("m_no_en"),
            answers = mapOf("m_no_en" to 0L),
            status = "COMPLETED",
            score = 200L,
            correctCount = 1L
        )
        var englishMode = false
        val state = ActiveQuizUiState(
            attempt = completed,
            mcqs = listOf(mcq),
            currentIndex = 0,
            answers = mapOf("m_no_en" to 0),
            markedIds = emptySet(),
            visitedIds = setOf("m_no_en"),
            remainingSeconds = 30,
            completedAttempt = completed,
            isEnglishMode = true
        )

        composeRule.setContent {
            VijetaTheme {
                QuizAndResultHost(
                    quizState = state,
                    bookmarks = emptyList(),
                    onSelectAnswer = { _, _ -> },
                    onToggleMark = {},
                    onGoToQuestion = {},
                    onSaveAndNext = {},
                    onSubmitQuiz = {},
                    onToggleLanguage = { englishMode = !englishMode },
                    onToggleBookmark = { _, _, _, _, _ -> },
                    onExit = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("result_tab_SOLUTIONS").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("view_solution_link_1").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("+2  -2/3").assertIsDisplayed()
        composeRule.onNodeWithTag("solution_no_english_label").assertIsDisplayed()
        composeRule.onNodeWithText("अंग्रेज़ी उपलब्ध नहीं").assertIsDisplayed()
        composeRule.onNodeWithTag("solution_read_notes_button").performScrollTo().assertIsDisplayed()
        assertTrue(composeRule.onAllNodes(hasTestTag("ai_tutor_card")).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodes(hasTestTag("rewarded_unlock_ai_tutor_button")).fetchSemanticsNodes().isEmpty())
        assertEquals(3, ThemeMode.entries.size)
    }

    @Test
    fun parseStructuredSolution_parsesExplicitSectionsAndPlainProseIntoBullets() {
        val mcq = McqEntity(
            id = "m_sol",
            questionHi = "कोणार्क का सूर्य मंदिर किस शताब्दी में बना?",
            option0Hi = "13वीं शताब्दी",
            option1Hi = "11वीं शताब्दी",
            option2Hi = "10वीं शताब्दी",
            option3Hi = "12वीं शताब्दी",
            correctIndex = 0,
            explanationHi = "यह 13वीं शताब्दी में नरसिंहदेव प्रथम द्वारा बनवाया गया। यह सूर्य देव को समर्पित है। यह यूनेस्को विश्व धरोहर स्थल है।",
            subjectId = "kala_sanskriti",
            topicHi = "स्थापत्य कला"
        )
        val parsed = parseStructuredSolution(
            mcq = mcq,
            rawExplanation = mcq.explanationHi,
            correctOptionText = "13वीं शताब्दी",
            isEnglish = false
        )
        assertEquals("13वीं शताब्दी", parsed.highlightedAnswer)
        assertTrue(parsed.keyPoints.isNotEmpty())
        assertTrue(parsed.additionalInfo.isNotEmpty())
    }

    @Test
    fun analysisTab_showsNegativeMarkingTrapCoachWhenIncorrectExists() {
        val mcq1 = McqEntity("m1", "Q1?", "A", "B", "C", "D", 0, "Exp1", "itihas", "मेवाड़")
        val mcq2 = McqEntity("m2", "Q2?", "A", "B", "C", "D", 0, "Exp2", "itihas", "मेवाड़")
        val mcq3 = McqEntity("m3", "Q3?", "A", "B", "C", "D", 0, "Exp3", "itihas", "मेवाड़")
        val completed = QuizAttempt(
            id = "att_trap",
            subjectId = "itihas",
            topicHi = "मेवाड़",
            questionIds = listOf("m1", "m2", "m3"),
            answers = mapOf("m1" to 0L, "m2" to 1L, "m3" to 2L),
            status = "COMPLETED",
            score = 67L,
            correctCount = 1L,
            incorrectCount = 2L,
            skippedCount = 0L
        )
        val state = ActiveQuizUiState(
            attempt = completed,
            mcqs = listOf(mcq1, mcq2, mcq3),
            currentIndex = 0,
            answers = mapOf("m1" to 0, "m2" to 1, "m3" to 2),
            markedIds = emptySet(),
            visitedIds = setOf("m1", "m2", "m3"),
            remainingSeconds = 60,
            completedAttempt = completed
        )

        composeRule.setContent {
            VijetaTheme {
                QuizAndResultHost(
                    quizState = state,
                    bookmarks = emptyList(),
                    onSelectAnswer = { _, _ -> },
                    onToggleMark = {},
                    onGoToQuestion = {},
                    onSaveAndNext = {},
                    onSubmitQuiz = {},
                    onToggleBookmark = { _, _, _, _, _ -> },
                    onExit = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("results_lazy_column").performScrollToNode(hasTestTag("negative_marking_coach_card"))
        composeRule.onNodeWithTag("negative_marking_coach_card").assertIsDisplayed()
    }

    @Test
    fun homeScreen_showsWeightedFullMockCardAndTriggersCallback() {
        var triggeredCount = -1
        composeRule.setContent {
            VijetaTheme {
                HomeScreen(
                    userProfile = null,
                    isAdmin = false,
                    subjectInventories = emptyList(),
                    unfinishedAttempt = null,
                    completedAttempts = emptyList(),
                    mistakes = emptyList(),
                    subjectAnalytics = emptyList(),
                    topicAnalytics = emptyList(),
                    onResumeAttempt = {},
                    onStartMistakeRevision = {},
                    onSubjectClick = {},
                    onOpenAttemptResult = {},
                    onOpenAdmin = {},
                    onSignOut = {},
                    targetExamProfile = com.example.core.TargetExamProfile.BALANCED_RAS_RSSB,
                    onStartFullMock = { triggeredCount = it }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_lazy_column").performScrollToNode(hasTestTag("start_full_mock_button"))
        composeRule.onNodeWithTag("full_mock_count_50").performClick()
        composeRule.onNodeWithTag("start_full_mock_button").performClick()
        assertEquals(50, triggeredCount)
    }
}
