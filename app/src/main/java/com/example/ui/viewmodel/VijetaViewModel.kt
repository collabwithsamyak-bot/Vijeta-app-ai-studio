package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.Taxonomy
import com.example.core.UserPreferences
import com.example.core.friendlyFirestoreMessage
import com.example.data.local.ContentRepository
import com.example.data.local.FlashcardEntity
import com.example.data.local.McqEntity
import com.example.data.local.NoteEntity
import com.example.data.local.SubjectInventory
import com.example.data.local.TopicCountRow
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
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
    SAVED("सहेजे गए")
}

enum class PracticeAttemptFilter(val labelHi: String) {
    ALL("सभी"),
    UNATTEMPTED("अप्रयासित"),
    ATTEMPTED("प्रयासित")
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
    val completedAttempt: QuizAttempt? = null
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

class VijetaViewModel(
    private val contentRepo: ContentRepository,
    private val firestoreRepo: FirestoreRepository,
    private val prefs: UserPreferences,
    val currentUserId: String
) : ViewModel() {

    private val _isSeeding = MutableStateFlow(true)
    val isSeeding: StateFlow<Boolean> = _isSeeding.asStateFlow()

    private val _isAdmin = MutableStateFlow(false)
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _errorBanner = MutableStateFlow<String?>(null)
    val errorBanner: StateFlow<String?> = _errorBanner.asStateFlow()

    val readerFontSizeSp: StateFlow<Float> = prefs.readerFontSizeSp.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        17f
    )

    val subjectInventories: StateFlow<List<SubjectInventory>> =
        contentRepo.observeSubjectInventories().stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            Taxonomy.SUBJECTS.map {
                SubjectInventory(it.id, it.titleHi, it.shortTitleHi, it.subtitleHi, 0, 0, 0)
            }
        )

    val userProfile: StateFlow<UserProfile?> = firestoreRepo.observeUserProfile(currentUserId)
        .catch { err ->
            unwrapFirestoreFlowError("userProfile", err)
            emit(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val quizHistory: StateFlow<List<QuizAttempt>> = firestoreRepo.observeQuizHistory(currentUserId)
        .catch { err ->
            unwrapFirestoreFlowError("quizHistory", err)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeUnfinishedAttempt: StateFlow<QuizAttempt?> = quizHistory.map { list ->
        list.firstOrNull { it.status == "IN_PROGRESS" && it.questionIds.isNotEmpty() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val completedAttempts: StateFlow<List<QuizAttempt>> = quizHistory.map { list ->
        list.filter { it.status == "COMPLETED" }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val mistakes: StateFlow<List<MistakeRecord>> = firestoreRepo.observeMistakes(currentUserId)
        .catch { err ->
            unwrapFirestoreFlowError("mistakes", err)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val bookmarks: StateFlow<List<BookmarkRecord>> = firestoreRepo.observeBookmarks(currentUserId)
        .catch { err ->
            unwrapFirestoreFlowError("bookmarks", err)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val flashcardReviews: StateFlow<Map<String, FlashcardReview>> =
        firestoreRepo.observeFlashcardReviews(currentUserId)
            .map { list -> list.associateBy { it.cardId } }
            .catch { err ->
                unwrapFirestoreFlowError("flashcardReviews", err)
                emit(emptyMap())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    // Analytics derived from real completed attempts & mistakes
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

    // Active Quiz Engine state
    private val _activeQuiz = MutableStateFlow<ActiveQuizUiState?>(null)
    val activeQuiz: StateFlow<ActiveQuizUiState?> = _activeQuiz.asStateFlow()
    private var timerJob: Job? = null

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
        }
        viewModelScope.launch {
            firestoreRepo.observeApprovedPublishedContent()
                .catch { err -> unwrapFirestoreFlowError("publishedContent", err) }
                .collect { items ->
                    contentRepo.syncApprovedPublishedContent(items)
                }
        }
    }

    fun clearToast() { _toastMessage.value = null }
    fun clearError() { _errorBanner.value = null }
    fun showToast(msg: String) { _toastMessage.value = msg }

    fun adjustReaderFontSize(deltaSp: Float) {
        viewModelScope.launch {
            val next = (readerFontSizeSp.value + deltaSp).coerceIn(13f, 26f)
            prefs.setReaderFontSizeSp(next)
        }
    }

    // Practice / Notes / Flashcards observations
    fun observeMcqTopics(subjectId: String, aiOnly: Boolean = false) =
        contentRepo.observeMcqTopics(subjectId, aiOnly = aiOnly)
    fun observeNoteTopics(subjectId: String) = contentRepo.observeNoteTopics(subjectId)
    fun observeNotes(subjectId: String, topicHi: String = "") = contentRepo.observeNotes(subjectId, topicHi)
    fun observeFlashcards(subjectId: String = "", topicHi: String = "") =
        contentRepo.observeFlashcards(subjectId, topicHi)

    suspend fun searchNotes(query: String): List<NoteEntity> = contentRepo.searchNotes(query)
    suspend fun getNoteById(id: String): NoteEntity? = contentRepo.getNotesByIds(listOf(id)).firstOrNull()

    // --- Quiz Engine ---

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
            launchQuizSession(subjectId, topicHi, setIndex, if (aiOnly) "AI_NEW" else "SET", mcqs)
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
            launchQuizSession(subjectId, label, 0, if (aiOnly) "AI_NEW" else "MIX", mcqs)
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
            launchQuizSession(mcqs.first().subjectId, filter.labelHi, 0, "MISTAKES", mcqs)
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
        val res = firestoreRepo.startQuizAttempt(
            subjectId = subjectId,
            topicHi = topicHi,
            setIndex = setIndex,
            mode = mode,
            questionIds = mcqs.map { it.id },
            durationSeconds = duration
        )
        res.onSuccess { attemptId ->
            val attempt = QuizAttempt(
                id = attemptId,
                userId = currentUserId,
                subjectId = subjectId,
                topicHi = topicHi,
                setIndex = setIndex.toLong(),
                mode = mode,
                questionIds = mcqs.map { it.id },
                durationSeconds = duration.toLong(),
                remainingSeconds = duration.toLong(),
                status = "IN_PROGRESS"
            )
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
        }.onFailure {
            _errorBanner.value = friendlyFirestoreMessage(it)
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
                _activeQuiz.update { it?.copy(remainingSeconds = nextSec) }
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
        firestoreRepo.saveQuizProgress(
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
            val res = firestoreRepo.submitQuizAttempt(
                attempt = state.attempt,
                mcqs = state.mcqs,
                answers = state.answers,
                markedIds = state.markedIds.toList(),
                remainingSeconds = state.remainingSeconds
            )
            res.onSuccess { completed ->
                // Immediate results — no interstitial ad!
                _activeQuiz.update {
                    it?.copy(isSubmitting = false, completedAttempt = completed)
                }
            }.onFailure { err ->
                _activeQuiz.update { it?.copy(isSubmitting = false) }
                _errorBanner.value = friendlyFirestoreMessage(err)
            }
        }
    }

    fun closeQuizSession() {
        viewModelScope.launch { persistCurrentQuizProgress() }
        timerJob?.cancel()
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
            firestoreRepo.toggleBookmark(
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
        val safeId = card.id.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
        val existing = flashcardReviews.value[safeId]
        viewModelScope.launch {
            firestoreRepo.recordFlashcardReview(
                cardId = card.id,
                subjectId = card.subjectId,
                mastered = mastered,
                existing = existing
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
    }
}
