package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.Taxonomy
import com.example.data.local.McqEntity
import com.example.data.remote.BookmarkRecord
import com.example.ui.theme.VijetaError
import com.example.ui.theme.VijetaErrorContainer
import com.example.ui.theme.VijetaSuccess
import com.example.ui.theme.VijetaSuccessContainer
import com.example.ui.theme.VijetaTertiary
import com.example.ui.theme.VijetaTertiaryContainer
import com.example.ui.viewmodel.ActiveQuizUiState
import com.example.ui.viewmodel.QuizIntroUiState
import com.example.ui.viewmodel.SolutionFilter

@Composable
fun QuizIntroScreen(
    introState: QuizIntroUiState,
    onStartQuiz: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("intro_back_button")) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "वापस",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                Text(
                    text = Taxonomy.getSubjectTitleHi(introState.subjectId),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier.navigationBarsPadding()
            ) {
                Box(modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp)) {
                    Button(
                        onClick = onStartQuiz,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("intro_start_quiz_button")
                    ) {
                        Text(
                            text = "Start Quiz",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Spacer(Modifier.height(4.dp))

            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier.size(76.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Quiz,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }

            val setSuffix = if (introState.mode == "SET" || introState.mode == "AI_NEW") {
                " • सेट ${introState.setIndex + 1}"
            } else ""

            Text(
                text = "${introState.topicHi}$setSuffix",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Text(
                    text = "Hindi • हिंदी",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }

            // 3-Column Summary Card: QUESTIONS | MARKS | TOTAL TIME
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth().testTag("intro_summary_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 18.dp, horizontal = 12.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IntroStatColumn("QUESTIONS", "${introState.totalQuestions}", Modifier.weight(1f))
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(36.dp)
                            .background(MaterialTheme.colorScheme.outline)
                    )
                    IntroStatColumn("MARKS", "${introState.totalMarks}", Modifier.weight(1f))
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(36.dp)
                            .background(MaterialTheme.colorScheme.outline)
                    )
                    IntroStatColumn("TOTAL TIME", "${introState.totalMinutes} Min", Modifier.weight(1f))
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "प्रत्येक सही उत्तर पर +1.0 अंक। कोई नकारात्मक अंकन (-0.0) नहीं। सबमिट करते ही तुरंत सभी प्रश्नों की विस्तृत व्याख्या देखें।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }
    }
}

@Composable
private fun IntroStatColumn(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuizAndResultHost(
    quizState: ActiveQuizUiState,
    bookmarks: List<BookmarkRecord>,
    onSelectAnswer: (String, Int) -> Unit,
    onToggleMark: (String) -> Unit,
    onGoToQuestion: (Int) -> Unit,
    onSaveAndNext: () -> Unit,
    onSubmitQuiz: () -> Unit,
    onToggleLanguage: () -> Unit = {},
    onReportQuestion: (mcq: McqEntity, reason: String, details: String) -> Unit = { _, _, _ -> },
    onToggleBookmark: (itemType: String, itemId: String, subjectId: String, topicHi: String, preview: String) -> Unit,
    onExit: () -> Unit
) {
    val completed = quizState.completedAttempt
    if (completed != null) {
        BackHandler { onExit() }
        QuizResultScreen(
            quizState = quizState,
            bookmarks = bookmarks,
            onToggleBookmark = onToggleBookmark,
            onDone = onExit
        )
        return
    }

    var showPalette by remember { mutableStateOf(false) }
    var showSubmitConfirm by remember { mutableStateOf(false) }
    var showExitConfirm by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }

    BackHandler { showExitConfirm = true }

    val mcq = quizState.mcqs.getOrNull(quizState.currentIndex) ?: return
    val selectedOption = quizState.answers[mcq.id]
    val isMarked = mcq.id in quizState.markedIds
    val isBookmarked = bookmarks.any { it.itemType == "MCQ" && it.itemId == mcq.id }

    val totalDurationSec = quizState.attempt.durationSeconds.toInt().coerceAtLeast(1)
    val timerFraction = (quizState.remainingSeconds.toFloat() / totalDurationSec.toFloat()).coerceIn(0f, 1f)
    val hrs = quizState.remainingSeconds / 3600
    val mins = (quizState.remainingSeconds % 3600) / 60
    val secs = quizState.remainingSeconds % 60
    val timerLabel = "%02d:%02d:%02d".format(hrs, mins, secs)

    val qElapsed = quizState.questionElapsedSeconds[mcq.id] ?: 0
    val qElapsedLabel = "%02d:%02d".format(qElapsed / 60, qElapsed % 60)

    val stripState = rememberLazyListState()
    LaunchedEffect(quizState.currentIndex) {
        stripState.animateScrollToItem((quizState.currentIndex - 2).coerceAtLeast(0))
    }

    val displayEnglish = quizState.isEnglishMode && mcq.hasEnglishContent()
    val displayQuestion = if (displayEnglish) mcq.questionEn else mcq.questionHi
    val displayOptions = if (displayEnglish) mcq.optionsEnList() else mcq.optionsList()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(onClick = { showExitConfirm = true }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "बाहर जाएं")
                        }
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(30.dp)) {
                            CircularProgressIndicator(
                                progress = { timerFraction },
                                modifier = Modifier.fillMaxSize(),
                                strokeWidth = 2.5.dp,
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceContainer
                            )
                            Icon(
                                imageVector = Icons.Filled.Timer,
                                contentDescription = "शेष समय",
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = timerLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                            Text(
                                text = quizState.attempt.topicHi,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (quizState.isEnglishMode) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(
                                1.dp,
                                if (quizState.isEnglishMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onToggleLanguage)
                                .testTag("quiz_lang_toggle")
                        ) {
                            Text(
                                text = "E|अ",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (quizState.isEnglishMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }

                        Button(
                            onClick = { showSubmitConfirm = true },
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("quiz_submit_button")
                        ) {
                            if (quizState.isSubmitting) {
                                CircularProgressIndicator(Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                            } else {
                                Text("SUBMIT", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                // Horizontal Scrollable Question Number Strip + Grid Palette Trigger
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LazyRow(
                        state = stripState,
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp)
                    ) {
                        itemsIndexed(quizState.mcqs) { idx, item ->
                            val isCurrent = idx == quizState.currentIndex
                            val isAns = quizState.answers[item.id] != null
                            val isMk = item.id in quizState.markedIds
                            val isVis = item.id in quizState.visitedIds || isCurrent
                            val chipBg = when {
                                isCurrent -> MaterialTheme.colorScheme.primary
                                isAns -> VijetaSuccessContainer
                                isMk -> VijetaTertiaryContainer
                                isVis -> VijetaErrorContainer
                                else -> MaterialTheme.colorScheme.surfaceContainer
                            }
                            val chipFg = when {
                                isCurrent -> Color.White
                                isAns -> VijetaSuccess
                                isMk -> VijetaTertiary
                                isVis -> VijetaError
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            Surface(
                                shape = CircleShape,
                                color = chipBg,
                                border = BorderStroke(
                                    1.dp,
                                    if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                ),
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .clickable { onGoToQuestion(idx) }
                                    .testTag("strip_q_${idx + 1}")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "${idx + 1}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                        color = chipFg
                                    )
                                }
                            }
                        }
                    }

                    IconButton(
                        onClick = { showPalette = true },
                        modifier = Modifier.testTag("quiz_palette_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.GridView,
                            contentDescription = "प्रश्न पैलेट",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            }
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.navigationBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { onGoToQuestion(quizState.currentIndex - 1) },
                        enabled = quizState.currentIndex > 0,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Previous", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                    }

                    OutlinedButton(
                        onClick = { onToggleMark(mcq.id) },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (isMarked) VijetaTertiaryContainer else Color.Transparent,
                            contentColor = if (isMarked) VijetaTertiary else MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier.weight(0.95f).height(48.dp)
                    ) {
                        Icon(Icons.Filled.Flag, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isMarked) "Marked" else "Mark", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                    }

                    Button(
                        onClick = {
                            if (quizState.currentIndex == quizState.mcqs.lastIndex) {
                                showSubmitConfirm = true
                            } else {
                                onSaveAndNext()
                            }
                        },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier.weight(1.1f).height(48.dp).testTag("quiz_save_next_button")
                    ) {
                        Text(
                            text = if (quizState.currentIndex == quizState.mcqs.lastIndex) "Submit" else "Next",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Meta Strip: Per-question timer +1.0 / -0.0 pills + Report + Bookmark
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        Text(
                            text = qElapsedLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = VijetaSuccessContainer
                    ) {
                        Text(
                            text = "+1.0",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = VijetaSuccess,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = VijetaErrorContainer
                    ) {
                        Text(
                            text = "-0.0",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = VijetaError,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                        )
                    }
                    if (mcq.isAiGenerated) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "AI",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { showReportDialog = true },
                        modifier = Modifier.testTag("quiz_report_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ReportProblem,
                            contentDescription = "प्रश्न रिपोर्ट करें",
                            tint = VijetaTertiary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            onToggleBookmark("MCQ", mcq.id, mcq.subjectId, mcq.topicHi, mcq.questionHi)
                        },
                        modifier = Modifier.testTag("quiz_bookmark_button")
                    ) {
                        Icon(
                            imageVector = if (isBookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                            contentDescription = "बुकमार्क",
                            tint = if (isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (quizState.isTranslatingQuestion) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                    Text("Translating to English...", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }

            // Question Card
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "${Taxonomy.getSubjectTitleHi(mcq.subjectId)} • ${mcq.topicHi}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Q${quizState.currentIndex + 1}. $displayQuestion",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // Roomy Dark-Bordered Option Cards numbered 1., 2., 3., 4.
            displayOptions.forEachIndexed { optIdx, optText ->
                val isSelected = selectedOption == optIdx
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelectAnswer(mcq.id, optIdx) }
                        .testTag("quiz_option_$optIdx")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.size(30.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "${optIdx + 1}.",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        Text(
                            text = optText,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }

    if (showReportDialog) {
        val reasons = listOf(
            "गलत उत्तर कुंजी",
            "प्रश्न अस्पष्ट / त्रुटिपूर्ण",
            "विकल्प में त्रुटि",
            "गलत विषय / टॉपिक"
        )
        var selectedReason by remember { mutableStateOf(reasons.first()) }
        var details by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showReportDialog = false },
            title = { Text("Report Question!") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "समस्या का कारण चुनें:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        reasons.forEach { r ->
                            FilterChip(
                                selected = selectedReason == r,
                                onClick = { selectedReason = r },
                                label = { Text(r, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = details,
                        onValueChange = { details = it },
                        label = { Text("अतिरिक्त विवरण (वैकल्पिक)") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("report_details_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showReportDialog = false
                        onReportQuestion(mcq, selectedReason, details)
                    },
                    modifier = Modifier.testTag("submit_report_button")
                ) {
                    Text("रिपोर्ट भेजें")
                }
            },
            dismissButton = {
                TextButton(onClick = { showReportDialog = false }) { Text("रद्द करें") }
            }
        )
    }

    if (showPalette) {
        AlertDialog(
            onDismissRequest = { showPalette = false },
            title = { Text("प्रश्न पैलेट (${quizState.answers.size}/${quizState.mcqs.size} उत्तरित)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        PaletteLegendDot(VijetaSuccessContainer, "उत्तरित")
                        PaletteLegendDot(VijetaTertiaryContainer, "समीक्षा")
                        PaletteLegendDot(MaterialTheme.colorScheme.primaryContainer, "उत्तरित व समीक्षा")
                        PaletteLegendDot(VijetaErrorContainer, "अनुत्तरित")
                        PaletteLegendDot(MaterialTheme.colorScheme.surfaceContainer, "अदेखा")
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(5),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.height(260.dp)
                    ) {
                        itemsIndexed(quizState.mcqs) { idx, item ->
                            val ans = quizState.answers[item.id] != null
                            val mk = item.id in quizState.markedIds
                            val visited = item.id in quizState.visitedIds || idx == quizState.currentIndex
                            val bg = when {
                                ans && mk -> MaterialTheme.colorScheme.primaryContainer
                                ans -> VijetaSuccessContainer
                                mk -> VijetaTertiaryContainer
                                visited -> VijetaErrorContainer
                                else -> MaterialTheme.colorScheme.surfaceContainer
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = bg,
                                border = if (idx == quizState.currentIndex) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        onGoToQuestion(idx)
                                        showPalette = false
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("${idx + 1}", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPalette = false }) { Text("बंद करें") }
            }
        )
    }

    if (showSubmitConfirm) {
        AlertDialog(
            onDismissRequest = { showSubmitConfirm = false },
            title = { Text("टेस्ट जमा करें?") },
            text = {
                Text("आपने ${quizState.mcqs.size} में से ${quizState.answers.size} प्रश्नों के उत्तर दिए हैं। क्या आप टेस्ट सबमिट करना चाहते हैं?")
            },
            confirmButton = {
                Button(onClick = {
                    showSubmitConfirm = false
                    onSubmitQuiz()
                }) {
                    Text("हाँ, जमा करें")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSubmitConfirm = false }) { Text("जारी रखें") }
            }
        )
    }

    if (showExitConfirm) {
        AlertDialog(
            onDismissRequest = { showExitConfirm = false },
            title = { Text("टेस्ट रोकें?") },
            text = { Text("आपकी वर्तमान प्रगति और शेष समय सुरक्षित रहेगा। आप होम स्क्रीन से इसे फिर से जारी रख सकते हैं।") },
            confirmButton = {
                Button(onClick = {
                    showExitConfirm = false
                    onExit()
                }) {
                    Text("बाहर जाएं")
                }
            },
            dismissButton = {
                TextButton(onClick = { showExitConfirm = false }) { Text("रुकें") }
            }
        )
    }
}

@Composable
private fun PaletteLegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .background(color, RoundedCornerShape(3.dp))
        )
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuizResultScreen(
    quizState: ActiveQuizUiState,
    bookmarks: List<BookmarkRecord>,
    onToggleBookmark: (itemType: String, itemId: String, subjectId: String, topicHi: String, preview: String) -> Unit,
    onDone: () -> Unit
) {
    val attempt = quizState.completedAttempt ?: quizState.attempt
    var filter by remember { mutableStateOf(SolutionFilter.ALL) }

    val total = quizState.mcqs.size
    val correct = attempt.correctCount.toInt()
    val incorrect = attempt.incorrectCount.toInt()
    val skipped = attempt.skippedCount.toInt()
    val answered = correct + incorrect
    val accPct = if (answered > 0) (correct * 100) / answered else 0
    val minsConsumed = attempt.timeConsumedSeconds / 60
    val secsConsumed = attempt.timeConsumedSeconds % 60

    val savedMcqIds = bookmarks.filter { it.itemType == "MCQ" }.map { it.itemId }.toSet()

    val filteredMcqs = remember(quizState.mcqs, quizState.answers, filter, savedMcqIds) {
        quizState.mcqs.filter { mcq ->
            val chosen = quizState.answers[mcq.id]
            when (filter) {
                SolutionFilter.ALL -> true
                SolutionFilter.WRONG -> chosen != null && chosen != mcq.correctIndex
                SolutionFilter.SAVED -> mcq.id in savedMcqIds
            }
        }
    }

    val weakTopics = remember(quizState.mcqs, quizState.answers) {
        quizState.mcqs.groupBy { it.topicHi }.mapNotNull { (topic, list) ->
            val wrongInTopic = list.count { m ->
                val ch = quizState.answers[m.id]
                ch != null && ch != m.correctIndex
            }
            if (wrongInTopic > 0) "$topic ($wrongInTopic गलत)" else null
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = VijetaSuccess)
                        Spacer(Modifier.width(8.dp))
                        Text("परीक्षा परिणाम", style = MaterialTheme.typography.titleLarge)
                    }
                    Button(onClick = onDone, shape = RoundedCornerShape(8.dp)) {
                        Text("होम पर जाएं")
                    }
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("results_lazy_column"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            ResultStatTile("स्कोर", "$correct / $total", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                            ResultStatTile("सटीकता", "$accPct%", VijetaSuccess, Modifier.weight(1f))
                            ResultStatTile("समय", "%02d:%02d".format(minsConsumed, secsConsumed), MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            ResultStatTile("कुल प्रश्न", "$total", MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
                            ResultStatTile("सही", "$correct", VijetaSuccess, Modifier.weight(1f))
                            ResultStatTile("गलत", "$incorrect", VijetaError, Modifier.weight(1f))
                            ResultStatTile("छोड़े", "$skipped", MaterialTheme.colorScheme.onSurfaceVariant, Modifier.weight(1f))
                        }
                        if (weakTopics.isNotEmpty()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                            Text(
                                text = "सुधार के क्षेत्र (कमजोर टॉपिक): ${weakTopics.joinToString(" • ")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = VijetaError
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "प्रश्नों की व्याख्या",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (quizState.isEnrichingExplanations) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            Text("व्याख्या तैयार...", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SolutionFilter.entries.forEach { sf ->
                        FilterChip(
                            selected = filter == sf,
                            onClick = { filter = sf },
                            label = { Text(sf.labelHi) },
                            modifier = Modifier.testTag("solution_filter_${sf.name}")
                        )
                    }
                }
            }

            if (filteredMcqs.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "इस फ़िल्टर में कोई प्रश्न नहीं है।",
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(24.dp)
                        )
                    }
                }
            } else {
                itemsIndexed(filteredMcqs, key = { _, m -> m.id }) { idx, mcq ->
                    val chosen = quizState.answers[mcq.id]
                    val isCorrect = chosen == mcq.correctIndex
                    val isSaved = mcq.id in savedMcqIds
                    val opts = mcq.optionsList()
                    val resolvedExplanation = if (Taxonomy.needsExplanationEnrichment(mcq.explanationHi)) {
                        val correctOpt = opts.getOrElse(mcq.correctIndex) { "" }
                        val cleanTopic = mcq.topicHi.replace(Regex("^\\d+\\.\\s*"), "").trim()
                        if (correctOpt.isNotBlank()) {
                            "सही उत्तर '$correctOpt' है। यह तथ्य ${Taxonomy.getSubjectTitleHi(mcq.subjectId)} (${cleanTopic}) के अंतर्गत मुख्य परीक्षा तथ्य है।"
                        } else {
                            mcq.explanationHi
                        }
                    } else {
                        mcq.explanationHi
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${Taxonomy.getSubjectTitleHi(mcq.subjectId)} • ${mcq.topicHi}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        onToggleBookmark("MCQ", mcq.id, mcq.subjectId, mcq.topicHi, mcq.questionHi)
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isSaved) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                                        contentDescription = "सहेजें",
                                        tint = if (isSaved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Text(
                                text = "${idx + 1}. ${mcq.questionHi}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            if (chosen != null) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (isCorrect) VijetaSuccessContainer else VijetaErrorContainer
                                ) {
                                    Text(
                                        text = "आपका उत्तर: ${opts.getOrElse(chosen) { "-" }}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isCorrect) VijetaSuccess else VijetaError,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            } else {
                                Text(
                                    text = "आपका उत्तर: छोड़ा गया",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = VijetaSuccessContainer
                            ) {
                                Text(
                                    text = "सही उत्तर: ${opts.getOrElse(mcq.correctIndex) { "-" }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = VijetaSuccess,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }

                            if (resolvedExplanation.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "व्याख्या: $resolvedExplanation",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultStatTile(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = color)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
