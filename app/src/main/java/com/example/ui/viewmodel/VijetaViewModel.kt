package com.example.ui.viewmodel

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.TargetExamProfile
import com.example.core.Taxonomy
import com.example.core.ThemeMode
import com.example.core.UserPreferences
import com.example.core.friendlyFirestoreMessage
import com.example.data.local.ContentPackSyncRepository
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
    val mcqs: List<McqEntity>,
    val positiveMarksPerQ: Double = 2.0,
    val negativeMarksPerQ: Double = 2.0 / 3.0
) {
    val totalQuestions: Int get() = mcqs.size
    val totalMarks: Int get() = kotlin.math.round(mcqs.size * positiveMarksPerQ).toInt()
    val totalMarksDisplay: String
        get() {
            val raw = mcqs.size * positiveMarksPerQ
            val rounded = kotlin.math.round(raw)
            return if (kotlin.math.abs(raw - rounded) < 0.01) "${rounded.toInt()}" else "%.1f".format(raw)
        }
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

sealed class PackSyncUiState {
    object Idle : PackSyncUiState()
    object Syncing : PackSyncUiState()
    data class Synced(val message: String) : PackSyncUiState()
    data class Error(val message: String) : PackSyncUiState()
}

class VijetaViewModel(
    private val contentRepo: ContentRepository,
    private val firestoreRepo: FirestoreRepository,
    private val prefs: UserPreferences,
    val currentUserId: String,
    private val progressRepo: UserProgressRepository = UserProgressRepository(contentRepo.database, firestoreRepo),
    private val packSyncRepo: ContentPackSyncRepository? = null,
    private val appContext: Context? = null
) : ViewModel() {

    val themeMode: StateFlow<ThemeMode> = prefs.themeMode.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        ThemeMode.SYSTEM
    )

    val targetExamProfile: StateFlow<TargetExamProfile> = prefs.targetExamProfile.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        TargetExamProfile.BALANCED_RAS_RSSB
    )

    val selectedExams: StateFlow<List<String>> = prefs.selectedExams.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        listOf("ras", "cet")
    )

    val dailyQuestionGoal: StateFlow<Int> = prefs.dailyQuestionGoal.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        25
    )

    val positiveMarks: StateFlow<Double> = prefs.positiveMarksPerQuestion.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        2.0
    )

    val negativeMarks: StateFlow<Double> = prefs.negativeMarksPerQuestion.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        2.0 / 3.0
    )

    val onboardingCompleted: StateFlow<Boolean> = prefs.onboardingCompleted.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        false
    )

    val remindersEnabled: StateFlow<Boolean> = prefs.remindersEnabled.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        false
    )

    val completedQuizzesCount: StateFlow<Int> = prefs.completedQuizzesCount.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        0
    )

    val quizzesSinceInterstitial: StateFlow<Int> = prefs.quizzesSinceInterstitial.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        0
    )

    val lastInterstitialEpochMs: StateFlow<Long> = prefs.lastInterstitialEpochMs.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        0L
    )

    private val _packSyncState = MutableStateFlow<PackSyncUiState>(PackSyncUiState.Idle)
    val packSyncState: StateFlow<PackSyncUiState> = _packSyncState.asStateFlow()

    private val _deviceSessionId = MutableStateFlow("")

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

    val todaySolvedCount: StateFlow<Int> = completedAttempts.map { list ->
        val cal = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val dayStartMs = cal.timeInMillis
        list.filter { attempt ->
            val ts = attempt.completedAt?.toDate()?.time ?: attempt.updatedAt?.toDate()?.time ?: 0L
            ts >= dayStartMs
        }.sumOf { (it.correctCount + it.incorrectCount).toInt() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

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

    val sessionConflictDetected: StateFlow<Boolean> = combine(
        userProfile,
        _deviceSessionId
    ) { profile, localId ->
        currentUserId != "offline_demo_user" &&
            localId.isNotBlank() &&
            profile != null &&
            profile.activeSessionId.isNotBlank() &&
            profile.activeSessionId != localId
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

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

    init {
        viewModelScope.launch {
            _isSeeding.value = true
            contentRepo.ensureSeeded()
            _isSeeding.value = false
            syncContentPacksInternal(showToastOnResult = false)
        }
        viewModelScope.launch {
            val sessionId = prefs.getOrCreateDeviceSessionId()
            _deviceSessionId.value = sessionId
            firestoreRepo.ensureUserProfile(activeSessionId = sessionId).onFailure {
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

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefs.setThemeMode(mode) }
    }

    fun setTargetExamProfile(profile: TargetExamProfile) {
        viewModelScope.launch { prefs.setTargetExamProfile(profile) }
    }

    fun setSelectedExams(examIds: List<String>) {
        viewModelScope.launch {
            prefs.setSelectedExams(examIds)
            firestoreRepo.updateUserSettingsOnCloud(targetExams = examIds)
        }
    }

    fun setDailyQuestionGoal(goal: Int) {
        viewModelScope.launch {
            prefs.setDailyQuestionGoal(goal)
            firestoreRepo.updateUserSettingsOnCloud(dailyGoal = goal)
        }
    }

    fun setMarkingScheme(positive: Double, negative: Double) {
        viewModelScope.launch {
            prefs.setMarkingScheme(positive, negative)
            firestoreRepo.updateUserSettingsOnCloud(positiveMarks = positive, negativeMarks = negative)
        }
    }

    fun setRemindersEnabled(enabled: Boolean) {
        viewModelScope.launch { prefs.setRemindersEnabled(enabled) }
    }

    fun completeOnboarding(selectedExams: List<String>, dailyGoal: Int, skipped: Boolean = false) {
        viewModelScope.launch {
            if (!skipped) {
                prefs.setSelectedExams(selectedExams)
                prefs.setDailyQuestionGoal(dailyGoal)
                firestoreRepo.updateUserSettingsOnCloud(targetExams = selectedExams, dailyGoal = dailyGoal)
            }
            prefs.setOnboardingCompleted(true)
        }
    }

    fun claimCurrentDeviceSession() {
        viewModelScope.launch {
            val sid = prefs.getOrCreateDeviceSessionId()
            _deviceSessionId.value = sid
            firestoreRepo.updateUserSettingsOnCloud(activeSessionId = sid)
                .onSuccess { _toastMessage.value = "यह डिवाइस सक्रिय सत्र के रूप में सेट किया गया।" }
                .onFailure { _errorBanner.value = friendlyFirestoreMessage(it) }
        }
    }

    fun deleteUserAccount(onSignedOut: () -> Unit) {
        viewModelScope.launch {
            val cloudRes = firestoreRepo.deleteUserAccountAndCloudData()
            if (cloudRes.isFailure) {
                _errorBanner.value = friendlyFirestoreMessage(
                    cloudRes.exceptionOrNull() ?: IllegalStateException("खाता हटाने में त्रुटि हुई। कृपया पुनः साइन-इन करके प्रयास करें।")
                )
                return@launch
            }
            progressRepo.clearUserProgressLocal(currentUserId)
            prefs.clearUserLocalPrefs()
            _toastMessage.value = "आपका खाता और सारा डेटा सफलतापूर्वक हटा दिया गया।"
            onSignedOut()
        }
    }

    fun persistLastInterstitialTimestamp(epochMs: Long) {
        viewModelScope.launch { prefs.recordInterstitialShownForAdCap(epochMs) }
    }

    fun retryPackSync() {
        viewModelScope.launch { syncContentPacksInternal(showToastOnResult = true) }
    }

    private suspend fun syncContentPacksInternal(
        targetSubjects: Set<String>? = null,
        showToastOnResult: Boolean
    ) {
        val syncRepo = packSyncRepo ?: return
        if (appContext != null && !isNetworkConnected(appContext)) {
            _packSyncState.value = PackSyncUiState.Error("ऑफ़लाइन मोड — इंटरनेट से जुड़कर सामग्री पैक सिंक करें।")
            if (showToastOnResult) {
                _toastMessage.value = "इंटरनेट उपलब्ध नहीं है। ऑनलाइन आकर पुनः प्रयास करें।"
            }
            return
        }
        _packSyncState.value = PackSyncUiState.Syncing
        firestoreRepo.syncPublishedContentDelta(sinceUpdatedAt = null).onSuccess { items ->
            if (items.isNotEmpty()) {
                val stats = contentRepo.syncApprovedPublishedContent(items)
                val msg = "${stats.mcqsUpserted} प्रश्न, ${stats.notesUpserted} नोट्स, ${stats.flashcardsUpserted} कार्ड्स सिंक हुए।"
                _packSyncState.value = PackSyncUiState.Synced(msg)
                if (showToastOnResult) _toastMessage.value = msg
            } else {
                val msg = "सामग्री अद्यतन है"
                _packSyncState.value = PackSyncUiState.Synced(msg)
                if (showToastOnResult) _toastMessage.value = msg
            }
        }.onFailure { err ->
            val msg = err.localizedMessage ?: "सामग्री सिंक नहीं हो सकी।"
            _packSyncState.value = PackSyncUiState.Error(msg)
            if (showToastOnResult) _toastMessage.value = msg
        }
    }

    private fun isNetworkConnected(context: Context): Boolean {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return true
            val net = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(net) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(true)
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
        setIndex: Int
    ) {
        viewModelScope.launch {
            val mcqs = contentRepo.getMcqSet(subjectId, topicHi, setIndex, setSize = 25, aiOnly = false)
            if (mcqs.isEmpty()) {
                _toastMessage.value = "इस सेट में अभी प्रश्न उपलब्ध नहीं हैं।"
                return@launch
            }
            _quizIntro.value = QuizIntroUiState(
                subjectId = subjectId,
                topicHi = topicHi,
                setIndex = setIndex,
                mode = "SET",
                mcqs = mcqs,
                positiveMarksPerQ = positiveMarks.value,
                negativeMarksPerQ = negativeMarks.value
            )
        }
    }

    fun startAllTopicsMixQuiz(subjectId: String) {
        viewModelScope.launch {
            val mcqs = contentRepo.getRandomMixMcqs(subjectId, limit = 25, aiOnly = false)
            if (mcqs.isEmpty()) {
                _toastMessage.value = "इस विषय में पर्याप्त प्रश्न उपलब्ध नहीं हैं।"
                return@launch
            }
            _quizIntro.value = QuizIntroUiState(
                subjectId = subjectId,
                topicHi = "सभी विषय मिश्रित अभ्यास",
                setIndex = 0,
                mode = "MIX",
                mcqs = mcqs,
                positiveMarksPerQ = positiveMarks.value,
                negativeMarksPerQ = negativeMarks.value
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
                mcqs = mcqs,
                positiveMarksPerQ = positiveMarks.value,
                negativeMarksPerQ = negativeMarks.value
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
                mcqs = ordered,
                positiveMarksPerQ = positiveMarks.value,
                negativeMarksPerQ = negativeMarks.value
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
                mcqs = mcqs,
                positiveMarksPerQ = positiveMarks.value,
                negativeMarksPerQ = negativeMarks.value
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
        val duration = mcqs.size * 60 // 60 sec per question
        val res = progressRepo.startQuizAttempt(
            userId = currentUserId,
            subjectId = subjectId,
            topicHi = topicHi,
            setIndex = setIndex,
            mode = mode,
            questionIds = mcqs.map { it.id },
            durationSeconds = duration,
            positiveMarksPerQ = positiveMarks.value,
            negativeMarksPerQ = negativeMarks.value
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

    fun toggleQuizLanguage(@Suppress("UNUSED_PARAMETER") targetMcqId: String? = null) {
        _activeQuiz.update { state ->
            state?.copy(isEnglishMode = !state.isEnglishMode)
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
            val nextAnswers = if (optionIndex < 0) {
                state.answers - mcqId
            } else {
                state.answers + (mcqId to optionIndex)
            }
            state.copy(
                answers = nextAnswers,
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
                prefs.recordCompletedQuizForAdCap()
                _activeQuiz.update { cur ->
                    cur?.copy(isSubmitting = false, completedAttempt = completed)
                }
                _postQuizCompletedQuestions.emit(completed.questionIds.size)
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
    }
}
