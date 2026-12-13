package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.TargetExamProfile
import com.example.core.Taxonomy
import com.example.core.UserPreferences
import com.example.core.friendlyFirestoreMessage
import com.example.data.ai.AiExamBrainRepository
import com.example.data.local.ContentRepository
import com.example.data.local.FlashcardEntity
import com.example.data.local.McqEntity
import com.example.data.local.SubjectInventory
import com.example.data.local.NoteEntity
import com.example.data.local.TopicSearchRow
import com.example.data.local.UserProgressRepository
import kotlinx.coroutines.flow.Flow
import com.example.data.remote.BookmarkRecord
import com.example.data.remote.FirestoreRepository
import com.example.data.remote.FlashcardReview
import com.example.data.remote.MistakeRecord
import com.example.data.remote.QuizAttempt
import com.example.data.remote.UserProfile
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class MistakeFilter(val labelHi: String) {
    ALL("सभी गलत प्रश्न"),
    RECENT("हाल ही में गलत"),
    REPEATED("बार-बार गलत"),
    CORRECTED("पहले सुधारे गए")
}

enum class SolutionFilter(val labelHi: String) {
    ALL("सभी"),
    WRONG("गलत"),
    CORRECT("सही"),
    UNATTEMPTED("छोड़े"),
    SAVED("सहेजे गए")
}

enum class PracticeAttemptFilter(val labelHi: String) {
    ALL("सभी"),
    UNATTEMPTED("अप्रयासित"),
    ATTEMPTED("प्रयासित")
}

data class QuizIntroUiState(
    val subjectId: String,
    val topicHi: String,
    val setIndex: Int,
    val mode: String,
    val mcqs: List<McqEntity>
) {
    val totalQuestions: Int get() = mcqs.size
    val totalMarks: Int get() = mcqs.size * 2
    val totalMinutes: Int get() = mcqs.size.coerceAtLeast(1)
}

data class ActiveQuizUiState(
    val attempt: QuizAttempt,
    val mcqs: List<McqEntity>,
    val currentIndex: Int,
    val answers: Map<String, Int>,
    val markedIds: Set<String>,
    val visitedIds: Set<String> = emptySet(),
    val remainingSeconds: Int,
    val isSubmitting: Boolean = false,
    val completedAttempt: QuizAttempt? = null,
    val isEnglishMode: Boolean = false,
    val isTranslatingQuestion: Boolean = false,
    val isEnrichingExplanations: Boolean = false,
    val questionElapsedSeconds: Map<String, Int> = emptyMap()
)

data class SubjectAnalytics(
    val subjectId: String,
    val titleHi: String,
    val attempted: Int,
    val correct: Int,
    val accuracyPct: Int
)

data class TopicAnalytics(
    val subjectId: String,
    val topicHi: String,
    val attempted: Int,
    val correct: Int,
    val accuracyPct: Int
)

data class RevisionProgress(
    val mistakeCorrectedCount: Int = 0,
    val mistakePendingCount: Int = 0,
    val flashcardMasteredCount: Int = 0,
    val flashcardAgainCount: Int = 0
) {
    val totalMistakesTracked: Int get() = mistakeCorrectedCount + mistakePendingCount
    val mistakeRecoveryPct: Int
        get() = if (totalMistakesTracked > 0) (mistakeCorrectedCount * 100) / totalMistakesTracked else 0
    val totalFlashcardsReviewed: Int get() = flashcardMasteredCount + flashcardAgainCount
}

sealed class AiTutorUiState {
    object Idle : AiTutorUiState()
    object Loading : AiTutorUiState()
    data class Success(val explanation: String) : AiTutorUiState()
    data class Error(val message: String) : AiTutorUiState()
}

class VijetaViewModel(
    private val contentRepo: ContentRepository,
    private val firestoreRepo: FirestoreRepository,
    private val prefs: UserPreferences,
    val currentUserId: String,
    private val aiRepo: AiExamBrainRepository = AiExamBrainRepository(),
    private val progressRepo: UserProgressRepository = UserProgressRepository(contentRepo.database, firestoreRepo)
) : ViewModel() {

    val isDarkTheme: StateFlow<Boolean> = prefs.isDarkTheme.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        true
    )

    val targetExamProfile: StateFlow<TargetExamProfile> = prefs.targetExamProfile.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        TargetExamProfile.BALANCED_RAS_RSSB
    )

    val aiTutorRemainingToday: StateFlow<Int> = prefs.aiTutorRemainingToday.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        UserPreferences.DAILY_FREE_AI_TUTOR_QUOTA
    )

    private val _aiTutorState = MutableStateFlow<AiTutorUiState>(AiTutorUiState.Idle)
    val aiTutorState: StateFlow<AiTutorUiState> = _aiTutorState.asStateFlow()

    private val _postQuizCompletedQuestions = MutableSharedFlow<Int>()
    val postQuizCompletedQuestions: SharedFlow<Int> = _postQuizCompletedQuestions.asSharedFlow()

    private val _isSeeding = MutableStateFlow(true)
    val isSeeding: StateFlow<Boolean> = _isSeeding.asStateFlow()

    private val _isAdmin = MutableStateFlow(false)
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _errorBanner = MutableStateFlow<String?>(null)
    val errorBanner: StateFlow<String?> = _errorBanner.asStateFlow()

    val subjectInventories: StateFlow<List<SubjectInventory>> =
        contentRepo.observeSubjectInventories().stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            Taxonomy.SUBJECTS.map {
                SubjectInventory(it.id, it.titleHi, it.shortTitleHi, it.subtitleHi, 0, 0, 0)
            }
        )

    // Unlimited local Room SSOT for quiz history, mistakes, bookmarks, and SRS reviews
    val quizHistory: StateFlow<List<QuizAttempt>> = progressRepo.observeQuizHistory(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeUnfinishedAttempt: StateFlow<QuizAttempt?> = quizHistory.map { list ->
        list.firstOrNull { it.status == "IN_PROGRESS" && it.questionIds.isNotEmpty() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val completedAttempts: StateFlow<List<QuizAttempt>> = quizHistory.map { list ->
        list.filter { it.status == "COMPLETED" }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val userProfile: StateFlow<UserProfile?> = combine(
        firestoreRepo.observeUserProfile(currentUserId).catch { err ->
            unwrapFirestoreFlowError("userProfile", err)
            emit(null)
        },
        completedAttempts
    ) { remote, attempts ->
        val localSolved = attempts.sumOf { it.correctCount + it.incorrectCount }
        val localCorrect = attempts.sumOf { it.correctCount }
        val base = remote ?: UserProfile(
            userId = currentUserId,
            displayName = if (currentUserId == "offline_demo_user") "विजेता अभ्यर्थी (ऑफ़लाइन डेमो)" else "विजेता अभ्यर्थी"
        )
        base.copy(
            totalSolved = maxOf(base.totalSolved, localSolved),
            totalCorrect = maxOf(base.totalCorrect, localCorrect)
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val mistakes: StateFlow<List<MistakeRecord>> = progressRepo.observeMistakes(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val bookmarks: StateFlow<List<BookmarkRecord>> = progressRepo.observeBookmarks(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val flashcardReviews: StateFlow<Map<String, FlashcardReview>> =
        progressRepo.observeFlashcardReviews(currentUserId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    // Analytics derived from full local Room history (never truncated at 60 attempts)
    val subjectAnalytics: StateFlow<List<SubjectAnalytics>> =
        combine(completedAttempts, mistakes) { attempts, _ ->
            Taxonomy.SUBJECTS.map { sub ->
                val subAttempts = attempts.filter { it.subjectId == sub.id }
                val totalCorrect = subAttempts.sumOf { it.correctCount.toInt() }
                val totalAnswered = subAttempts.sumOf { (it.correctCount + it.incorrectCount).toInt() }
                val acc = if (totalAnswered > 0) (totalCorrect * 100) / totalAnswered else 0
                SubjectAnalytics(sub.id, sub.titleHi, totalAnswered, totalCorrect, acc)
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val topicAnalytics: StateFlow<List<TopicAnalytics>> =
        completedAttempts.map { attempts ->
            attempts.groupBy { it.subjectId to it.topicHi }.map { (key, list) ->
                val corr = list.sumOf { it.correctCount.toInt() }
                val att = list.sumOf { (it.correctCount + it.incorrectCount).toInt() }
                val acc = if (att > 0) (corr * 100) / att else 0
                TopicAnalytics(key.first, key.second, att, corr, acc)
            }.sortedBy { it.accuracyPct }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val revisionProgress: StateFlow<RevisionProgress> =
        combine(mistakes, flashcardReviews) { mistakeList, reviewMap ->
            val corrected = mistakeList.count { it.status == "CORRECTED" }
            val pending = mistakeList.count { it.status == "WRONG" }
            val mastered = reviewMap.values.count { it.reviewState == "MASTERED" }
            val again = reviewMap.values.count { it.reviewState == "AGAIN" }
            RevisionProgress(
                mistakeCorrectedCount = corrected,
                mistakePendingCount = pending,
                flashcardMasteredCount = mastered,
                flashcardAgainCount = again
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), RevisionProgress())

    // Pre-Test Intro & Active Quiz Engine state
    private val _quizIntro = MutableStateFlow<QuizIntroUiState?>(null)
    val quizIntro: StateFlow<QuizIntroUiState?> = _quizIntro.asStateFlow()

    private val _activeQuiz = MutableStateFlow<ActiveQuizUiState?>(null)
    val activeQuiz: StateFlow<ActiveQuizUiState?> = _activeQuiz.asStateFlow()
    private var timerJob: Job? = null
    private var explanationJob: Job? = null

    init {
        viewModelScope.launch {
            _isSeeding.value = true
            contentRepo.ensureSeeded()
            _isSeeding.value = false
        }
        viewModelScope.launch {
            firestoreRepo.ensureUserProfile().onFailure {
                _errorBanner.value = friendlyFirestoreMessage(it)
            }
            _isAdmin.value = firestoreRepo.checkIsAdmin()
            progressRepo.syncAndReconcile(currentUserId)
        }
        viewModelScope.launch {
            if (!firestoreRepo.isFirebaseAvailable || currentUserId == "offline_demo_user") return@launch
            var latestCursor = prefs.getLastSyncedUpdatedAt()
            firestoreRepo.syncPublishedContentDelta(since = latestCursor, pageSize = 200) { items, pageMaxTs ->
                contentRepo.syncApprovedPublishedContent(items)
                if (pageMaxTs != null) {
                    prefs.setLastSyncedUpdatedAt(pageMaxTs)
                    latestCursor = pageMaxTs
                }
            }.onFailure { err ->
                unwrapFirestoreFlowError("publishedContentDelta", err)
            }

            firestoreRepo.observePublishedContentDeltaTail(since = latestCursor)
                .catch { err -> unwrapFirestoreFlowError("publishedContentTail", err) }
                .collect { (items, maxTs) ->
                    if (items.isNotEmpty()) {
                        contentRepo.syncApprovedPublishedContent(items)
                        if (maxTs != null) {
                            prefs.setLastSyncedUpdatedAt(maxTs)
                        }
                    }
                }
        }
    }

    fun clearToast() { _toastMessage.value = null }
    fun clearError() { _errorBanner.value = null }
    fun showToast(msg: String) { _toastMessage.value = msg }

    fun setDarkTheme(isDark: Boolean) {
        viewModelScope.launch { prefs.setDarkTheme(isDark) }
    }

    fun setTargetExamProfile(profile: TargetExamProfile) {
        viewModelScope.launch { prefs.setTargetExamProfile(profile) }
    }

    fun persistLastInterstitialTimestamp(epochMs: Long) {
        viewModelScope.launch { prefs.setLastInterstitialEpochMs(epochMs) }
    }

    fun grantRewardedAiTutorCredits() {
        viewModelScope.launch {
            prefs.grantRewardedAiTutorCredits()
            _toastMessage.value = "3 अतिरिक्त AI व्याख्या क्रेडिट अनलॉक हुए!"
        }
    }

    fun askAiDoubtTutor(mcq: McqEntity, studentQuestion: String = "") {
        viewModelScope.launch {
            val remaining = aiTutorRemainingToday.value
            if (remaining <= 0) {
                _toastMessage.value = "दैनिक AI व्याख्या सीमा समाप्त हो गई है। रिवॉर्डेड विज्ञापन देखकर अतिरिक्त 3 क्रेडिट अनलॉक करें।"
                _aiTutorState.value = AiTutorUiState.Error("दैनिक कोटा समाप्त")
                return@launch
            }
            _aiTutorState.value = AiTutorUiState.Loading
            val consumed = prefs.consumeAiTutorCredit()
            if (!consumed) {
                _toastMessage.value = "क्रेडिट उपलब्ध नहीं है।"
                _aiTutorState.value = AiTutorUiState.Error("क्रेडिट उपलब्ध नहीं")
                return@launch
            }
            try {
                val notes = contentRepo.findGroundingNotesForMcq(mcq, limit = 4)
                val explanation = aiRepo.explainMcqDoubtForStudent(
                    mcq = mcq,
                    groundingNotes = notes,
                    studentQuestion = studentQuestion,
                    firebaseReady = firestoreRepo.isFirebaseAvailable
                )
                _aiTutorState.value = AiTutorUiState.Success(explanation)
            } catch (e: Exception) {
                _aiTutorState.value = AiTutorUiState.Error(e.localizedMessage ?: "व्याख्या प्राप्त करने में त्रुटि")
            }
        }
    }

    fun clearAiTutorState() {
        _aiTutorState.value = AiTutorUiState.Idle
    }

    // Practice & Flashcards observations (Notes kept server/Admin-only)
    fun observeMcqTopics(subjectId: String, aiOnly: Boolean = false) =
        contentRepo.observeMcqTopics(subjectId, aiOnly = aiOnly)
    fun observeFlashcards(subjectId: String = "", topicHi: String = "") =
        contentRepo.observeFlashcards(subjectId, topicHi)

    fun observeNoteTopics(subjectId: String): Flow<List<com.example.data.local.TopicCountRow>> =
        contentRepo.observeNoteTopics(subjectId)

    fun observeNotes(subjectId: String, topicHi: String = ""): Flow<List<NoteEntity>> =
        contentRepo.observeNotes(subjectId, topicHi)

    suspend fun searchNotes(query: String): List<NoteEntity> =
        contentRepo.searchNotes(query)

    val readerFontSizeSp: Flow<Float> = prefs.readerFontSizeSp

    fun setReaderFontSizeSp(sizeSp: Float) {
        viewModelScope.launch { prefs.setReaderFontSizeSp(sizeSp) }
    }

    suspend fun searchPracticeTopics(query: String): List<TopicSearchRow> =
        contentRepo.searchPracticeTopics(query)

    suspend fun searchPracticeMcqs(query: String): List<McqEntity> =
        contentRepo.searchPracticeMcqs(query)

    // --- Quiz Intro & Engine ---

    fun startTopicSetQuiz(
        subjectId: String,
        topicHi: String,
        setIndex: Int,
        aiOnly: Boolean = false
    ) {
        viewModelScope.launch {
            val mcqs = contentRepo.getMcqSet(subjectId, topicHi, setIndex, setSize = 25, aiOnly = aiOnly)
            if (mcqs.isEmpty()) {
                _toastMessage.value = "इस सेट में अभी प्रश्न उपलब्ध नहीं हैं।"
                return@launch
            }
            _quizIntro.value = QuizIntroUiState(
                subjectId = subjectId,
                topicHi = topicHi,
                setIndex = setIndex,
                mode = if (aiOnly) "AI_NEW" else "SET",
                mcqs = mcqs
            )
        }
    }

    fun startAllTopicsMixQuiz(subjectId: String, aiOnly: Boolean = false) {
        viewModelScope.launch {
            val mcqs = contentRepo.getRandomMixMcqs(subjectId, limit = 25, aiOnly = aiOnly)
            if (mcqs.isEmpty()) {
                _toastMessage.value = "इस विषय में पर्याप्त प्रश्न उपलब्ध नहीं हैं।"
                return@launch
            }
            val label = if (aiOnly) "AI नए प्रश्न (मिश्रित)" else "सभी विषय मिश्रित अभ्यास"
            _quizIntro.value = QuizIntroUiState(
                subjectId = subjectId,
                topicHi = label,
                setIndex = 0,
                mode = if (aiOnly) "AI_NEW" else "MIX",
                mcqs = mcqs
            )
        }
    }

    fun startWeightedFullMockQuiz(questionCount: Int = targetExamProfile.value.defaultMockQuestions) {
        viewModelScope.launch {
            val profile = targetExamProfile.value
            val mcqs = contentRepo.generateWeightedMockMcqs(profile, questionCount)
            if (mcqs.isEmpty()) {
                _toastMessage.value = "पूर्ण मॉक के लिए प्रश्न अभी उपलब्ध नहीं हैं। कृपया पैक सिंक करें।"
                return@launch
            }
            _quizIntro.value = QuizIntroUiState(
                subjectId = Taxonomy.SUBJECTS.first().id,
                topicHi = "${profile.shortBadgeHi} पूर्ण मॉक (${mcqs.size} प्रश्न)",
                setIndex = 0,
                mode = "FULL_MOCK",
                mcqs = mcqs
            )
        }
    }

    fun startSearchQuestionPractice(mcq: McqEntity) {
        viewModelScope.launch {
            val siblings = contentRepo.getMcqSet(mcq.subjectId, mcq.topicHi, setIndex = 0, setSize = 25)
            val ordered = buildList {
                add(mcq)
                addAll(siblings.filter { it.id != mcq.id }.take(24))
            }
            _quizIntro.value = QuizIntroUiState(
                subjectId = mcq.subjectId,
                topicHi = mcq.topicHi,
                setIndex = 0,
                mode = "SET",
                mcqs = ordered
            )
        }
    }

    fun startMistakeRevisionQuiz(filter: MistakeFilter) {
        viewModelScope.launch {
            val allMistakes = mistakes.value
            val selectedIds = when (filter) {
                MistakeFilter.ALL -> allMistakes.filter { it.status == "WRONG" }.map { it.mcqId }
                MistakeFilter.RECENT -> allMistakes.filter { it.status == "WRONG" }.take(25).map { it.mcqId }
                MistakeFilter.REPEATED -> allMistakes.filter { it.status == "WRONG" && it.wrongCount >= 2L }.map { it.mcqId }
                MistakeFilter.CORRECTED -> allMistakes.filter { it.status == "CORRECTED" }.map { it.mcqId }
            }.distinct().take(25)

            if (selectedIds.isEmpty()) {
                _toastMessage.value = "इस श्रेणी में दोहराने के लिए कोई प्रश्न नहीं है।"
                return@launch
            }
            val mcqs = contentRepo.getMcqsByIds(selectedIds)
            if (mcqs.isEmpty()) {
                _toastMessage.value = "चयनित प्रश्न डेटाबेस में नहीं मिले।"
                return@launch
            }
            _quizIntro.value = QuizIntroUiState(
                subjectId = mcqs.first().subjectId,
                topicHi = filter.labelHi,
                setIndex = 0,
                mode = "MISTAKES",
                mcqs = mcqs
            )
        }
    }

    fun dismissQuizIntro() {
        _quizIntro.value = null
    }

    fun confirmStartIntroQuiz() {
        val intro = _quizIntro.value ?: return
        _quizIntro.value = null
        viewModelScope.launch {
            launchQuizSession(
                subjectId = intro.subjectId,
                topicHi = intro.topicHi,
                setIndex = intro.setIndex,
                mode = intro.mode,
                mcqs = intro.mcqs
            )
        }
    }

    fun resumeLastQuiz(attempt: QuizAttempt) {
        viewModelScope.launch {
            val mcqs = contentRepo.getMcqsByIds(attempt.questionIds)
            if (mcqs.isEmpty()) {
                _toastMessage.value = "पिछले टेस्ट के प्रश्न लोड नहीं हो सके।"
                return@launch
            }
            val restoredAnswers = attempt.answers.mapValues { it.value.toInt() }
            val safeIdx = attempt.currentIndex.toInt().coerceIn(0, mcqs.lastIndex)
            val safeRem = attempt.remainingSeconds.toInt().coerceAtLeast(30)
            val initialVisited = buildSet {
                addAll(restoredAnswers.keys)
                addAll(attempt.markedIds)
                mcqs.getOrNull(safeIdx)?.id?.let { add(it) }
            }
            _activeQuiz.value = ActiveQuizUiState(
                attempt = attempt,
                mcqs = mcqs,
                currentIndex = safeIdx,
                answers = restoredAnswers,
                markedIds = attempt.markedIds.toSet(),
                visitedIds = initialVisited,
                remainingSeconds = safeRem
            )
            startTimer()
            triggerExplanationEnrichment(mcqs)
        }
    }

    fun openCompletedResult(attempt: QuizAttempt) {
        viewModelScope.launch {
            val mcqs = contentRepo.getMcqsByIds(attempt.questionIds)
            if (mcqs.isEmpty()) return@launch
            _activeQuiz.value = ActiveQuizUiState(
                attempt = attempt,
                mcqs = mcqs,
                currentIndex = 0,
                answers = attempt.answers.mapValues { it.value.toInt() },
                markedIds = attempt.markedIds.toSet(),
                remainingSeconds = attempt.remainingSeconds.toInt(),
                completedAttempt = attempt
            )
            triggerExplanationEnrichment(mcqs)
        }
    }

    private suspend fun launchQuizSession(
        subjectId: String,
        topicHi: String,
        setIndex: Int,
        mode: String,
        mcqs: List<McqEntity>
    ) {
        val duration = mcqs.size * 60 // 60 sec per question (25 mins for 25 Qs)
        val res = progressRepo.startQuizAttempt(
            userId = currentUserId,
            subjectId = subjectId,
            topicHi = topicHi,
            setIndex = setIndex,
            mode = mode,
            questionIds = mcqs.map { it.id },
            durationSeconds = duration
        )
        res.onSuccess { attempt ->
            _activeQuiz.value = ActiveQuizUiState(
                attempt = attempt,
                mcqs = mcqs,
                currentIndex = 0,
                answers = emptyMap(),
                markedIds = emptySet(),
                visitedIds = setOf(mcqs.first().id),
                remainingSeconds = duration
            )
            startTimer()
            triggerExplanationEnrichment(mcqs)
        }.onFailure {
            _errorBanner.value = friendlyFirestoreMessage(it)
        }
    }

    private fun triggerExplanationEnrichment(mcqs: List<McqEntity>) {
        val missing = mcqs.filter { Taxonomy.needsExplanationEnrichment(it.explanationHi) }
        if (missing.isEmpty()) return
        explanationJob?.cancel()
        explanationJob = viewModelScope.launch {
            _activeQuiz.update { it?.copy(isEnrichingExplanations = true) }
            try {
                val notesMap = missing.associate { m ->
                    m.id to contentRepo.findGroundingNotesForMcq(m, limit = 6)
                }
                val enriched = aiRepo.enrichMissingExplanations(
                    mcqs = missing,
                    notesByMcqId = notesMap,
                    firebaseReady = firestoreRepo.isFirebaseAvailable
                )
                enriched.forEach { (mcqId, expHi) ->
                    contentRepo.updateMcqExplanation(mcqId, expHi)
                }
                _activeQuiz.update { state ->
                    state ?: return@update null
                    val updatedList = state.mcqs.map { m ->
                        val nextExp = enriched[m.id]
                        if (nextExp != null) m.copy(explanationHi = nextExp) else m
                    }
                    state.copy(mcqs = updatedList, isEnrichingExplanations = false)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("VijetaVM", "Explanation enrichment skipped", e)
                _activeQuiz.update { it?.copy(isEnrichingExplanations = false) }
            }
        }
    }

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            var tickCount = 0
            while (true) {
                delay(1000L)
                val state = _activeQuiz.value ?: break
                if (state.completedAttempt != null || state.isSubmitting) break
                val nextSec = (state.remainingSeconds - 1).coerceAtLeast(0)
                val currentMcqId = state.mcqs.getOrNull(state.currentIndex)?.id
                _activeQuiz.update { s ->
                    s ?: return@update null
                    val nextElapsedMap = if (currentMcqId != null) {
                        val prev = s.questionElapsedSeconds[currentMcqId] ?: 0
                        s.questionElapsedSeconds + (currentMcqId to (prev + 1))
                    } else s.questionElapsedSeconds
                    s.copy(remainingSeconds = nextSec, questionElapsedSeconds = nextElapsedMap)
                }
                tickCount++
                if (nextSec == 0) {
                    submitActiveQuiz()
                    break
                } else if (tickCount % 12 == 0) {
                    persistCurrentQuizProgress()
                }
            }
        }
    }

    fun toggleQuizLanguage(targetMcqId: String? = null) {
        val state = _activeQuiz.value ?: return
        val nextEnglish = !state.isEnglishMode
        _activeQuiz.update { it?.copy(isEnglishMode = nextEnglish) }
        if (!nextEnglish) return
        val resolvedId = targetMcqId ?: state.mcqs.getOrNull(state.currentIndex)?.id ?: return
        translateMcqIfNeeded(resolvedId, showOfflineToast = true)
    }

    fun ensureQuestionEnglish(mcqId: String) {
        val state = _activeQuiz.value ?: return
        if (!state.isEnglishMode) return
        translateMcqIfNeeded(mcqId, showOfflineToast = false)
    }

    private fun translateCurrentIfNeeded(showOfflineToast: Boolean = false) {
        val state = _activeQuiz.value ?: return
        if (!state.isEnglishMode) return
        val currentMcq = state.mcqs.getOrNull(state.currentIndex) ?: return
        translateMcqIfNeeded(currentMcq.id, showOfflineToast = showOfflineToast)
    }

    private fun translateMcqIfNeeded(mcqId: String, showOfflineToast: Boolean = false) {
        val state = _activeQuiz.value ?: return
        if (!state.isEnglishMode) return
        val targetMcq = state.mcqs.firstOrNull { it.id == mcqId } ?: return
        if (targetMcq.hasEnglishContent()) return

        if (!firestoreRepo.isFirebaseAvailable) {
            if (showOfflineToast) {
                _toastMessage.value = "अंग्रेजी अनुवाद के लिए ऑनलाइन AI सिंक आवश्यक है; हिंदी पाठ दिखाया जा रहा है।"
            }
            return
        }

        viewModelScope.launch {
            _activeQuiz.update { it?.copy(isTranslatingQuestion = true) }
            val translated = aiRepo.translateMcqToEnglish(targetMcq, firebaseReady = true)
            if (translated != null) {
                contentRepo.updateMcqEnglishContent(
                    mcqId = targetMcq.id,
                    questionEn = translated.questionEn,
                    optionsEn = translated.optionsEn,
                    explanationEn = translated.explanationEn
                )
                _activeQuiz.update { cur ->
                    cur ?: return@update null
                    val updatedList = cur.mcqs.map { m ->
                        if (m.id == targetMcq.id) {
                            m.copy(
                                questionEn = translated.questionEn,
                                option0En = translated.optionsEn[0],
                                option1En = translated.optionsEn[1],
                                option2En = translated.optionsEn[2],
                                option3En = translated.optionsEn[3],
                                explanationEn = translated.explanationEn
                            )
                        } else m
                    }
                    cur.copy(mcqs = updatedList, isTranslatingQuestion = false)
                }
            } else {
                _activeQuiz.update { it?.copy(isTranslatingQuestion = false) }
                if (showOfflineToast) {
                    _toastMessage.value = "इस प्रश्न का अंग्रेजी अनुवाद अभी उपलब्ध नहीं हो सका।"
                }
            }
        }
    }

    fun reportQuestion(mcq: McqEntity, reason: String, details: String) {
        viewModelScope.launch {
            firestoreRepo.submitQuestionReport(
                mcqId = mcq.id,
                subjectId = mcq.subjectId,
                topicHi = mcq.topicHi,
                reason = reason,
                details = details
            ).onSuccess {
                _toastMessage.value = "प्रश्न रिपोर्ट सहेजी गई। समीक्षा के लिए धन्यवाद।"
            }.onFailure { err ->
                _errorBanner.value = friendlyFirestoreMessage(err)
            }
        }
    }

    fun selectAnswer(mcqId: String, optionIndex: Int) {
        _activeQuiz.update { state ->
            state ?: return@update null
            state.copy(
                answers = state.answers + (mcqId to optionIndex),
                visitedIds = state.visitedIds + mcqId
            )
        }
        viewModelScope.launch { persistCurrentQuizProgress() }
    }

    fun toggleMarkForReview(mcqId: String) {
        _activeQuiz.update { state ->
            state ?: return@update null
            val nextMarked = if (mcqId in state.markedIds) state.markedIds - mcqId else state.markedIds + mcqId
            state.copy(
                markedIds = nextMarked,
                visitedIds = state.visitedIds + mcqId
            )
        }
        viewModelScope.launch { persistCurrentQuizProgress() }
    }

    fun goToQuestion(index: Int) {
        _activeQuiz.update { state ->
            state ?: return@update null
            val clamped = index.coerceIn(0, state.mcqs.lastIndex)
            val nextId = state.mcqs[clamped].id
            state.copy(
                currentIndex = clamped,
                visitedIds = state.visitedIds + nextId
            )
        }
        translateCurrentIfNeeded(showOfflineToast = false)
        viewModelScope.launch { persistCurrentQuizProgress() }
    }

    fun saveAndNext() {
        val state = _activeQuiz.value ?: return
        if (state.currentIndex < state.mcqs.lastIndex) {
            goToQuestion(state.currentIndex + 1)
        } else {
            viewModelScope.launch { persistCurrentQuizProgress() }
        }
    }

    private suspend fun persistCurrentQuizProgress() {
        val state = _activeQuiz.value ?: return
        if (state.completedAttempt != null || state.isSubmitting) return
        progressRepo.saveQuizProgress(
            userId = currentUserId,
            attemptId = state.attempt.id,
            answers = state.answers,
            markedIds = state.markedIds.toList(),
            currentIndex = state.currentIndex,
            remainingSeconds = state.remainingSeconds
        )
    }

    fun submitActiveQuiz() {
        val state = _activeQuiz.value ?: return
        if (state.isSubmitting || state.completedAttempt != null) return
        timerJob?.cancel()
        _activeQuiz.update { it?.copy(isSubmitting = true) }

        viewModelScope.launch {
            val res = progressRepo.submitQuizAttempt(
                userId = currentUserId,
                attempt = state.attempt,
                mcqs = state.mcqs,
                answers = state.answers,
                markedIds = state.markedIds.toList(),
                remainingSeconds = state.remainingSeconds
            )
            res.onSuccess { completed ->
                // Immediate results — no interstitial ad! Ensure any cross-reference explanations are resolved.
                _activeQuiz.update { cur ->
                    cur?.copy(isSubmitting = false, completedAttempt = completed)
                }
                _postQuizCompletedQuestions.emit(completed.correctCount.toInt() + completed.incorrectCount.toInt())
                val latestMcqs = _activeQuiz.value?.mcqs ?: state.mcqs
                if (latestMcqs.any { Taxonomy.needsExplanationEnrichment(it.explanationHi) }) {
                    triggerExplanationEnrichment(latestMcqs)
                }
            }.onFailure { err ->
                _activeQuiz.update { it?.copy(isSubmitting = false) }
                _errorBanner.value = friendlyFirestoreMessage(err)
            }
        }
    }

    fun closeQuizSession() {
        viewModelScope.launch {
            persistCurrentQuizProgress()
            progressRepo.syncPendingOnly(currentUserId)
        }
        timerJob?.cancel()
        explanationJob?.cancel()
        _activeQuiz.value = null
    }

    fun toggleBookmark(
        itemType: String,
        itemId: String,
        subjectId: String,
        topicHi: String,
        titlePreview: String
    ) {
        val currentlySaved = bookmarks.value.any { it.itemType == itemType && it.itemId == itemId }
        viewModelScope.launch {
            progressRepo.toggleBookmark(
                userId = currentUserId,
                itemType = itemType,
                itemId = itemId,
                subjectId = subjectId,
                topicHi = topicHi,
                titlePreview = titlePreview,
                currentlyBookmarked = currentlySaved
            ).onSuccess { savedNow ->
                _toastMessage.value = if (savedNow) "बुकमार्क सहेजा गया" else "बुकमार्क हटाया गया"
            }.onFailure {
                _errorBanner.value = friendlyFirestoreMessage(it)
            }
        }
    }

    fun reviewFlashcard(card: FlashcardEntity, mastered: Boolean) {
        viewModelScope.launch {
            progressRepo.recordFlashcardReview(
                userId = currentUserId,
                cardId = card.id,
                subjectId = card.subjectId,
                mastered = mastered
            ).onFailure {
                _errorBanner.value = friendlyFirestoreMessage(it)
            }
        }
    }

    private fun unwrapFirestoreFlowError(tag: String, err: Throwable) {
        val fs = generateSequence(err) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fs == null && err is CancellationException) throw err
        val root = fs ?: err
        Log.w("VijetaVM", "Firestore stream error ($tag)", root)
        _errorBanner.value = friendlyFirestoreMessage(root)
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        explanationJob?.cancel()
    }
}
