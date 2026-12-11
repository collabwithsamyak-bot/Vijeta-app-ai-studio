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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import com.example.core.Taxonomy
import com.example.data.remote.BookmarkRecord
import com.example.ui.theme.VijetaError
import com.example.ui.theme.VijetaErrorContainer
import com.example.ui.theme.VijetaSuccess
import com.example.ui.theme.VijetaSuccessContainer
import com.example.ui.theme.VijetaTertiary
import com.example.ui.theme.VijetaTertiaryContainer
import com.example.ui.viewmodel.ActiveQuizUiState
import com.example.ui.viewmodel.SolutionFilter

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

    BackHandler { showExitConfirm = true }

    val mcq = quizState.mcqs.getOrNull(quizState.currentIndex) ?: return
    val selectedOption = quizState.answers[mcq.id]
    val isMarked = mcq.id in quizState.markedIds
    val isBookmarked = bookmarks.any { it.itemType == "MCQ" && it.itemId == mcq.id }

    val mins = quizState.remainingSeconds / 60
    val secs = quizState.remainingSeconds % 60
    val timerLabel = "%02d:%02d".format(mins, secs)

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
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { showExitConfirm = true }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "बाहर जाएं")
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Filled.Timer, contentDescription = "शेष समय", modifier = Modifier.size(16.dp))
                                Text(timerLabel, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${quizState.currentIndex + 1} / ${quizState.mcqs.size}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                onToggleBookmark(
                                    "MCQ",
                                    mcq.id,
                                    mcq.subjectId,
                                    mcq.topicHi,
                                    mcq.questionHi
                                )
                            },
                            modifier = Modifier.testTag("quiz_bookmark_button")
                        ) {
                            Icon(
                                imageVector = if (isBookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                                contentDescription = "बुकमार्क",
                                tint = if (isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { showPalette = true },
                            modifier = Modifier.testTag("quiz_palette_button")
                        ) {
                            Icon(Icons.Filled.GridView, contentDescription = "प्रश्न पैलेट")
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
                                Text("जमा करें", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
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
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("पिछला", style = MaterialTheme.typography.labelMedium)
                    }

                    OutlinedButton(
                        onClick = { onToggleMark(mcq.id) },
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (isMarked) VijetaTertiaryContainer else Color.Transparent,
                            contentColor = if (isMarked) VijetaTertiary else MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier.weight(1.1f).height(48.dp)
                    ) {
                        Icon(Icons.Filled.Flag, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isMarked) "चिह्नित" else "समीक्षा", style = MaterialTheme.typography.labelMedium)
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
                        modifier = Modifier.weight(1.2f).height(48.dp).testTag("quiz_save_next_button")
                    ) {
                        Text(
                            text = if (quizState.currentIndex == quizState.mcqs.lastIndex) "पूर्ण करें" else "सहेजें व अगला",
                            style = MaterialTheme.typography.labelMedium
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
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    Text(
                        text = Taxonomy.getSubjectTitleHi(mcq.subjectId),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                if (mcq.isAiGenerated) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "AI पैटर्न प्रश्न",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Q${quizState.currentIndex + 1}. ${mcq.questionHi}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(16.dp)
                )
            }

            val labels = listOf("अ", "ब", "स", "द")
            mcq.optionsList().forEachIndexed { optIdx, optText ->
                val isSelected = selectedOption == optIdx
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelectAnswer(mcq.id, optIdx) }
                        .testTag("quiz_option_$optIdx")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.size(30.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = labels.getOrElse(optIdx) { "${optIdx + 1}" },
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
                    color = MaterialTheme.colorScheme.surfaceVariant,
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
                Text(
                    text = "प्रश्नों की व्याख्या",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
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
                        color = MaterialTheme.colorScheme.surfaceVariant,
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

                    Surface(
                        shape = RoundedCornerShape(10.dp),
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
                                fontWeight = FontWeight.SemiBold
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

                            if (mcq.explanationHi.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "व्याख्या: ${mcq.explanationHi}",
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
