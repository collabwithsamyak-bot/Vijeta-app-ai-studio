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
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.Taxonomy
import com.example.data.local.SubjectInventory
import com.example.data.remote.MistakeRecord
import com.example.data.remote.QuizAttempt
import com.example.data.remote.UserProfile
import com.example.ui.theme.VijetaSuccess
import com.example.ui.theme.VijetaTertiary
import com.example.ui.viewmodel.MistakeFilter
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
    onResumeAttempt: (QuizAttempt) -> Unit,
    onStartMistakeRevision: (MistakeFilter) -> Unit,
    onSubjectClick: (String) -> Unit,
    onOpenAttemptResult: (QuizAttempt) -> Unit,
    onOpenAdmin: () -> Unit,
    onSignOut: () -> Unit
) {
    var selectedMistakeFilter by remember { mutableStateOf(MistakeFilter.ALL) }
    var showProfileDialog by remember { mutableStateOf(false) }
    var showAnalyticsDialog by remember { mutableStateOf(false) }

    val totalSolved = userProfile?.totalSolved?.toInt() ?: 0
    val totalCorrect = userProfile?.totalCorrect?.toInt() ?: 0
    val accuracyPct = if (totalSolved > 0) (totalCorrect * 100) / totalSolved else 0
    val pendingMistakeCount = mistakes.count { it.status == "WRONG" }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("home_lazy_column"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Top Branding + Profile + Compact Stats
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "विजेता (VIJETA)",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "कम समय में बेहतर तैयारी।",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (isAdmin) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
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
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                            }
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .clickable { showProfileDialog = true }
                                    .testTag("profile_button")
                            ) {
                                val photo = userProfile?.photoUrl.orEmpty()
                                if (photo.isNotBlank()) {
                                    AsyncImage(
                                        model = photo,
                                        contentDescription = "उपयोगकर्ता प्रोफ़ाइल",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Outlined.Person,
                                            contentDescription = "उपयोगकर्ता प्रोफ़ाइल",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Spacer(Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CompactStatBlock(
                            label = "हल किए गए प्रश्न",
                            value = totalSolved.toString(),
                            modifier = Modifier.weight(1f)
                        )
                        CompactStatBlock(
                            label = "सटीकता (Accuracy)",
                            value = "$accuracyPct%",
                            modifier = Modifier.weight(1f)
                        )
                        CompactStatBlock(
                            label = "पुनरावृत्ति सुधार",
                            value = "${revisionProgress.mistakeCorrectedCount}/${revisionProgress.totalMistakesTracked}",
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = { showAnalyticsDialog = true },
                            modifier = Modifier.testTag("open_analytics_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Analytics,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("विश्लेषण")
                        }
                    }
                }
            }
        }

        // 2. Continue Last Test (if unfinished)
        if (unfinishedAttempt != null) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "अपना पिछला टेस्ट जारी रखें",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Spacer(Modifier.height(4.dp))
                            val subTitle = Taxonomy.getSubjectTitleHi(unfinishedAttempt.subjectId)
                            Text(
                                text = "$subTitle • ${unfinishedAttempt.topicHi}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "उत्तरित: ${unfinishedAttempt.answers.size}/${unfinishedAttempt.questionIds.size} • शेष समय: ${unfinishedAttempt.remainingSeconds / 60} मि.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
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
                            Text("जारी रखें")
                        }
                    }
                }
            }
        }

        // 3. Mistake Revision Quick Launch
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "गलत प्रश्न दोहराएं",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (pendingMistakeCount > 0) {
                                    "पुनरावलोकन हेतु $pendingMistakeCount गलत प्रश्न संकलित हैं"
                                } else {
                                    "अभ्यास के दौरान गलत हुए प्रश्न यहाँ स्वतः जुड़ेंगे"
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
                                label = { Text(filter.labelHi, style = MaterialTheme.typography.labelMedium) }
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
                        Text("${selectedMistakeFilter.labelHi} का अभ्यास शुरू करें")
                    }
                }
            }
        }

        // 4. Six Subjects 2-column Grid with live DB counts
        item {
            Text(
                text = "राजस्थान GK विषय (6 प्रमुख खंड)",
                style = MaterialTheme.typography.titleMedium,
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
                    SubjectInventoryCard(
                        subject = subject,
                        onClick = { onSubjectClick(subject.subjectId) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (rowItems.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }

        // 5. Recent Test History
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
                                color = MaterialTheme.colorScheme.onSurfaceVariant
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
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SubjectInventoryCard(
    subject: SubjectInventory,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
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
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = subject.shortTitleHi,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = subject.subtitleHi,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                CountLine("नोट्स", subject.notesCount)
                CountLine("फ्लैशकार्ड", subject.flashcardsCount)
                CountLine("MCQ", subject.mcqsCount)
            }
        }
    }
}

@Composable
private fun CountLine(label: String, count: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("$count", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
    }
}
