package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Quiz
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
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.Taxonomy
import com.example.data.local.TopicCountRow
import com.example.data.remote.QuizAttempt
import com.example.ui.theme.VijetaSuccess
import com.example.ui.viewmodel.PackSyncUiState
import com.example.ui.viewmodel.PracticeAttemptFilter
import com.example.ui.viewmodel.VijetaViewModel

@Composable
fun PracticeScreen(
    viewModel: VijetaViewModel,
    initialSubjectId: String? = null,
    initialTopicHi: String? = null,
    onStartFullMock: ((Int) -> Unit)? = null
) {
    var selectedSubjectId by remember(initialSubjectId) {
        mutableStateOf(initialSubjectId ?: Taxonomy.SUBJECTS.first().id)
    }
    var selectedTopic by remember { mutableStateOf<TopicCountRow?>(null) }
    var attemptFilter by remember { mutableStateOf(PracticeAttemptFilter.ALL) }

    val topics by remember(selectedSubjectId) {
        viewModel.observeMcqTopics(selectedSubjectId)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val targetExamProfile by viewModel.targetExamProfile.collectAsStateWithLifecycle()
    val packSyncState by viewModel.packSyncState.collectAsStateWithLifecycle()

    LaunchedEffect(initialTopicHi, topics) {
        if (!initialTopicHi.isNullOrBlank()) {
            val matched = topics.firstOrNull { it.topicHi == initialTopicHi }
            if (matched != null) {
                selectedTopic = matched
            }
        }
    }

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

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTwoPane = maxWidth >= 600.dp

        if (!isTwoPane && selectedTopic != null) {
            BackHandler { selectedTopic = null }
            TopicSetsScreen(
                subjectId = selectedSubjectId,
                topic = selectedTopic!!,
                completedAttempts = completedAttempts,
                onBack = { selectedTopic = null },
                onStartSet = { setIdx ->
                    viewModel.startTopicSetQuiz(
                        subjectId = selectedSubjectId,
                        topicHi = selectedTopic!!.topicHi,
                        setIndex = setIdx
                    )
                }
            )
            return@BoxWithConstraints
        }

        val activeDetailTopic = selectedTopic?.takeIf { st -> filteredTopics.any { it.topicHi == st.topicHi } }
            ?: filteredTopics.firstOrNull()

        val topicsListPane: @Composable (Modifier) -> Unit = { paneModifier ->
            Column(modifier = paneModifier) {
                // 1. Single Clean Horizontal Subject Chip Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Taxonomy.SUBJECTS.forEach { subject ->
                        FilterChip(
                            selected = selectedSubjectId == subject.id,
                            onClick = {
                                selectedSubjectId = subject.id
                                selectedTopic = null
                            },
                            label = { Text(subject.shortTitleHi, maxLines = 1, softWrap = false) },
                            modifier = Modifier.testTag("practice_chip_${subject.id}")
                        )
                    }
                }

                // 2. Single Compact Filter Row: सभी / अप्रयासित / प्रयासित
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = attemptFilter == PracticeAttemptFilter.ALL,
                        onClick = { attemptFilter = PracticeAttemptFilter.ALL },
                        label = { Text("सभी", maxLines = 1, softWrap = false) },
                        modifier = Modifier.testTag("practice_filter_all_source")
                    )
                    FilterChip(
                        selected = attemptFilter == PracticeAttemptFilter.UNATTEMPTED,
                        onClick = {
                            attemptFilter = if (attemptFilter == PracticeAttemptFilter.UNATTEMPTED) {
                                PracticeAttemptFilter.ALL
                            } else {
                                PracticeAttemptFilter.UNATTEMPTED
                            }
                        },
                        label = { Text("अप्रयासित", maxLines = 1, softWrap = false) },
                        modifier = Modifier.testTag("practice_attempt_filter_UNATTEMPTED")
                    )
                    FilterChip(
                        selected = attemptFilter == PracticeAttemptFilter.ATTEMPTED,
                        onClick = {
                            attemptFilter = if (attemptFilter == PracticeAttemptFilter.ATTEMPTED) {
                                PracticeAttemptFilter.ALL
                            } else {
                                PracticeAttemptFilter.ATTEMPTED
                            }
                        },
                        label = { Text("प्रयासित", maxLines = 1, softWrap = false) },
                        modifier = Modifier.testTag("practice_attempt_filter_ATTEMPTED")
                    )
                }

                Spacer(Modifier.height(10.dp))

                // 3. All Topics Mix CTA + optional Weighted Full Mock CTA
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { viewModel.startAllTopicsMixQuiz(selectedSubjectId) },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("all_topics_mix_button")
                    ) {
                        Icon(Icons.Filled.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${Taxonomy.getSubjectShortOrTitle(selectedSubjectId)} — सभी टॉपिक मिश्रित",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (onStartFullMock != null) {
                        OutlinedButton(
                            onClick = { onStartFullMock(targetExamProfile.defaultMockQuestions) },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("practice_full_mock_button")
                        ) {
                            Icon(Icons.Filled.Quiz, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "${targetExamProfile.shortBadgeHi} पूर्ण मॉक (${targetExamProfile.defaultMockQuestions} प्रश्न)",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                if (filteredTopics.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)
                    ) {
                        Text(
                            text = when {
                                attemptFilter != PracticeAttemptFilter.ALL ->
                                    "इस फ़िल्टर (${attemptFilter.labelHi}) में कोई टॉपिक नहीं मिला।"
                                packSyncState is PackSyncUiState.Syncing ->
                                    "इस विषय के अभ्यास टॉपिक डाउनलोड हो रहे हैं..."
                                packSyncState is PackSyncUiState.Error ->
                                    (packSyncState as PackSyncUiState.Error).message
                                else ->
                                    "इस विषय के अभ्यास सेट सिंक करने के लिए नीचे बटन दबाएं।"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        if (topics.isEmpty() && packSyncState !is PackSyncUiState.Syncing) {
                            OutlinedButton(
                                onClick = { viewModel.retryPackSync() },
                                modifier = Modifier.testTag("practice_retry_sync_button")
                            ) {
                                Icon(Icons.Filled.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("पैक डाउनलोड / पुनः प्रयास")
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().testTag("practice_topics_list"),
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
                            val accuracyPct = if (attemptedQuestions > 0) (correctQuestions * 100) / attemptedQuestions else 0
                            val progress = if (topic.totalCount > 0 && attemptedQuestions > 0) {
                                attemptedQuestions.toFloat() / topic.totalCount.toFloat()
                            } else 0f
                            val isSelectedPane = isTwoPane && activeDetailTopic?.topicHi == topic.topicHi

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelectedPane) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    width = if (isSelectedPane) 1.5.dp else 1.dp,
                                    color = if (isSelectedPane) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                ),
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

                                    Text(
                                        text = if (attemptedQuestions > 0) {
                                            "हल किए: $attemptedQuestions • सटीकता: $accuracyPct%"
                                        } else {
                                            "अप्रयासित • सेट अभ्यास उपलब्ध"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (attemptedQuestions > 0) VijetaSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                                    )

                                    if (progress > 0f) {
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
        }

        if (isTwoPane) {
            Row(modifier = Modifier.fillMaxSize().testTag("practice_two_pane_layout")) {
                topicsListPane(Modifier.weight(0.45f).fillMaxHeight())
                VerticalDivider(color = MaterialTheme.colorScheme.outline)
                Box(modifier = Modifier.weight(0.55f).fillMaxHeight()) {
                    if (activeDetailTopic != null) {
                        TopicSetsScreen(
                            subjectId = selectedSubjectId,
                            topic = activeDetailTopic,
                            completedAttempts = completedAttempts,
                            showBackButton = false,
                            onBack = { selectedTopic = null },
                            onStartSet = { setIdx ->
                                viewModel.startTopicSetQuiz(
                                    subjectId = selectedSubjectId,
                                    topicHi = activeDetailTopic.topicHi,
                                    setIndex = setIdx
                                )
                            }
                        )
                    } else {
                        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                            Text(
                                text = "सेट देखने के लिए बाईं सूची से कोई टॉपिक चुनें।",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        } else {
            topicsListPane(Modifier.fillMaxSize())
        }
    }
}


private fun Taxonomy.getSubjectShortOrTitle(id: String): String = getSubject(id)?.shortTitleHi ?: getSubjectTitleHi(id)

@Composable
internal fun TopicSetsScreen(
    subjectId: String,
    topic: TopicCountRow,
    completedAttempts: List<QuizAttempt>,
    onBack: () -> Unit,
    onStartSet: (Int) -> Unit,
    showBackButton: Boolean = true
) {
    val setSize = 25
    val totalSets = ((topic.totalCount + setSize - 1) / setSize).coerceAtLeast(1)
    var setAttemptFilter by remember { mutableStateOf(PracticeAttemptFilter.ALL) }
    val targetMode = "SET"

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
                        .padding(horizontal = if (showBackButton) 8.dp else 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (showBackButton) {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("sets_back_button")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "वापस")
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = topic.topicHi,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = Taxonomy.getSubjectTitleHi(subjectId),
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
                            label = { Text(pf.labelHi, maxLines = 1, softWrap = false) },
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
                                text = "सेट ${setIndex + 1}",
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
                                    text = "अप्रयासित अभ्यास सेट",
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
                            Text(if (doneAttempt != null) "पुनः दें" else "शुरू करें", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}
