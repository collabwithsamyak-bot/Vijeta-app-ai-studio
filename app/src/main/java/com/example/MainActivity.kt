package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.AdsManager
import com.example.core.ThemeMode
import com.example.core.UserPreferences
import com.example.core.configureAppCheck
import com.example.core.ensureFirebaseInitialized
import com.example.core.findActivity
import com.example.data.ai.AiExamBrainRepository
import com.example.data.local.ContentPackSyncRepository
import com.example.data.local.ContentRepository
import com.example.data.local.VijetaDatabase
import com.example.data.remote.FirestoreRepository
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.attemptAutoSignIn
import com.example.ui.auth.signOut
import com.example.ui.components.AdaptiveBannerAd
import com.example.ui.screens.AdminScreen
import com.example.ui.screens.FlashcardScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.NotesScreen
import com.example.ui.screens.PostLoginOnboardingDialog
import com.example.ui.screens.PracticeScreen
import com.example.ui.screens.QuizAndResultHost
import com.example.ui.screens.QuizIntroScreen
import com.example.ui.screens.SessionConflictDialog
import com.example.ui.screens.SettingsSheetDialog
import com.example.ui.theme.VijetaError
import com.example.ui.theme.VijetaErrorContainer
import com.example.ui.theme.VijetaTheme
import com.example.ui.viewmodel.AdminViewModel
import com.example.ui.viewmodel.VijetaViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch

enum class MainTab(
    val route: String,
    val labelHi: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("home", "होम", Icons.Filled.Home, Icons.Outlined.Home),
    PRACTICE("practice", "अभ्यास", Icons.Filled.Quiz, Icons.Outlined.Quiz),
    NOTES("notes", "नोट्स", Icons.Filled.MenuBook, Icons.Outlined.MenuBook),
    CARDS("cards", "कार्ड्स", Icons.Filled.Style, Icons.Outlined.Style)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        val appCtx = applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            AdsManager.initialize(appCtx)
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.parseColor("#111418")),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.parseColor("#1C1F24"))
        )
        setContent {
            val prefs = remember { UserPreferences(appCtx) }
            val themeMode by prefs.themeMode.collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
            val systemDark = isSystemInDarkTheme()
            val isDarkTheme = when (themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
            }
            LaunchedEffect(isDarkTheme) {
                if (isDarkTheme) {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.dark(android.graphics.Color.parseColor("#111418")),
                        navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.parseColor("#1C1F24"))
                    )
                } else {
                    val lightTop = android.graphics.Color.parseColor("#F8FAFC")
                    val lightBottom = android.graphics.Color.parseColor("#FFFFFF")
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.light(lightTop, lightTop),
                        navigationBarStyle = SystemBarStyle.light(lightBottom, lightBottom)
                    )
                }
            }
            VijetaTheme(darkTheme = isDarkTheme) {
                VijetaRoot()
            }
        }
    }
}

private fun authStateFlow(context: android.content.Context): Flow<FirebaseUser?> = callbackFlow {
    if (!ensureFirebaseInitialized(context)) {
        trySend(null)
        awaitClose { }
        return@callbackFlow
    }
    val auth = try {
        Firebase.auth
    } catch (_: Exception) {
        trySend(null)
        awaitClose { }
        return@callbackFlow
    }
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser)
    }
    auth.addAuthStateListener(listener)
    trySend(auth.currentUser)
    awaitClose { auth.removeAuthStateListener(listener) }
}

@Composable
fun VijetaRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isFirebaseReady = remember(context) { ensureFirebaseInitialized(context) }

    if (!isFirebaseReady) {
        key("offline_demo_user") {
            AuthenticatedVijetaShell(
                uid = "offline_demo_user",
                isOfflineDemo = true,
                onSignOutRequested = {}
            )
        }
        return
    }

    val credentialManager = remember { CredentialManager.create(context) }
    val initialUser = remember {
        try {
            Firebase.auth.currentUser
        } catch (_: Exception) {
            null
        }
    }
    val currentUser by remember { authStateFlow(context) }
        .collectAsStateWithLifecycle(initialValue = initialUser)
    var isCheckingAutoSignIn by remember { mutableStateOf(initialUser == null) }

    LaunchedEffect(Unit) {
        val signedIn = try {
            Firebase.auth.currentUser != null
        } catch (_: Exception) {
            false
        }
        if (!signedIn) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = { isCheckingAutoSignIn = false },
                onUnauthenticated = { isCheckingAutoSignIn = false },
                scope = scope
            )
        } else {
            isCheckingAutoSignIn = false
        }
    }

    if (currentUser == null) {
        if (isCheckingAutoSignIn) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(12.dp))
                    Text("विजेता लोड हो रहा है...", style = MaterialTheme.typography.bodyMedium)
                }
            }
        } else {
            AuthScreen(onAuthSuccess = { isCheckingAutoSignIn = false })
        }
        return
    }

    val uid = currentUser!!.uid
    key(uid) {
        AuthenticatedVijetaShell(
            uid = uid,
            isOfflineDemo = false,
            onSignOutRequested = {
                signOut(credentialManager = credentialManager, scope = scope)
            }
        )
    }
}

@Composable
private fun AuthenticatedVijetaShell(
    uid: String,
    isOfflineDemo: Boolean = false,
    onSignOutRequested: () -> Unit
) {
    val context = LocalContext.current

    val vijetaViewModel: VijetaViewModel = viewModel(
        key = "vijeta_$uid",
        factory = viewModelFactory {
            initializer {
                val appCtx = context.applicationContext
                val db = VijetaDatabase.getInstance(appCtx)
                VijetaViewModel(
                    contentRepo = ContentRepository(appCtx, db),
                    firestoreRepo = FirestoreRepository(appCtx),
                    prefs = UserPreferences(appCtx),
                    currentUserId = uid,
                    packSyncRepo = ContentPackSyncRepository(appCtx, db),
                    appContext = appCtx
                )
            }
        }
    )

    val isSeeding by vijetaViewModel.isSeeding.collectAsStateWithLifecycle()
    val isAdmin by vijetaViewModel.isAdmin.collectAsStateWithLifecycle()
    val userProfile by vijetaViewModel.userProfile.collectAsStateWithLifecycle()
    val subjectInventories by vijetaViewModel.subjectInventories.collectAsStateWithLifecycle()
    val unfinishedAttempt by vijetaViewModel.activeUnfinishedAttempt.collectAsStateWithLifecycle()
    val completedAttempts by vijetaViewModel.completedAttempts.collectAsStateWithLifecycle()
    val mistakes by vijetaViewModel.mistakes.collectAsStateWithLifecycle()
    val bookmarks by vijetaViewModel.bookmarks.collectAsStateWithLifecycle()
    val subjectAnalytics by vijetaViewModel.subjectAnalytics.collectAsStateWithLifecycle()
    val topicAnalytics by vijetaViewModel.topicAnalytics.collectAsStateWithLifecycle()
    val revisionProgress by vijetaViewModel.revisionProgress.collectAsStateWithLifecycle()
    val quizIntro by vijetaViewModel.quizIntro.collectAsStateWithLifecycle()
    val activeQuiz by vijetaViewModel.activeQuiz.collectAsStateWithLifecycle()
    val toastMessage by vijetaViewModel.toastMessage.collectAsStateWithLifecycle()
    val errorBanner by vijetaViewModel.errorBanner.collectAsStateWithLifecycle()
    val themeMode by vijetaViewModel.themeMode.collectAsStateWithLifecycle()
    val targetExamProfile by vijetaViewModel.targetExamProfile.collectAsStateWithLifecycle()
    val selectedExams by vijetaViewModel.selectedExams.collectAsStateWithLifecycle()
    val dailyQuestionGoal by vijetaViewModel.dailyQuestionGoal.collectAsStateWithLifecycle()
    val todaySolvedCount by vijetaViewModel.todaySolvedCount.collectAsStateWithLifecycle()
    val positiveMarks by vijetaViewModel.positiveMarks.collectAsStateWithLifecycle()
    val negativeMarks by vijetaViewModel.negativeMarks.collectAsStateWithLifecycle()
    val onboardingCompleted by vijetaViewModel.onboardingCompleted.collectAsStateWithLifecycle()
    val remindersEnabled by vijetaViewModel.remindersEnabled.collectAsStateWithLifecycle()
    val packSyncState by vijetaViewModel.packSyncState.collectAsStateWithLifecycle()
    val sessionConflictDetected by vijetaViewModel.sessionConflictDetected.collectAsStateWithLifecycle()
    val completedQuizzesCount by vijetaViewModel.completedQuizzesCount.collectAsStateWithLifecycle()
    val quizzesSinceInterstitial by vijetaViewModel.quizzesSinceInterstitial.collectAsStateWithLifecycle()
    val lastInterstitialEpochMs by vijetaViewModel.lastInterstitialEpochMs.collectAsStateWithLifecycle()

    var selectedTab by rememberSaveable { mutableStateOf(MainTab.HOME) }
    var practiceInitialSubjectId by rememberSaveable { mutableStateOf<String?>(null) }
    var practiceInitialTopicHi by rememberSaveable { mutableStateOf<String?>(null) }
    var notesInitialSubjectId by rememberSaveable { mutableStateOf<String?>(null) }
    var notesInitialTopicHi by rememberSaveable { mutableStateOf<String?>(null) }
    var showAdmin by rememberSaveable { mutableStateOf(false) }
    var showSettingsDialog by rememberSaveable { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(toastMessage) {
        toastMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            vijetaViewModel.clearToast()
        }
    }

    LaunchedEffect(Unit) {
        vijetaViewModel.postQuizCompletedQuestions.collect { questionCount ->
            context.findActivity()?.let { activity ->
                AdsManager.maybeShowPostQuizInterstitial(
                    activity = activity,
                    questionCount = questionCount,
                    totalCompletedQuizzes = completedQuizzesCount,
                    quizzesSinceLastInterstitial = quizzesSinceInterstitial,
                    persistedLastShownMs = lastInterstitialEpochMs,
                    isAdFree = false,
                    onPersistLastShown = { ts -> vijetaViewModel.persistLastInterstitialTimestamp(ts) }
                )
            }
        }
    }

    // Only instantiate AdminViewModel when authenticated user is verified admin and opens Admin Dashboard
    if (isAdmin && showAdmin) {
        val adminViewModel: AdminViewModel = viewModel(
            key = "admin_$uid",
            factory = viewModelFactory {
                initializer {
                    val appCtx = context.applicationContext
                    val db = VijetaDatabase.getInstance(appCtx)
                    AdminViewModel(
                        contentRepo = ContentRepository(appCtx, db),
                        firestoreRepo = FirestoreRepository(appCtx),
                        aiRepo = AiExamBrainRepository(),
                        aiJobStagingStore = com.example.data.ai.AiJobStagingStore(
                            java.io.File(appCtx.filesDir, "ai_job_staging")
                        ),
                        currentUserId = uid
                    )
                }
            }
        )
        val adminToast by adminViewModel.adminToast.collectAsStateWithLifecycle()
        LaunchedEffect(adminToast) {
            adminToast?.let { msg ->
                snackbarHostState.showSnackbar(msg)
                adminViewModel.clearToast()
            }
        }
        Box(modifier = Modifier.fillMaxSize()) {
            AdminScreen(
                adminViewModel = adminViewModel,
                onBack = { showAdmin = false }
            )
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(16.dp)
            )
        }
        return
    }

    // Active Quiz or Result Full-Screen Overlay (zero banner ads)
    if (activeQuiz != null) {
        Box(modifier = Modifier.fillMaxSize()) {
            QuizAndResultHost(
                quizState = activeQuiz!!,
                bookmarks = bookmarks,
                onSelectAnswer = { id, opt -> vijetaViewModel.selectAnswer(id, opt) },
                onToggleMark = { id -> vijetaViewModel.toggleMarkForReview(id) },
                onGoToQuestion = { idx -> vijetaViewModel.goToQuestion(idx) },
                onSaveAndNext = { vijetaViewModel.saveAndNext() },
                onSubmitQuiz = { vijetaViewModel.submitActiveQuiz() },
                onToggleLanguage = { targetId -> vijetaViewModel.toggleQuizLanguage(targetId) },
                onReportQuestion = { mcq, reason, details ->
                    vijetaViewModel.reportQuestion(mcq, reason, details)
                },
                onToggleBookmark = { type, id, sid, topic, preview ->
                    vijetaViewModel.toggleBookmark(type, id, sid, topic, preview)
                },
                onOpenRelatedNotes = { sid, topic ->
                    notesInitialSubjectId = sid
                    notesInitialTopicHi = topic
                    vijetaViewModel.closeQuizSession()
                    selectedTab = MainTab.NOTES
                },
                onExit = { vijetaViewModel.closeQuizSession() }
            )
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(16.dp)
            )
        }
        return
    }

    // Pre-Test Intro Screen Overlay (zero banner ads)
    if (quizIntro != null) {
        Box(modifier = Modifier.fillMaxSize()) {
            QuizIntroScreen(
                introState = quizIntro!!,
                onStartQuiz = { vijetaViewModel.confirmStartIntroQuiz() },
                onBack = { vijetaViewModel.dismissQuizIntro() }
            )
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(16.dp)
            )
        }
        return
    }

    val showHomeOrPracticeBanner = selectedTab == MainTab.HOME || selectedTab == MainTab.PRACTICE

    BackHandler(enabled = selectedTab != MainTab.HOME) {
        selectedTab = MainTab.HOME
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!isWideScreen) {
                    Column {
                        if (showHomeOrPracticeBanner) {
                            AdaptiveBannerAd(isAdFree = false)
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                            ) {
                                MainTab.entries.forEach { tab ->
                                    val selected = selectedTab == tab
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = {
                                            if (tab == MainTab.PRACTICE && selectedTab != MainTab.PRACTICE) {
                                                practiceInitialTopicHi = null
                                            }
                                            if (tab == MainTab.NOTES && selectedTab != MainTab.NOTES) {
                                                notesInitialTopicHi = null
                                            }
                                            selectedTab = tab
                                        },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.labelHi
                                            )
                                        },
                                        label = { Text(tab.labelHi, maxLines = 1) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = MaterialTheme.colorScheme.primary,
                                            selectedTextColor = MaterialTheme.colorScheme.primary,
                                            indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                        ),
                                        modifier = Modifier.testTag("nav_tab_${tab.route}")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isWideScreen) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxHeight()
                            .statusBarsPadding()
                    ) {
                        MainTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    if (tab == MainTab.PRACTICE && selectedTab != MainTab.PRACTICE) {
                                        practiceInitialTopicHi = null
                                    }
                                    if (tab == MainTab.NOTES && selectedTab != MainTab.NOTES) {
                                        notesInitialTopicHi = null
                                    }
                                    selectedTab = tab
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.labelHi
                                    )
                                },
                                label = { Text(tab.labelHi) },
                                modifier = Modifier.testTag("rail_tab_${tab.route}")
                            )
                        }
                        if (isAdmin) {
                            Spacer(Modifier.weight(1f))
                            NavigationRailItem(
                                selected = false,
                                onClick = { showAdmin = true },
                                icon = {
                                    Icon(Icons.Filled.AdminPanelSettings, contentDescription = "एडमिन")
                                },
                                label = { Text("एडमिन") },
                                modifier = Modifier.testTag("rail_tab_admin")
                            )
                        }
                    }
                    VerticalDivider(color = MaterialTheme.colorScheme.outline)
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .statusBarsPadding(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (isOfflineDemo) {
                        var dismissOfflineBanner by rememberSaveable { mutableStateOf(false) }
                        if (!dismissOfflineBanner) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp)
                                    .testTag("offline_demo_banner")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "ऑफ़लाइन मोड • सभी अभ्यास सेट व कार्ड्स सक्रिय",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = { dismissOfflineBanner = true },
                                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                    ) {
                                        Text("ठीक", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }

                    if (isSeeding) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                                Text(
                                    text = "राजस्थान GK डेटाबेस प्रारंभ किया जा रहा है...",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Spacer(Modifier.height(4.dp))
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(3.dp))
                            }
                        }
                    }

                    if (errorBanner != null) {
                        Surface(
                            color = VijetaErrorContainer,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = errorBanner!!,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = VijetaError,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { vijetaViewModel.clearError() }) {
                                    Text("ठीक")
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .widthIn(max = 860.dp)
                            .fillMaxWidth()
                    ) {
                        when (selectedTab) {
                            MainTab.HOME -> HomeScreen(
                                userProfile = userProfile,
                                isAdmin = isAdmin,
                                subjectInventories = subjectInventories,
                                unfinishedAttempt = unfinishedAttempt,
                                completedAttempts = completedAttempts,
                                mistakes = mistakes,
                                subjectAnalytics = subjectAnalytics,
                                topicAnalytics = topicAnalytics,
                                revisionProgress = revisionProgress,
                                todaySolvedCount = todaySolvedCount,
                                dailyQuestionGoal = dailyQuestionGoal,
                                positiveMarks = positiveMarks,
                                negativeMarks = negativeMarks,
                                packSyncState = packSyncState,
                                onRetryPackSync = { vijetaViewModel.retryPackSync() },
                                onResumeAttempt = { attempt -> vijetaViewModel.resumeLastQuiz(attempt) },
                                onStartMistakeRevision = { filter -> vijetaViewModel.startMistakeRevisionQuiz(filter) },
                                onSubjectClick = { subjectId ->
                                    practiceInitialSubjectId = subjectId
                                    practiceInitialTopicHi = null
                                    selectedTab = MainTab.PRACTICE
                                },
                                onQuickActionDaily = {
                                    practiceInitialSubjectId = "itihas"
                                    practiceInitialTopicHi = null
                                    selectedTab = MainTab.PRACTICE
                                },
                                onQuickActionNotes = {
                                    notesInitialSubjectId = "itihas"
                                    notesInitialTopicHi = null
                                    selectedTab = MainTab.NOTES
                                },
                                onQuickActionFlashcards = {
                                    selectedTab = MainTab.CARDS
                                },
                                onSearchTopics = { q -> vijetaViewModel.searchPracticeTopics(q) },
                                onSearchMcqs = { q -> vijetaViewModel.searchPracticeMcqs(q) },
                                onOpenTopicFromSearch = { sid, topicHi ->
                                    practiceInitialSubjectId = sid
                                    practiceInitialTopicHi = topicHi
                                    selectedTab = MainTab.PRACTICE
                                },
                                onPracticeMcqFromSearch = { mcq ->
                                    vijetaViewModel.startSearchQuestionPractice(mcq)
                                },
                                onOpenAttemptResult = { attempt -> vijetaViewModel.openCompletedResult(attempt) },
                                onOpenAdmin = { showAdmin = true },
                                onOpenSettings = { showSettingsDialog = true },
                                onSignOut = onSignOutRequested,
                                targetExamProfile = targetExamProfile,
                                onStartFullMock = { qCount -> vijetaViewModel.startWeightedFullMockQuiz(qCount) }
                            )
                            MainTab.PRACTICE -> PracticeScreen(
                                viewModel = vijetaViewModel,
                                initialSubjectId = practiceInitialSubjectId,
                                initialTopicHi = practiceInitialTopicHi,
                                onStartFullMock = { qCount -> vijetaViewModel.startWeightedFullMockQuiz(qCount) }
                            )
                            MainTab.NOTES -> NotesScreen(
                                viewModel = vijetaViewModel,
                                initialSubjectId = notesInitialSubjectId,
                                initialTopicHi = notesInitialTopicHi,
                                onPracticeSubjectTopic = { sid, topic ->
                                    practiceInitialSubjectId = sid
                                    practiceInitialTopicHi = topic
                                    selectedTab = MainTab.PRACTICE
                                },
                                onOpenFlashcards = {
                                    selectedTab = MainTab.CARDS
                                }
                            )
                            MainTab.CARDS -> FlashcardScreen(viewModel = vijetaViewModel)
                        }
                    }

                    if (isWideScreen && showHomeOrPracticeBanner) {
                        AdaptiveBannerAd(isAdFree = false)
                    }
                }
            }
        }
    }

    if (!isOfflineDemo && !onboardingCompleted) {
        PostLoginOnboardingDialog(
            initialExams = selectedExams,
            initialGoal = dailyQuestionGoal,
            initialProfile = targetExamProfile,
            onComplete = { exams, goal, profile ->
                vijetaViewModel.setTargetExamProfile(profile)
                vijetaViewModel.completeOnboarding(exams, goal)
            },
            onSkip = {
                vijetaViewModel.completeOnboarding(selectedExams, dailyQuestionGoal)
            }
        )
    }

    if (sessionConflictDetected) {
        SessionConflictDialog(
            onClaimDevice = { vijetaViewModel.claimCurrentDeviceSession() },
            onSignOut = onSignOutRequested
        )
    }

    if (showSettingsDialog) {
        SettingsSheetDialog(
            themeMode = themeMode,
            targetExamProfile = targetExamProfile,
            selectedExams = selectedExams,
            dailyQuestionGoal = dailyQuestionGoal,
            positiveMarks = positiveMarks,
            negativeMarks = negativeMarks,
            remindersEnabled = remindersEnabled,
            onSelectThemeMode = { vijetaViewModel.setThemeMode(it) },
            onSelectTargetExam = { vijetaViewModel.setTargetExamProfile(it) },
            onUpdateSelectedExams = { vijetaViewModel.setSelectedExams(it) },
            onSelectDailyGoal = { vijetaViewModel.setDailyQuestionGoal(it) },
            onSetMarkingScheme = { pos, neg -> vijetaViewModel.setMarkingScheme(pos, neg) },
            onToggleReminders = { vijetaViewModel.setRemindersEnabled(it) },
            onSignOut = {
                showSettingsDialog = false
                onSignOutRequested()
            },
            onDeleteAccount = {
                showSettingsDialog = false
                vijetaViewModel.deleteUserAccount {
                    onSignOutRequested()
                }
            },
            onDismiss = { showSettingsDialog = false }
        )
    }
}
