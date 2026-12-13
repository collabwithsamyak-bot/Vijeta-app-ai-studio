package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.HistoryEdu
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.TargetExamProfile
import com.example.core.Taxonomy
import com.example.data.local.McqEntity
import com.example.data.local.SubjectInventory
import com.example.data.local.TopicSearchRow
import com.example.data.remote.MistakeRecord
import com.example.data.remote.QuizAttempt
import com.example.data.remote.UserProfile
import com.example.ui.theme.VijetaSuccess
import com.example.ui.theme.VijetaTertiary
import com.example.ui.viewmodel.MistakeFilter
import com.example.ui.viewmodel.PackSyncUiState
import com.example.ui.viewmodel.RevisionProgress
import com.example.ui.viewmodel.SubjectAnalytics
import com.example.ui.viewmodel.TopicAnalytics

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    userProfile: UserProfile?,
    isAdmin: Boolean,
    subjectInventories: List<SubjectInventory>,
    unfinishedAttempt: QuizAttempt?,
    completedAttempts: List<QuizAttempt>,
    mistakes: List<MistakeRecord>,
    subjectAnalytics: List<SubjectAnalytics>,
    topicAnalytics: List<TopicAnalytics>,
    revisionProgress: RevisionProgress = RevisionProgress(),
    todaySolvedCount: Int = 0,
    dailyQuestionGoal: Int = 25,
    positiveMarks: Double = 2.0,
    negativeMarks: Double = 2.0 / 3.0,
    packSyncState: PackSyncUiState = PackSyncUiState.Idle,
    onRetryPackSync: () -> Unit = {},
    onResumeAttempt: (QuizAttempt) -> Unit,
    onStartMistakeRevision: (MistakeFilter) -> Unit,
    onSubjectClick: (String) -> Unit,
    onQuickActionDaily: () -> Unit = { onSubjectClick(Taxonomy.SUBJECTS.first().id) },
    onQuickActionNotes: () -> Unit = {},
    onQuickActionFlashcards: () -> Unit = {},
    onSearchTopics: suspend (String) -> List<TopicSearchRow> = { emptyList() },
    onSearchMcqs: suspend (String) -> List<McqEntity> = { emptyList() },
    onOpenTopicFromSearch: (subjectId: String, topicHi: String) -> Unit = { sid, _ -> onSubjectClick(sid) },
    onPracticeMcqFromSearch: (McqEntity) -> Unit = {},
    onOpenAttemptResult: (QuizAttempt) -> Unit,
    onOpenAdmin: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onSignOut: () -> Unit,
    targetExamProfile: TargetExamProfile = TargetExamProfile.BALANCED_RAS_RSSB,
    onStartFullMock: (Int) -> Unit = {}
) {
    var selectedMistakeFilter by remember { mutableStateOf(MistakeFilter.ALL) }
    var showProfileDialog by remember { mutableStateOf(false) }
    var showAnalyticsDialog by remember { mutableStateOf(false) }
    var showSearchDialog by remember { mutableStateOf(false) }

    val totalSolved = userProfile?.totalSolved?.toInt() ?: 0
    val totalCorrect = userProfile?.totalCorrect?.toInt() ?: 0
    val accuracyPct = if (totalSolved > 0) (totalCorrect * 100) / totalSolved else 0
    val pendingMistakeCount = mistakes.count { it.status == "WRONG" }
    val subjectAnalyticsMap = remember(subjectAnalytics) { subjectAnalytics.associateBy { it.subjectId } }
    val hasAnyLocalContent = remember(subjectInventories) {
        subjectInventories.any { it.mcqsCount > 0 || it.notesCount > 0 || it.flashcardsCount > 0 }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("home_lazy_column"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Sleek Top Bar: Profile + Brand + Admin (if admin) + Search
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable { showProfileDialog = true }
                            .testTag("profile_button")
                    ) {
                        val photo = userProfile?.photoUrl.orEmpty()
                        if (photo.isNotBlank()) {
                            AsyncImage(
                                model = photo,
                                contentDescription = "अभ्यर्थी प्रोफ़ाइल",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.Person,
                                    contentDescription = "अभ्यर्थी प्रोफ़ाइल",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "VIJETA • राजस्थान GK",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "RPSC एवं RSSB परीक्षा अभ्यास",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isAdmin) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onOpenAdmin)
                                .testTag("admin_entry_chip")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AdminPanelSettings,
                                    contentDescription = "एडमिन डैशबोर्ड",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "एडमिन",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable { showSearchDialog = true }
                            .testTag("home_search_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = "टॉपिक व प्रश्न खोजें",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onOpenSettings)
                            .testTag("open_settings_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = "सेटिंग्स",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        // 1b. Thin-APK Pack Sync / Offline Banner (only when syncing, errored, or local bank empty)
        if (packSyncState is PackSyncUiState.Syncing || packSyncState is PackSyncUiState.Error || !hasAnyLocalContent) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (packSyncState is PackSyncUiState.Error) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(
                        1.dp,
                        if (packSyncState is PackSyncUiState.Error) MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                        else MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("home_pack_sync_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CloudSync,
                            contentDescription = null,
                            tint = if (packSyncState is PackSyncUiState.Error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = when (packSyncState) {
                                is PackSyncUiState.Syncing -> "अध्ययन पैक सिंक हो रहे हैं..."
                                is PackSyncUiState.Error -> packSyncState.message
                                else -> "नवीनतम अभ्यास प्रश्न व नोट्स डाउनलोड करने के लिए सिंक करें।"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        if (packSyncState !is PackSyncUiState.Syncing) {
                            TextButton(
                                onClick = onRetryPackSync,
                                modifier = Modifier.testTag("retry_pack_sync_button")
                            ) {
                                Text("सिंक करें")
                            }
                        }
                    }
                }
            }
        }

        // 2. Compact Single-Line User Stats Card + Daily Goal Progress
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CompactStatBlock(
                            label = "हल किए प्रश्न",
                            value = totalSolved.toString(),
                            modifier = Modifier.weight(1f)
                        )
                        CompactStatBlock(
                            label = "सटीकता",
                            value = "$accuracyPct%",
                            valueColor = if (accuracyPct >= 70) VijetaSuccess else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(0.9f)
                        )
                        CompactStatBlock(
                            label = "सुधारे गए",
                            value = "${revisionProgress.mistakeCorrectedCount}/${revisionProgress.totalMistakesTracked}",
                            modifier = Modifier.weight(0.9f)
                        )
                        TextButton(
                            onClick = { showAnalyticsDialog = true },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("open_analytics_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Analytics,
                                contentDescription = "विश्लेषण",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("विश्लेषण", maxLines = 1, softWrap = false)
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))

                    val safeGoal = dailyQuestionGoal.coerceAtLeast(1)
                    val goalFraction = (todaySolvedCount.toFloat() / safeGoal.toFloat()).coerceIn(0f, 1f)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "आज का लक्ष्य",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "$todaySolvedCount / $safeGoal प्रश्न",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (todaySolvedCount >= safeGoal) VijetaSuccess else MaterialTheme.colorScheme.primary
                            )
                        }
                        LinearProgressIndicator(
                            progress = { goalFraction },
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(4.dp)),
                            color = if (todaySolvedCount >= safeGoal) VijetaSuccess else MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceContainer
                        )
                    }
                }
            }
        }

        // 3. Horizontal Circular Quick-Action Icons
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                QuickActionCircle(
                    label = "दैनिक अभ्यास",
                    icon = Icons.Filled.PlayArrow,
                    tint = MaterialTheme.colorScheme.primary,
                    tag = "quick_action_daily",
                    onClick = onQuickActionDaily,
                    modifier = Modifier.weight(1f)
                )
                QuickActionCircle(
                    label = "गलत दोहराएं",
                    icon = Icons.Filled.Refresh,
                    tint = VijetaTertiary,
                    tag = "quick_action_mistakes",
                    onClick = { onStartMistakeRevision(selectedMistakeFilter) },
                    modifier = Modifier.weight(1f)
                )
                QuickActionCircle(
                    label = "नोट्स",
                    icon = Icons.Filled.MenuBook,
                    tint = MaterialTheme.colorScheme.secondary,
                    tag = "quick_action_notes",
                    onClick = onQuickActionNotes,
                    modifier = Modifier.weight(1f)
                )
                QuickActionCircle(
                    label = "फ्लैशकार्ड्स",
                    icon = Icons.Filled.Style,
                    tint = VijetaSuccess,
                    tag = "quick_action_flashcards",
                    onClick = onQuickActionFlashcards,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 4. Compact Continue Last Test Card (if unfinished)
        if (unfinishedAttempt != null) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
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
                                text = "पिछला टेस्ट जारी रखें",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Spacer(Modifier.height(2.dp))
                            val subTitle = Taxonomy.getSubjectTitleHi(unfinishedAttempt.subjectId)
                            Text(
                                text = "$subTitle • ${unfinishedAttempt.topicHi}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "उत्तरित: ${unfinishedAttempt.answers.size}/${unfinishedAttempt.questionIds.size} • शेष: ${unfinishedAttempt.remainingSeconds / 60} मि.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Button(
                            onClick = { onResumeAttempt(unfinishedAttempt) },
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.testTag("resume_last_test_button")
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("जारी रखें", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }

        // 4b. Weighted Full Mock Test Launcher
        item {
            var mockQCount by remember(targetExamProfile.defaultMockQuestions) {
                mutableStateOf(targetExamProfile.defaultMockQuestions)
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("full_mock_launcher_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "पूर्ण मॉडल टेस्ट (${targetExamProfile.shortBadgeHi})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            val posStr = Taxonomy.formatMarksValue(positiveMarks)
                            val negStr = Taxonomy.formatMarksValue(negativeMarks)
                            Text(
                                text = "सभी 6 विषयों का आधिकारिक भारांकित पैटर्न • +$posStr / -$negStr अंकन",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(50, 100, 150).forEach { count ->
                            FilterChip(
                                selected = mockQCount == count,
                                onClick = { mockQCount = count },
                                label = { Text("$count प्रश्न", maxLines = 1, softWrap = false) },
                                modifier = Modifier.testTag("full_mock_count_$count")
                            )
                        }
                    }

                    Button(
                        onClick = { onStartFullMock(mockQCount) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("start_full_mock_button")
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("पूर्ण मॉक शुरू करें ($mockQCount प्रश्न)", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // 5. Mistake Revision Quick Launch
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "गलत प्रश्न दोहराएं (Revise Mistakes)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (pendingMistakeCount > 0) {
                                    "पुनरावलोकन हेतु $pendingMistakeCount गलत प्रश्न उपलब्ध हैं"
                                } else {
                                    "अभ्यास में गलत हुए प्रश्न यहाँ स्वतः जुड़ेंगे"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer
                        ) {
                            Text(
                                text = "$pendingMistakeCount गलत",
                                style = MaterialTheme.typography.labelMedium,
                                color = VijetaTertiary,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MistakeFilter.entries.forEach { filter ->
                            FilterChip(
                                selected = selectedMistakeFilter == filter,
                                onClick = { selectedMistakeFilter = filter },
                                label = { Text(filter.labelHi, style = MaterialTheme.typography.labelMedium, maxLines = 1) }
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    OutlinedButton(
                        onClick = { onStartMistakeRevision(selectedMistakeFilter) },
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("start_mistake_revision_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("${selectedMistakeFilter.labelHi} का अभ्यास शुरू करें", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        // 6. Clean 2-Column Grid of the 6 Static GK Subjects (NO raw content counts!)
        item {
            Text(
                text = "राजस्थान GK विषय",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        val rows = subjectInventories.chunked(2)
        items(rows) { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rowItems.forEach { subject ->
                    SubjectTileCard(
                        subject = subject,
                        analytics = subjectAnalyticsMap[subject.subjectId],
                        onClick = { onSubjectClick(subject.subjectId) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (rowItems.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }

        // 7. Recent Test History (User's own attempts only)
        if (completedAttempts.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "हालिया परीक्षा परिणाम",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Icon(
                        imageVector = Icons.Outlined.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            items(completedAttempts.take(5)) { attempt ->
                val answered = (attempt.correctCount + attempt.incorrectCount).toInt()
                val acc = if (answered > 0) (attempt.correctCount.toInt() * 100) / answered else 0
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onOpenAttemptResult(attempt) }
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${Taxonomy.getSubjectTitleHi(attempt.subjectId)} — ${attempt.topicHi}",
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "सही: ${attempt.correctCount} • गलत: ${attempt.incorrectCount} • छोड़े: ${attempt.skippedCount}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "$acc%",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSearchDialog) {
        PracticeSearchDialog(
            onSearchTopics = onSearchTopics,
            onSearchMcqs = onSearchMcqs,
            onDismiss = { showSearchDialog = false },
            onSelectTopic = { sid, topicHi ->
                showSearchDialog = false
                onOpenTopicFromSearch(sid, topicHi)
            },
            onSelectMcq = { mcq ->
                showSearchDialog = false
                onPracticeMcqFromSearch(mcq)
            }
        )
    }

    if (showProfileDialog) {
        AlertDialog(
            onDismissRequest = { showProfileDialog = false },
            title = { Text("अभ्यर्थी प्रोफ़ाइल") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = userProfile?.displayName ?: "विजेता अभ्यर्थी",
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (!userProfile?.email.isNullOrBlank()) {
                        Text(
                            text = userProfile.email,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Text("कुल हल किए गए प्रश्न: $totalSolved", style = MaterialTheme.typography.bodyMedium)
                    Text("सही उत्तर: $totalCorrect ($accuracyPct%)", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "खाता भूमिका: ${if (isAdmin) "एडमिन (Admin)" else "अभ्यर्थी (Learner)"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showProfileDialog = false
                        onSignOut()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("साइन आउट")
                }
            },
            dismissButton = {
                TextButton(onClick = { showProfileDialog = false }) { Text("बंद करें") }
            }
        )
    }

    if (showAnalyticsDialog) {
        AlertDialog(
            onDismissRequest = { showAnalyticsDialog = false },
            title = { Text("प्रदर्शन एवं विषय विश्लेषण") },
            text = {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.height(360.dp).testTag("analytics_lazy_column")
                ) {
                    item {
                        Text(
                            text = "विषयवार सटीकता",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    items(subjectAnalytics) { sa ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(sa.titleHi, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                Text("${sa.accuracyPct}% (${sa.correct}/${sa.attempted})", style = MaterialTheme.typography.labelSmall)
                            }
                            LinearProgressIndicator(
                                progress = { sa.accuracyPct / 100f },
                                modifier = Modifier.fillMaxWidth().height(6.dp),
                                color = if (sa.accuracyPct >= 70) VijetaSuccess else MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceContainer
                            )
                        }
                    }

                    if (topicAnalytics.isNotEmpty()) {
                        item {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "कमजोर व अभ्यास किए गए टॉपिक",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        items(topicAnalytics.take(8)) { ta ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = ta.topicHi,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text("${ta.accuracyPct}%", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }

                    item {
                        Spacer(Modifier.height(6.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "पुनरावृत्ति प्रगति (Revision Progress)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "गलत प्रश्न सुधारे गए: ${revisionProgress.mistakeCorrectedCount} / ${revisionProgress.totalMistakesTracked} (${revisionProgress.mistakeRecoveryPct}%)",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "फ्लैशकार्ड याद हुए: ${revisionProgress.flashcardMasteredCount} • दोहराना शेष: ${revisionProgress.flashcardAgainCount}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAnalyticsDialog = false }) { Text("ठीक है") }
            }
        )
    }
}

@Composable
private fun CompactStatBlock(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.padding(end = 6.dp)) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = valueColor,
            maxLines = 1,
            softWrap = false
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun QuickActionCircle(
    label: String,
    icon: ImageVector,
    tint: Color,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 2.dp)
            .testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.size(52.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = tint,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SubjectTileCard(
    subject: SubjectInventory,
    analytics: SubjectAnalytics?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val icon = when (subject.subjectId) {
        "itihas" -> Icons.Filled.HistoryEdu
        "bhugol" -> Icons.Filled.Terrain
        "kala_sanskriti" -> Icons.Filled.Palette
        "rajvyavastha" -> Icons.Filled.AccountBalance
        "arthvyavastha" -> Icons.Filled.TrendingUp
        else -> Icons.Filled.Public
    }
    val hasAttempt = analytics != null && analytics.attempted > 0

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("subject_card_${subject.subjectId}")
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
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }

            Text(
                text = subject.shortTitleHi,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = subject.subtitleHi,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

            Text(
                text = if (hasAttempt) {
                    "सटीकता: ${analytics!!.accuracyPct}%"
                } else {
                    "अभ्यास शुरू करें"
                },
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = if (hasAttempt) VijetaSuccess else MaterialTheme.colorScheme.primary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun PracticeSearchDialog(
    onSearchTopics: suspend (String) -> List<TopicSearchRow>,
    onSearchMcqs: suspend (String) -> List<McqEntity>,
    onDismiss: () -> Unit,
    onSelectTopic: (subjectId: String, topicHi: String) -> Unit,
    onSelectMcq: (McqEntity) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var topicResults by remember { mutableStateOf<List<TopicSearchRow>>(emptyList()) }
    var mcqResults by remember { mutableStateOf<List<McqEntity>>(emptyList()) }

    LaunchedEffect(query) {
        if (query.trim().length >= 2) {
            topicResults = onSearchTopics(query)
            mcqResults = onSearchMcqs(query)
        } else {
            topicResults = emptyList()
            mcqResults = emptyList()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("टॉपिक व अभ्यास प्रश्न खोजें") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("जैसे कालीबंगा, अरावली, मेवाड़...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "साफ करें")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("home_search_input")
                )

                LazyColumn(
                    modifier = Modifier.height(280.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (query.trim().length < 2) {
                        item {
                            Text(
                                text = "खोजने के लिए कम से कम 2 अक्षर लिखें।",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else if (topicResults.isEmpty() && mcqResults.isEmpty()) {
                        item {
                            Text(
                                text = "कोई मिलता हुआ टॉपिक या प्रश्न नहीं मिला।",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        if (topicResults.isNotEmpty()) {
                            item {
                                Text(
                                    text = "प्रकरण (Topics)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            items(topicResults) { t ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onSelectTopic(t.subjectId, t.topicHi) }
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text(t.topicHi, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(Taxonomy.getSubjectTitleHi(t.subjectId), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }

                        if (mcqResults.isNotEmpty()) {
                            item {
                                Text(
                                    text = "अभ्यास प्रश्न",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            items(mcqResults.take(12), key = { it.id }) { m ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onSelectMcq(m) }
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text(m.questionHi, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        Text("${Taxonomy.getSubjectTitleHi(m.subjectId)} • ${m.topicHi}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("बंद करें") }
        }
    )
}
