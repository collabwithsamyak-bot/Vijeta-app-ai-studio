package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.Taxonomy
import com.example.data.local.TopicCountRow
import com.example.data.remote.QuizAttempt
import com.example.ui.theme.VijetaSuccess
import com.example.ui.viewmodel.PracticeAttemptFilter
import com.example.ui.viewmodel.VijetaViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PracticeScreen(
    viewModel: VijetaViewModel,
    initialSubjectId: String? = null
) {
    var selectedSubjectId by remember(initialSubjectId) {
        mutableStateOf(initialSubjectId ?: Taxonomy.SUBJECTS.first().id)
    }
    var selectedTopic by remember { mutableStateOf<TopicCountRow?>(null) }
    var aiOnly by remember { mutableStateOf(false) }
    var attemptFilter by remember { mutableStateOf(PracticeAttemptFilter.ALL) }

    val topics by remember(selectedSubjectId, aiOnly) {
        viewModel.observeMcqTopics(selectedSubjectId, aiOnly = aiOnly)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val completedAttempts by viewModel.completedAttempts.collectAsStateWithLifecycle()

    val filteredTopics = remember(topics, completedAttempts, selectedSubjectId, attemptFilter) {
        when (attemptFilter) {
            PracticeAttemptFilter.ALL -> topics
            PracticeAttemptFilter.ATTEMPTED -> topics.filter { t ->
                completedAttempts.any { it.subjectId == selectedSubjectId && it.topicHi == t.topicHi }
            }
            PracticeAttemptFilter.UNATTEMPTED -> topics.filter { t ->
                completedAttempts.none { it.subjectId == selectedSubjectId && it.topicHi == t.topicHi }
            }
        }
    }

    if (selectedTopic != null) {
        BackHandler { selectedTopic = null }
        TopicSetsScreen(
            subjectId = selectedSubjectId,
            topic = selectedTopic!!,
            aiOnly = aiOnly,
            completedAttempts = completedAttempts,
            onBack = { selectedTopic = null },
            onStartSet = { setIdx ->
                viewModel.startTopicSetQuiz(
                    subjectId = selectedSubjectId,
                    topicHi = selectedTopic!!.topicHi,
                    setIndex = setIdx,
                    aiOnly = aiOnly
                )
            }
        )
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Horizontal Subject Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Taxonomy.SUBJECTS.forEach { subject ->
                FilterChip(
                    selected = selectedSubjectId == subject.id,
                    onClick = { selectedSubjectId = subject.id },
                    label = { Text(subject.shortTitleHi) },
                    modifier = Modifier.testTag("practice_chip_${subject.id}")
                )
            }
        }

        // Filter row + All Topics Mix CTA
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = !aiOnly,
                    onClick = { aiOnly = false },
                    label = { Text("सभी प्रश्न") },
                    modifier = Modifier.testTag("practice_filter_all_source")
                )
                FilterChip(
                    selected = aiOnly,
                    onClick = { aiOnly = true },
                    leadingIcon = {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = { Text("AI नए प्रश्न") },
                    modifier = Modifier.testTag("practice_filter_ai_new")
                )
                PracticeAttemptFilter.entries.forEach { pf ->
                    FilterChip(
                        selected = attemptFilter == pf,
                        onClick = { attemptFilter = pf },
                        label = { Text(pf.labelHi) },
                        modifier = Modifier.testTag("practice_attempt_filter_${pf.name}")
                    )
                }
            }

            OutlinedButton(
                onClick = { viewModel.startAllTopicsMixQuiz(selectedSubjectId, aiOnly = aiOnly) },
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("all_topics_mix_button")
            ) {
                Icon(Icons.Filled.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("${Taxonomy.getSubjectTitleHi(selectedSubjectId)} — सभी टॉपिक मिश्रित (25 प्रश्न)")
            }
        }

        Spacer(Modifier.height(10.dp))

        if (filteredTopics.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = if (aiOnly) {
                        "इस विषय में अभी कोई AI नए प्रश्न उपलब्ध नहीं हैं।"
                    } else if (attemptFilter != PracticeAttemptFilter.ALL) {
                        "इस फ़िल्टर (${attemptFilter.labelHi}) में कोई टॉपिक नहीं मिला।"
                    } else {
                        "इस विषय में अभी प्रश्न लोड हो रहे हैं या उपलब्ध नहीं हैं।"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filteredTopics, key = { it.topicHi }) { topic ->
                    val topicAttempts = completedAttempts.filter {
                        it.subjectId == selectedSubjectId && it.topicHi == topic.topicHi
                    }
                    val attemptedQuestions = topicAttempts.sumOf { (it.correctCount + it.incorrectCount).toInt() }
                        .coerceAtMost(topic.totalCount)
                    val correctQuestions = topicAttempts.sumOf { it.correctCount.toInt() }
                        .coerceAtMost(attemptedQuestions)
                    val progress = if (topic.totalCount > 0) {
                        attemptedQuestions.toFloat() / topic.totalCount.toFloat()
                    } else 0f

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { selectedTopic = topic }
                            .testTag("topic_row_${topic.topicHi}")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = topic.topicHi,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = "सेट खोलें",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "कुल प्रश्न: ${topic.totalCount}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "प्रयास: $attemptedQuestions • सही: $correctQuestions",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (correctQuestions > 0) VijetaSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            LinearProgressIndicator(
                                progress = { progress.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(5.dp),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceContainer
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun TopicSetsScreen(
    subjectId: String,
    topic: TopicCountRow,
    aiOnly: Boolean,
    completedAttempts: List<QuizAttempt>,
    onBack: () -> Unit,
    onStartSet: (Int) -> Unit
) {
    val setSize = 25
    val totalSets = ((topic.totalCount + setSize - 1) / setSize).coerceAtLeast(1)
    var setAttemptFilter by remember { mutableStateOf(PracticeAttemptFilter.ALL) }
    val targetMode = if (aiOnly) "AI_NEW" else "SET"

    val filteredSetIndices = remember(totalSets, completedAttempts, setAttemptFilter, subjectId, topic.topicHi, targetMode) {
        (0 until totalSets).filter { setIndex ->
            val attempted = completedAttempts.any {
                it.subjectId == subjectId && it.topicHi == topic.topicHi && it.setIndex.toInt() == setIndex && it.mode == targetMode
            }
            when (setAttemptFilter) {
                PracticeAttemptFilter.ALL -> true
                PracticeAttemptFilter.ATTEMPTED -> attempted
                PracticeAttemptFilter.UNATTEMPTED -> !attempted
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("sets_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "वापस")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = topic.topicHi,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "${Taxonomy.getSubjectTitleHi(subjectId)} • ${topic.totalCount} प्रश्न ($totalSets सेट)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PracticeAttemptFilter.entries.forEach { pf ->
                        FilterChip(
                            selected = setAttemptFilter == pf,
                            onClick = { setAttemptFilter = pf },
                            label = { Text(pf.labelHi) },
                            modifier = Modifier.testTag("set_filter_${pf.name}")
                        )
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(filteredSetIndices) { setIndex ->
                val remaining = topic.totalCount - (setIndex * setSize)
                val qInSet = remaining.coerceAtMost(setSize)
                val doneAttempt = completedAttempts.firstOrNull {
                    it.subjectId == subjectId && it.topicHi == topic.topicHi && it.setIndex.toInt() == setIndex && it.mode == targetMode
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "सेट ${setIndex + 1} — $qInSet प्रश्न",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (doneAttempt != null) {
                                Text(
                                    text = "पिछला स्कोर: ${doneAttempt.correctCount}/${doneAttempt.questionIds.size}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = VijetaSuccess
                                )
                            } else {
                                Text(
                                    text = "अप्रयासित सेट • समय: $qInSet मिनट",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Button(
                            onClick = { onStartSet(setIndex) },
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.testTag("start_set_$setIndex")
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (doneAttempt != null) "पुनः दें" else "शुरू करें")
                        }
                    }
                }
            }
        }
    }
}
