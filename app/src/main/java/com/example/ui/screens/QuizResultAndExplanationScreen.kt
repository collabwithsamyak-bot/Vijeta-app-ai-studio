package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.AdsManager
import com.example.core.ScorecardShareHelper
import com.example.core.Taxonomy
import com.example.core.findActivity
import com.example.data.local.McqEntity
import com.example.data.remote.BookmarkRecord
import com.example.ui.theme.VijetaError
import com.example.ui.theme.VijetaErrorContainer
import com.example.ui.theme.VijetaSuccess
import com.example.ui.theme.VijetaSuccessContainer
import com.example.ui.theme.VijetaTertiary
import com.example.ui.viewmodel.ActiveQuizUiState
import com.example.ui.viewmodel.AiTutorUiState
import com.example.ui.viewmodel.SolutionFilter

private enum class ResultHubTab(val labelHi: String) {
    ANALYSIS("विश्लेषण"),
    SOLUTIONS("व्याख्या")
}

internal data class SolutionBullet(
    val text: String,
    val subBullets: List<String> = emptyList()
)

internal data class StructuredSolution(
    val correctAnswerLead: String,
    val highlightedAnswer: String,
    val keyPoints: List<SolutionBullet>,
    val additionalInfo: List<SolutionBullet>
)

internal fun parseStructuredSolution(
    mcq: McqEntity,
    rawExplanation: String,
    correctOptionText: String,
    isEnglish: Boolean
): StructuredSolution {
    val cleanRaw = rawExplanation.trim()
    val lead = if (isEnglish) "The correct answer is" else "सही उत्तर"

    val keyHeaderRegex = Regex("^(?:मुख्य\\s*बिंदु|Key\\s*Points)\\s*[:：-]?\\s*$", RegexOption.IGNORE_CASE)
    val infoHeaderRegex = Regex("^(?:अतिरिक्त\\s*जानकारी|Additional\\s*Information|Extra\\s*Facts)\\s*[:：-]?\\s*$", RegexOption.IGNORE_CASE)

    val lines = cleanRaw
        .split('\n')
        .map { it.trim() }
        .filter { it.isNotBlank() }

    val hasExplicitSections = lines.any { keyHeaderRegex.matches(it) || infoHeaderRegex.matches(it) }
    val keyPoints = mutableListOf<SolutionBullet>()
    val additionalInfo = mutableListOf<SolutionBullet>()

    if (hasExplicitSections) {
        var inAdditional = false
        for (line in lines) {
            when {
                keyHeaderRegex.matches(line) -> inAdditional = false
                infoHeaderRegex.matches(line) -> inAdditional = true
                else -> {
                    val cleaned = line.trimStart('•', '◦', '-', '*', ' ').trim()
                    if (cleaned.isBlank()) continue
                    val target = if (inAdditional) additionalInfo else keyPoints
                    target.add(toSolutionBullet(cleaned))
                }
            }
        }
    } else {
        // Split prose explanation cleanly into structured Key Points & Additional Info bullets
        val rawSegments = cleanRaw
            .split('\n')
            .flatMap { line ->
                val stripped = line.trimStart('•', '◦', '-', '*', ' ').trim()
                if (stripped.contains("।")) {
                    stripped.split("।").map { it.trim() }.filter { it.isNotBlank() }.map { "$it।" }
                } else {
                    listOf(stripped)
                }
            }
            .filter { it.length >= 6 }

        if (rawSegments.isNotEmpty()) {
            val primaryCount = if (rawSegments.size >= 3) (rawSegments.size + 1) / 2 else rawSegments.size
            rawSegments.take(primaryCount).forEach { seg ->
                keyPoints.add(toSolutionBullet(seg))
            }
            rawSegments.drop(primaryCount).forEach { seg ->
                additionalInfo.add(toSolutionBullet(seg))
            }
        }
    }

    if (keyPoints.isEmpty() && correctOptionText.isNotBlank()) {
        val fallbackTopic = mcq.topicHi.replace(Regex("^\\d+\\.\\s*"), "").trim()
        keyPoints.add(
            SolutionBullet(
                text = if (isEnglish) {
                    "$correctOptionText is the verified answer for ${fallbackTopic.ifBlank { "this topic" }}."
                } else {
                    "'$correctOptionText' ${Taxonomy.getSubjectTitleHi(mcq.subjectId)} (${fallbackTopic.ifBlank { "मुख्य प्रकरण" }}) से संबंधित सही उत्तर है।"
                }
            )
        )
    }

    val cleanTopic = mcq.topicHi.replace(Regex("^\\d+\\.\\s*"), "").trim()
    if (additionalInfo.isEmpty()) {
        if (mcq.examSource.isNotBlank()) {
            additionalInfo.add(
                SolutionBullet(
                    text = if (isEnglish) {
                        "Exam Source: ${mcq.examSource}"
                    } else {
                        "परीक्षा स्रोत: ${mcq.examSource}"
                    }
                )
            )
        }
        if (cleanTopic.isNotBlank()) {
            additionalInfo.add(
                SolutionBullet(
                    text = if (isEnglish) {
                        "Subject & Topic: ${Taxonomy.getSubjectTitleHi(mcq.subjectId)} • $cleanTopic"
                    } else {
                        "विषय व प्रकरण: ${Taxonomy.getSubjectTitleHi(mcq.subjectId)} • $cleanTopic"
                    }
                )
            )
        }
    }

    return StructuredSolution(
        correctAnswerLead = lead,
        highlightedAnswer = correctOptionText.ifBlank { "विकल्प ${mcq.correctIndex + 1}" },
        keyPoints = keyPoints,
        additionalInfo = additionalInfo
    )
}

private fun toSolutionBullet(line: String): SolutionBullet {
    // Turn "Heading: part1; part2" into hierarchical bullet + sub-bullets when meaningful
    val colonIdx = line.indexOf(':')
    if (colonIdx in 4..42 && colonIdx < line.lastIndex - 8) {
        val head = line.substring(0, colonIdx).trim()
        val tail = line.substring(colonIdx + 1).trim()
        val parts = tail.split(';', '|').map { it.trim() }.filter { it.isNotBlank() }
        if (parts.size >= 2) {
            return SolutionBullet(text = head, subBullets = parts)
        }
        return SolutionBullet(text = head, subBullets = listOf(tail))
    }
    return SolutionBullet(text = line)
}

@Composable
fun QuizResultAndExplanationHost(
    quizState: ActiveQuizUiState,
    bookmarks: List<BookmarkRecord>,
    onToggleLanguage: (targetMcqId: String?) -> Unit,
    onEnsureEnglish: (mcqId: String) -> Unit,
    onReportQuestion: (mcq: McqEntity, reason: String, details: String) -> Unit,
    onToggleBookmark: (itemType: String, itemId: String, subjectId: String, topicHi: String, preview: String) -> Unit,
    aiTutorRemainingToday: Int = 3,
    aiTutorState: AiTutorUiState = AiTutorUiState.Idle,
    onAskAiTutor: (McqEntity, String) -> Unit = { _, _ -> },
    onUnlockRewardedAiTutor: () -> Unit = {},
    onOpenRelatedNotes: (String, String) -> Unit = { _, _ -> },
    onDone: () -> Unit
) {
    var activeTab by remember { mutableStateOf(ResultHubTab.ANALYSIS) }
    var activeFilter by remember { mutableStateOf(SolutionFilter.ALL) }
    var viewingQuestionIndex by remember { mutableStateOf<Int?>(null) }
    var reattemptMode by remember { mutableStateOf(false) }
    var showDrawerDialog by remember { mutableStateOf(false) }

    val attempt = quizState.completedAttempt ?: quizState.attempt
    val savedMcqIds = remember(bookmarks) {
        bookmarks.filter { it.itemType == "MCQ" }.map { it.itemId }.toSet()
    }

    val filteredIndices = remember(quizState.mcqs, quizState.answers, activeFilter, savedMcqIds) {
        quizState.mcqs.indices.filter { idx ->
            val mcq = quizState.mcqs[idx]
            val chosen = quizState.answers[mcq.id]
            when (activeFilter) {
                SolutionFilter.ALL -> true
                SolutionFilter.WRONG -> chosen != null && chosen != mcq.correctIndex
                SolutionFilter.CORRECT -> chosen != null && chosen == mcq.correctIndex
                SolutionFilter.UNATTEMPTED -> chosen == null
                SolutionFilter.SAVED -> mcq.id in savedMcqIds
            }
        }
    }

    if (viewingQuestionIndex != null) {
        val currentIdx = viewingQuestionIndex!!.coerceIn(0, quizState.mcqs.lastIndex.coerceAtLeast(0))
        BackHandler { viewingQuestionIndex = null }
        SolutionDetailScreen(
            quizState = quizState,
            currentIndex = currentIdx,
            filteredIndices = filteredIndices,
            activeFilter = activeFilter,
            savedMcqIds = savedMcqIds,
            reattemptMode = reattemptMode,
            onToggleReattemptMode = { reattemptMode = !reattemptMode },
            onSelectFilter = { nextFilter ->
                activeFilter = nextFilter
            },
            onSelectQuestionIndex = { nextIdx ->
                viewingQuestionIndex = nextIdx
                quizState.mcqs.getOrNull(nextIdx)?.let { onEnsureEnglish(it.id) }
            },
            onToggleLanguage = {
                val id = quizState.mcqs.getOrNull(currentIdx)?.id
                onToggleLanguage(id)
            },
            onReportQuestion = onReportQuestion,
            onToggleBookmark = onToggleBookmark,
            aiTutorRemainingToday = aiTutorRemainingToday,
            aiTutorState = aiTutorState,
            onAskAiTutor = onAskAiTutor,
            onUnlockRewardedAiTutor = onUnlockRewardedAiTutor,
            onOpenRelatedNotes = onOpenRelatedNotes,
            onOpenDrawer = { showDrawerDialog = true },
            onBack = { viewingQuestionIndex = null }
        )
    } else {
        BackHandler { onDone() }

        val total = quizState.mcqs.size
        val correct = attempt.correctCount.toInt()
        val incorrect = attempt.incorrectCount.toInt()
        val skipped = attempt.skippedCount.toInt()
        val answered = correct + incorrect
        val accPct = if (answered > 0) (correct * 100) / answered else 0
        val minsConsumed = attempt.timeConsumedSeconds / 60
        val secsConsumed = attempt.timeConsumedSeconds % 60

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
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .statusBarsPadding()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            IconButton(onClick = onDone, modifier = Modifier.testTag("results_back_button")) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "होम पर जाएं")
                            }
                            Text(
                                text = quizState.attempt.topicHi,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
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
                                    .clickable { onToggleLanguage(quizState.mcqs.firstOrNull()?.id) }
                                    .testTag("results_lang_toggle")
                            ) {
                                Text(
                                    text = "E|अ",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (quizState.isEnglishMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                )
                            }
                            IconButton(
                                onClick = { showDrawerDialog = true },
                                modifier = Modifier.testTag("results_drawer_button")
                            ) {
                                Icon(Icons.Filled.Menu, contentDescription = "सभी प्रश्न देखें")
                            }
                        }
                    }

                    TabRow(
                        selectedTabIndex = activeTab.ordinal,
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        indicator = { tabPositions ->
                            TabRowDefaults.SecondaryIndicator(
                                modifier = Modifier.tabIndicatorOffset(tabPositions[activeTab.ordinal]),
                                height = 2.5.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        },
                        divider = { HorizontalDivider(color = MaterialTheme.colorScheme.outline) }
                    ) {
                        ResultHubTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            Tab(
                                selected = selected,
                                onClick = { activeTab = tab },
                                text = {
                                    Text(
                                        text = tab.labelHi,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                modifier = Modifier.testTag("result_tab_${tab.name}")
                            )
                        }
                    }
                }
            }
        ) { padding ->
            if (activeTab == ResultHubTab.ANALYSIS) {
                AnalysisTabContent(
                    modifier = Modifier.padding(padding),
                    total = total,
                    correct = correct,
                    incorrect = incorrect,
                    skipped = skipped,
                    answered = answered,
                    accPct = accPct,
                    timeText = "%02d:%02d".format(minsConsumed, secsConsumed),
                    weakTopics = weakTopics,
                    isEnriching = quizState.isEnrichingExplanations,
                    subjectTitle = Taxonomy.getSubjectTitleHi(attempt.subjectId),
                    topicHi = attempt.topicHi,
                    onOpenSolutions = {
                        activeTab = ResultHubTab.SOLUTIONS
                        viewingQuestionIndex = 0
                    },
                    onDone = onDone
                )
            } else {
                SolutionsListTabContent(
                    modifier = Modifier.padding(padding),
                    quizState = quizState,
                    filteredIndices = filteredIndices,
                    activeFilter = activeFilter,
                    savedMcqIds = savedMcqIds,
                    onSelectFilter = { activeFilter = it },
                    onOpenSolutionAt = { idx ->
                        viewingQuestionIndex = idx
                        quizState.mcqs.getOrNull(idx)?.let { onEnsureEnglish(it.id) }
                    },
                    onToggleBookmark = onToggleBookmark
                )
            }
        }
    }

    if (showDrawerDialog) {
        QuestionPaletteDrawerDialog(
            mcqs = quizState.mcqs,
            answers = quizState.answers,
            markedIds = quizState.markedIds,
            visitedIds = quizState.visitedIds,
            currentIndex = viewingQuestionIndex ?: 0,
            isResultMode = true,
            onSelectQuestion = { idx ->
                showDrawerDialog = false
                activeTab = ResultHubTab.SOLUTIONS
                viewingQuestionIndex = idx
                quizState.mcqs.getOrNull(idx)?.let { onEnsureEnglish(it.id) }
            },
            onSubmit = null,
            onDismiss = { showDrawerDialog = false }
        )
    }
}

@Composable
private fun AnalysisTabContent(
    modifier: Modifier = Modifier,
    total: Int,
    correct: Int,
    incorrect: Int,
    skipped: Int,
    answered: Int,
    accPct: Int,
    timeText: String,
    weakTopics: List<String>,
    isEnriching: Boolean,
    subjectTitle: String = "राजस्थान GK",
    topicHi: String = "",
    onOpenSolutions: () -> Unit,
    onDone: () -> Unit
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("results_lazy_column"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "QUICK SUMMARY",
                    style = MaterialTheme.typography.labelLarge,
                    letterSpacing = 0.8.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold
                )
                if (isEnriching) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        Text("व्याख्या तैयार...", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        val positiveMarks = correct * 2.0
        val negativeDeduction = incorrect * (2.0 / 3.0)
        val netScore = (positiveMarks - negativeDeduction).coerceAtLeast(0.0)
        val maxScore = total * 2.0

        // Score Tile Card
        item {
            AnalysisMetricCard(
                icon = Icons.Filled.EmojiEvents,
                iconBg = Color(0xFF33264D),
                iconTint = Color(0xFFC084FC),
                label = "कुल प्राप्तांक (Net Score)",
                value = "%.2f / %.2f".format(netScore, maxScore)
            )
        }

        // Accuracy, Time, Attempted Stacked Card + Breakdown (+2 / -2/3 / 0)
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    AnalysisMetricRow(
                        icon = Icons.Filled.TrackChanges,
                        iconBg = Color(0xFF143635),
                        iconTint = Color(0xFF2DD4BF),
                        label = "सटीकता",
                        value = "$accPct%"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    AnalysisMetricRow(
                        icon = Icons.Filled.Timer,
                        iconBg = Color(0xFF1A2E4C),
                        iconTint = MaterialTheme.colorScheme.primary,
                        label = "समय",
                        value = timeText
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    AnalysisMetricRow(
                        icon = Icons.Filled.Quiz,
                        iconBg = Color(0xFF362912),
                        iconTint = VijetaTertiary,
                        label = "अंक विवरण (+2 / -2/3)",
                        value = "+%.2f / -%.2f".format(positiveMarks, negativeDeduction)
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        StatusDotCount(VijetaSuccess, "सही ($correct): +${"%.2f".format(positiveMarks)}")
                        StatusDotCount(VijetaError, "गलत ($incorrect): -${"%.2f".format(negativeDeduction)}")
                        StatusDotCount(MaterialTheme.colorScheme.onSurfaceVariant, "छोड़े ($skipped): 0")
                    }
                }
            }
        }

        if (weakTopics.isNotEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = VijetaErrorContainer,
                    border = BorderStroke(1.dp, VijetaError.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "सुधार के क्षेत्र (कमजोर टॉपिक): ${weakTopics.joinToString(" • ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = VijetaError,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        if (incorrect > 0) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, VijetaTertiary.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth().testTag("negative_marking_coach_card")
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.ReportProblem, contentDescription = null, tint = VijetaTertiary, modifier = Modifier.size(20.dp))
                            Text(
                                text = "RPSC नेगेटिव मार्किंग कोच सलाह",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = VijetaTertiary
                            )
                        }
                        Text(
                            text = "आपने $incorrect गलत उत्तर दिए जिससे -${"%.2f".format(negativeDeduction)} अंक कम हुए। यदि आप अनिश्चित प्रश्नों को छोड़ देते, तो आपका प्राप्तांक ${"%.2f".format(positiveMarks)} होता। RPSC RAS व RSSB में 50-50 संभावना वाले प्रश्नों को ही हल करने का प्रयास करें।",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item {
            val context = LocalContext.current
            OutlinedButton(
                onClick = {
                    ScorecardShareHelper.generateAndShareScorecard(
                        context = context,
                        subjectTitle = subjectTitle,
                        topicHi = topicHi,
                        netScore = netScore,
                        maxScore = maxScore,
                        correct = correct,
                        incorrect = incorrect,
                        skipped = skipped,
                        accuracyPct = accPct
                    )
                },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("share_scorecard_button")
            ) {
                Icon(Icons.Filled.EmojiEvents, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("स्कोरकार्ड साझा करें (Share Image)", fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDone,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(0.9f).height(48.dp)
                ) {
                    Text("होम पर जाएं", maxLines = 1, softWrap = false)
                }
                Button(
                    onClick = onOpenSolutions,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .weight(1.3f)
                        .height(48.dp)
                        .testTag("analysis_view_solutions_button")
                ) {
                    Text("व्याख्या देखें", fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun AnalysisMetricCard(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    label: String,
    value: String
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(modifier = Modifier.padding(14.dp)) {
            AnalysisMetricRow(icon, iconBg, iconTint, label, value)
        }
    }
}

@Composable
private fun AnalysisMetricRow(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = iconBg,
                modifier = Modifier.size(34.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(18.dp))
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun StatusDotCount(dotColor: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SolutionsListTabContent(
    modifier: Modifier = Modifier,
    quizState: ActiveQuizUiState,
    filteredIndices: List<Int>,
    activeFilter: SolutionFilter,
    savedMcqIds: Set<String>,
    onSelectFilter: (SolutionFilter) -> Unit,
    onOpenSolutionAt: (Int) -> Unit,
    onToggleBookmark: (itemType: String, itemId: String, subjectId: String, topicHi: String, preview: String) -> Unit
) {
    val filterCounts = remember(quizState.mcqs, quizState.answers, savedMcqIds) {
        mapOf(
            SolutionFilter.ALL to quizState.mcqs.size,
            SolutionFilter.WRONG to quizState.mcqs.count { m ->
                val ch = quizState.answers[m.id]
                ch != null && ch != m.correctIndex
            },
            SolutionFilter.CORRECT to quizState.mcqs.count { m ->
                quizState.answers[m.id] == m.correctIndex
            },
            SolutionFilter.UNATTEMPTED to quizState.mcqs.count { m ->
                quizState.answers[m.id] == null
            },
            SolutionFilter.SAVED to quizState.mcqs.count { m -> m.id in savedMcqIds }
        )
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SolutionFilter.entries.forEach { sf ->
                val count = filterCounts[sf] ?: 0
                val selected = activeFilter == sf
                FilterChip(
                    selected = selected,
                    onClick = { onSelectFilter(sf) },
                    shape = RoundedCornerShape(20.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = Color.White,
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        labelColor = MaterialTheme.colorScheme.onSurface
                    ),
                    label = {
                        Text(
                            text = "${sf.labelHi} ($count)",
                            maxLines = 1,
                            softWrap = false
                        )
                    },
                    modifier = Modifier.testTag("solution_filter_${sf.name}")
                )
            }
        }

        if (filteredIndices.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "इस फ़िल्टर में कोई प्रश्न नहीं है।",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().testTag("solutions_list_column"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(filteredIndices, key = { _, idx -> quizState.mcqs[idx].id }) { listPos, mcqIdx ->
                    val mcq = quizState.mcqs[mcqIdx]
                    val chosen = quizState.answers[mcq.id]
                    val isCorrect = chosen != null && chosen == mcq.correctIndex
                    val isWrong = chosen != null && chosen != mcq.correctIndex
                    val isSaved = mcq.id in savedMcqIds
                    val badgeBg = when {
                        isCorrect -> VijetaSuccessContainer
                        isWrong -> VijetaErrorContainer
                        else -> MaterialTheme.colorScheme.surfaceContainer
                    }
                    val badgeFg = when {
                        isCorrect -> VijetaSuccess
                        isWrong -> VijetaError
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                    val qSecs = quizState.questionElapsedSeconds[mcq.id] ?: 0
                    val qTime = "%02d:%02d".format(qSecs / 60, qSecs % 60)
                    val displayQ = if (quizState.isEnglishMode && mcq.questionEn.isNotBlank()) mcq.questionEn else mcq.questionHi

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onOpenSolutionAt(mcqIdx) }
                            .testTag("solution_card_${mcqIdx + 1}")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = badgeBg,
                                        border = BorderStroke(1.dp, badgeFg.copy(alpha = 0.5f)),
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "${mcqIdx + 1}",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = badgeFg
                                            )
                                        }
                                    }
                                    if (qSecs > 0) {
                                        Text(
                                            text = "⏱ $qTime",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = mcq.topicHi,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.width(150.dp)
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        onToggleBookmark("MCQ", mcq.id, mcq.subjectId, mcq.topicHi, mcq.questionHi)
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isSaved) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                                        contentDescription = "सहेजें",
                                        tint = if (isSaved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            Text(
                                text = "${listPos + 1}. $displayQ",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "View solution >",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .clickable { onOpenSolutionAt(mcqIdx) }
                                        .testTag("view_solution_link_${mcqIdx + 1}")
                                )
                                Text(
                                    text = when {
                                        isCorrect -> "सही"
                                        isWrong -> "गलत"
                                        else -> "छोड़ा गया"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = badgeFg
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SolutionDetailScreen(
    quizState: ActiveQuizUiState,
    currentIndex: Int,
    filteredIndices: List<Int>,
    activeFilter: SolutionFilter,
    savedMcqIds: Set<String>,
    reattemptMode: Boolean,
    onToggleReattemptMode: () -> Unit,
    onSelectFilter: (SolutionFilter) -> Unit,
    onSelectQuestionIndex: (Int) -> Unit,
    onToggleLanguage: () -> Unit,
    onReportQuestion: (mcq: McqEntity, reason: String, details: String) -> Unit,
    onToggleBookmark: (itemType: String, itemId: String, subjectId: String, topicHi: String, preview: String) -> Unit,
    aiTutorRemainingToday: Int = 3,
    aiTutorState: AiTutorUiState = AiTutorUiState.Idle,
    onAskAiTutor: (McqEntity, String) -> Unit = { _, _ -> },
    onUnlockRewardedAiTutor: () -> Unit = {},
    onOpenRelatedNotes: (String, String) -> Unit = { _, _ -> },
    onOpenDrawer: () -> Unit,
    onBack: () -> Unit
) {
    val mcq = quizState.mcqs.getOrNull(currentIndex) ?: return
    val stripIndices = if (filteredIndices.isNotEmpty()) filteredIndices else quizState.mcqs.indices.toList()
    val stripPos = stripIndices.indexOf(currentIndex).takeIf { it >= 0 } ?: 0

    // Per-question reattempt choice & explicit View/Hide toggle state
    val reattemptAnswers = remember { mutableStateMapOf<String, Int>() }
    val manualHideSolution = remember { mutableStateMapOf<String, Boolean>() }
    val reattemptShowSolution = remember { mutableStateMapOf<String, Boolean>() }
    var showFilterMenu by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }

    val reattemptPick = reattemptAnswers[mcq.id]
    val solutionVisible = if (reattemptMode) {
        reattemptPick != null || reattemptShowSolution[mcq.id] == true
    } else {
        manualHideSolution[mcq.id] != true
    }

    val isSaved = mcq.id in savedMcqIds
    val qSecs = quizState.questionElapsedSeconds[mcq.id] ?: 0
    val qElapsedText = if (qSecs == 0) "0sec" else "%02d:%02d".format(qSecs / 60, qSecs % 60)

    val displayEnglish = quizState.isEnglishMode && mcq.hasEnglishContent()
    val displayQuestion = if (displayEnglish) mcq.questionEn else mcq.questionHi
    val displayOptions = if (displayEnglish) mcq.optionsEnList() else mcq.optionsList()

    val rawExplanation = if (displayEnglish && mcq.explanationEn.isNotBlank()) {
        mcq.explanationEn
    } else {
        mcq.explanationHi
    }
    val correctOptText = displayOptions.getOrElse(mcq.correctIndex) { "" }
    val parsedSolution = remember(mcq.id, rawExplanation, correctOptText, displayEnglish) {
        parseStructuredSolution(
            mcq = mcq,
            rawExplanation = rawExplanation,
            correctOptionText = correctOptText,
            isEnglish = displayEnglish
        )
    }

    val stripState = rememberLazyListState()
    LaunchedEffect(currentIndex) {
        val pos = stripIndices.indexOf(currentIndex)
        if (pos >= 0) stripState.animateScrollToItem((pos - 2).coerceAtLeast(0))
    }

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
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("solution_detail_back")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "वापस")
                        }
                        Text(
                            text = quizState.attempt.topicHi,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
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
                                .testTag("solution_lang_toggle")
                        ) {
                            Text(
                                text = "E|अ",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (quizState.isEnglishMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }
                        IconButton(onClick = onOpenDrawer, modifier = Modifier.testTag("solution_drawer_button")) {
                            Icon(Icons.Filled.Menu, contentDescription = "प्रश्न पैलेट")
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                // Question Strip + Pinned Filters Button (Screenshots 3, 14, 19)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LazyRow(
                        state = stripState,
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(stripIndices) { _, idx ->
                            val item = quizState.mcqs[idx]
                            val chosen = quizState.answers[item.id]
                            val isCurr = idx == currentIndex
                            val isRight = chosen != null && chosen == item.correctIndex
                            val isWr = chosen != null && chosen != item.correctIndex
                            val bg = when {
                                isCurr -> MaterialTheme.colorScheme.surfaceContainer
                                isRight -> VijetaSuccessContainer
                                isWr -> VijetaErrorContainer
                                else -> MaterialTheme.colorScheme.surfaceVariant
                            }
                            val fg = when {
                                isRight -> VijetaSuccess
                                isWr -> VijetaError
                                else -> MaterialTheme.colorScheme.onSurface
                            }
                            Surface(
                                shape = CircleShape,
                                color = bg,
                                border = BorderStroke(
                                    width = if (isCurr) 2.dp else 1.dp,
                                    color = if (isCurr) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                ),
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .clickable { onSelectQuestionIndex(idx) }
                                    .testTag("solution_strip_${idx + 1}")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "${idx + 1}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (isCurr) FontWeight.Bold else FontWeight.Medium,
                                        color = fg
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.width(6.dp))
                    Box {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showFilterMenu = true }
                                .testTag("solution_strip_filter_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Filled.FilterList, contentDescription = "फ़िल्टर", modifier = Modifier.size(16.dp))
                                Text(
                                    text = if (activeFilter == SolutionFilter.ALL) "Filters" else activeFilter.labelHi,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = showFilterMenu,
                            onDismissRequest = { showFilterMenu = false }
                        ) {
                            SolutionFilter.entries.forEach { sf ->
                                DropdownMenuItem(
                                    text = { Text(sf.labelHi) },
                                    onClick = {
                                        showFilterMenu = false
                                        onSelectFilter(sf)
                                    }
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            }
        },
        bottomBar = {
            // Sticky Bottom Bar: Reattempt Mode Switch + Circular Next Button (Screenshots 1 & 3)
            Surface(
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.navigationBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Reattempt Mode",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Switch(
                            checked = reattemptMode,
                            onCheckedChange = { onToggleReattemptMode() },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier.testTag("reattempt_mode_switch")
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (stripPos > 0) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .clickable { onSelectQuestionIndex(stripIndices[stripPos - 1]) }
                                    .testTag("solution_prev_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "पिछला प्रश्न")
                                }
                            }
                        }

                        val hasNext = stripPos < stripIndices.lastIndex
                        Surface(
                            shape = CircleShape,
                            color = if (hasNext) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .clickable {
                                    if (hasNext) {
                                        onSelectQuestionIndex(stripIndices[stripPos + 1])
                                    } else {
                                        onBack()
                                    }
                                }
                                .testTag("solution_next_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (hasNext) Icons.AutoMirrored.Filled.ArrowForward else Icons.Filled.Check,
                                    contentDescription = if (hasNext) "अगला प्रश्न" else "संपूर्ण",
                                    tint = Color.White
                                )
                            }
                        }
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
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .testTag("solution_detail_scroll"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Meta strip: Question circle + time + +1.0 / -0.0 + Report & Bookmark
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "${currentIndex + 1}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    Text(
                        text = qElapsedText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "+2  -2/3",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { showReportDialog = true },
                        modifier = Modifier.size(36.dp).testTag("solution_report_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ReportProblem,
                            contentDescription = "प्रश्न रिपोर्ट करें",
                            tint = VijetaTertiary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            onToggleBookmark("MCQ", mcq.id, mcq.subjectId, mcq.topicHi, mcq.questionHi)
                        },
                        modifier = Modifier.size(36.dp).testTag("solution_bookmark_button")
                    ) {
                        Icon(
                            imageVector = if (isSaved) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                            contentDescription = "सहेजें",
                            tint = if (isSaved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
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

            // Question Text
            Text(
                text = displayQuestion,
                style = MaterialTheme.typography.titleMedium,
                lineHeight = 25.sp,
                color = MaterialTheme.colorScheme.onBackground
            )

            // Option Cards (1..4) with crisp Correct Green & Wrong Red highlighting (Screenshots 14, 19)
            val evaluatedChoice = if (reattemptMode) reattemptPick else quizState.answers[mcq.id]
            val revealColors = !reattemptMode || reattemptPick != null || reattemptShowSolution[mcq.id] == true

            displayOptions.forEachIndexed { optIdx, optText ->
                val isCorrectOpt = optIdx == mcq.correctIndex
                val isUserWrongOpt = evaluatedChoice == optIdx && !isCorrectOpt

                val cardBg = when {
                    !revealColors -> MaterialTheme.colorScheme.surface
                    isCorrectOpt -> VijetaSuccessContainer
                    isUserWrongOpt -> VijetaErrorContainer
                    else -> MaterialTheme.colorScheme.surface
                }
                val cardBorder = when {
                    !revealColors -> MaterialTheme.colorScheme.outline
                    isCorrectOpt -> VijetaSuccess
                    isUserWrongOpt -> VijetaError
                    else -> MaterialTheme.colorScheme.outline
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = cardBg,
                    border = BorderStroke(if (revealColors && (isCorrectOpt || isUserWrongOpt)) 1.5.dp else 1.dp, cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = reattemptMode && reattemptPick == null) {
                            reattemptAnswers[mcq.id] = optIdx
                        }
                        .testTag("solution_option_$optIdx")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "${optIdx + 1}.",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = optText,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (revealColors) {
                            if (isCorrectOpt) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = "सही विकल्प",
                                    tint = VijetaSuccess,
                                    modifier = Modifier.size(20.dp)
                                )
                            } else if (isUserWrongOpt) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "गलत चयन",
                                    tint = VijetaError,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Correct Answer summary line + Hide/View Solution Outlined Button (Screenshots 1, 3, 14, 19)
            if (revealColors) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (displayEnglish) {
                            "Correct Answer: ${mcq.correctIndex + 1}"
                        } else {
                            "सही उत्तर: विकल्प ${mcq.correctIndex + 1}"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    val origChoice = quizState.answers[mcq.id]
                    Text(
                        text = when {
                            origChoice == null -> "छोड़ा गया"
                            origChoice == mcq.correctIndex -> "आपका उत्तर सही था"
                            else -> "आपका उत्तर: विकल्प ${origChoice + 1}"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = when {
                            origChoice == null -> MaterialTheme.colorScheme.onSurfaceVariant
                            origChoice == mcq.correctIndex -> VijetaSuccess
                            else -> VijetaError
                        }
                    )
                }
            }

            OutlinedButton(
                onClick = {
                    if (reattemptMode) {
                        reattemptShowSolution[mcq.id] = !(reattemptShowSolution[mcq.id] ?: (reattemptPick != null))
                    } else {
                        manualHideSolution[mcq.id] = solutionVisible
                    }
                },
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .testTag("toggle_solution_button")
            ) {
                Text(
                    text = if (solutionVisible) "Hide Solution" else "View Solution",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (!solutionVisible && reattemptMode) {
                Text(
                    text = "Reattempt Mode चालू है — इस प्रश्न का पुनः प्रयास करें या 'View Solution' दबाएं।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (solutionVisible) {
                // SOLUTION Header with subtle dividers (Screenshots 14 & 19)
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Text(
                        text = "SOLUTION",
                        style = MaterialTheme.typography.labelLarge,
                        letterSpacing = 1.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                }

                // Lead sentence with bold + underlined answer (Screenshots 14 & 19)
                val leadAnnotated = buildAnnotatedString {
                    append(parsedSolution.correctAnswerLead)
                    append(" ")
                    withStyle(
                        SpanStyle(
                            fontWeight = FontWeight.Bold,
                            textDecoration = TextDecoration.Underline,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    ) {
                        append(parsedSolution.highlightedAnswer)
                    }
                    if (!displayEnglish) append(" है।") else append(".")
                }
                Text(
                    text = leadAnnotated,
                    style = MaterialTheme.typography.bodyLarge,
                    lineHeight = 24.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag("solution_lead_text")
                )

                // Key Points Section (Green Key Icon + Underlined Heading + Nested Bullets)
                if (parsedSolution.keyPoints.isNotEmpty()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Key,
                            contentDescription = null,
                            tint = VijetaSuccess,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = if (displayEnglish) "Key Points" else "मुख्य बिंदु (Key Points)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            textDecoration = TextDecoration.Underline,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }

                    SolutionBulletList(bullets = parsedSolution.keyPoints)
                }

                // Additional Information Section (Blue Document Icon + Underlined Heading)
                if (parsedSolution.additionalInfo.isNotEmpty()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Description,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = if (displayEnglish) "Additional Information" else "अतिरिक्त जानकारी (Additional Info)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            textDecoration = TextDecoration.Underline,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }

                    SolutionBulletList(bullets = parsedSolution.additionalInfo)
                }
            }

            // Read Related Notes CTA
            OutlinedButton(
                onClick = { onOpenRelatedNotes(mcq.subjectId, mcq.topicHi) },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .testTag("solution_read_notes_button")
            ) {
                Icon(Icons.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("इस टॉपिक के नोट्स पढ़ें", fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
            }

            // AI Doubt Tutor Card (3 free/day + voluntary Rewarded Ad unlock)
            val tutorContext = LocalContext.current
            var doubtInput by remember(mcq.id) { mutableStateOf("") }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_tutor_card")
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Text(
                                text = "AI संदेह समाधान (Doubt Tutor)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (aiTutorRemainingToday > 0) MaterialTheme.colorScheme.primaryContainer else VijetaErrorContainer
                        ) {
                            Text(
                                text = "शेष: $aiTutorRemainingToday/दिन",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (aiTutorRemainingToday > 0) MaterialTheme.colorScheme.primary else VijetaError,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    if (aiTutorRemainingToday > 0) {
                        OutlinedTextField(
                            value = doubtInput,
                            onValueChange = { doubtInput = it },
                            placeholder = { Text("अपना प्रश्न या संदेह लिखें (वैकल्पिक)...", style = MaterialTheme.typography.bodySmall) },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = { onAskAiTutor(mcq, doubtInput) },
                            enabled = aiTutorState !is AiTutorUiState.Loading,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .testTag("ask_ai_tutor_button")
                        ) {
                            if (aiTutorState is AiTutorUiState.Loading) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                                Spacer(Modifier.width(8.dp))
                                Text("AI विश्लेषण कर रहा है...")
                            } else {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("सरल हिंदी व्याख्या पूछें", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    } else {
                        Text(
                            text = "आज के 3 निःशुल्क AI व्याख्या क्रेडिट समाप्त हो गए हैं।",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = {
                                val act = tutorContext.findActivity()
                                if (act != null) {
                                    AdsManager.showRewarded(
                                        activity = act,
                                        onRewardEarned = onUnlockRewardedAiTutor,
                                        onAdDismissed = {}
                                    )
                                } else {
                                    onUnlockRewardedAiTutor()
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, VijetaTertiary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("rewarded_unlock_ai_tutor_button")
                        ) {
                            Icon(Icons.Filled.PlayCircleOutline, contentDescription = null, tint = VijetaTertiary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "1 छोटा विज्ञापन देखें और 3 और AI व्याख्या अनलॉक करें",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = VijetaTertiary,
                                maxLines = 2
                            )
                        }
                    }

                    when (aiTutorState) {
                        is AiTutorUiState.Success -> {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = aiTutorState.explanation,
                                    style = MaterialTheme.typography.bodyMedium,
                                    lineHeight = 22.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                        is AiTutorUiState.Error -> {
                            Text(
                                text = aiTutorState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = VijetaError
                            )
                        }
                        else -> Unit
                    }
                }
            }
        }
    }

    if (showReportDialog) {
        ReportQuestionModal(
            onSubmit = { reason, details ->
                showReportDialog = false
                onReportQuestion(mcq, reason, details)
            },
            onDismiss = { showReportDialog = false }
        )
    }
}

@Composable
private fun SolutionBulletList(bullets: List<SolutionBullet>) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(start = 6.dp)
    ) {
        bullets.forEach { bullet ->
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "•",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = bullet.text,
                        style = MaterialTheme.typography.bodyLarge,
                        lineHeight = 24.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    bullet.subBullets.forEach { sub ->
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(start = 10.dp)
                        ) {
                            Text(
                                text = "◦",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.bodyMedium,
                                lineHeight = 22.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QuestionPaletteDrawerDialog(
    mcqs: List<McqEntity>,
    answers: Map<String, Int>,
    markedIds: Set<String>,
    visitedIds: Set<String>,
    currentIndex: Int,
    isResultMode: Boolean = false,
    onSelectQuestion: (Int) -> Unit,
    onSubmit: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    var selectedMode by remember { mutableIntStateOf(0) } // 0 = Grid View, 1 = List View

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                TabRow(
                    selectedTabIndex = selectedMode,
                    containerColor = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.onSurface
                ) {
                    Tab(
                        selected = selectedMode == 0,
                        onClick = { selectedMode = 0 },
                        text = { Text("Grid View", maxLines = 1) },
                        modifier = Modifier.testTag("palette_grid_tab")
                    )
                    Tab(
                        selected = selectedMode == 1,
                        onClick = { selectedMode = 1 },
                        text = { Text("List View", maxLines = 1) },
                        modifier = Modifier.testTag("palette_list_tab")
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    PaletteLegendDot(VijetaSuccessContainer, "उत्तरित")
                    PaletteLegendDot(VijetaTertiaryContainerCompat(), "समीक्षा")
                    PaletteLegendDot(MaterialTheme.colorScheme.primaryContainer, "उत्तरित व समीक्षा")
                    PaletteLegendDot(VijetaErrorContainer, "अनुत्तरित")
                    PaletteLegendDot(MaterialTheme.colorScheme.surfaceContainer, "अदेखा")
                }

                if (selectedMode == 0) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(5),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.height(260.dp)
                    ) {
                        itemsIndexed(mcqs) { idx, item ->
                            val ans = answers[item.id]
                            val mk = item.id in markedIds
                            val visited = item.id in visitedIds || idx == currentIndex
                            val bg = when {
                                isResultMode && ans != null && ans == item.correctIndex -> VijetaSuccessContainer
                                isResultMode && ans != null -> VijetaErrorContainer
                                ans != null && mk -> MaterialTheme.colorScheme.primaryContainer
                                ans != null -> VijetaSuccessContainer
                                mk -> VijetaTertiaryContainerCompat()
                                visited -> VijetaErrorContainer
                                else -> MaterialTheme.colorScheme.surfaceContainer
                            }
                            Surface(
                                shape = CircleShape,
                                color = bg,
                                border = if (idx == currentIndex) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .clickable { onSelectQuestion(idx) }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("${idx + 1}", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.height(260.dp).testTag("palette_list_column")
                    ) {
                        itemsIndexed(mcqs) { idx, item ->
                            val ans = answers[item.id]
                            val bg = when {
                                isResultMode && ans != null && ans == item.correctIndex -> VijetaSuccessContainer
                                isResultMode && ans != null -> VijetaErrorContainer
                                ans != null -> VijetaSuccessContainer
                                else -> MaterialTheme.colorScheme.surfaceContainer
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onSelectQuestion(idx) }
                                    .padding(vertical = 6.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = bg,
                                    border = if (idx == currentIndex) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text("${idx + 1}", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                                Text(
                                    text = item.questionHi,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (onSubmit != null) {
                Button(onClick = onSubmit) { Text("SUBMIT TEST") }
            } else {
                TextButton(onClick = onDismiss) { Text("बंद करें") }
            }
        },
        dismissButton = {
            if (onSubmit != null) {
                TextButton(onClick = onDismiss) { Text("बंद करें") }
            }
        }
    )
}

@Composable
private fun VijetaTertiaryContainerCompat(): Color = MaterialTheme.colorScheme.tertiaryContainer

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
