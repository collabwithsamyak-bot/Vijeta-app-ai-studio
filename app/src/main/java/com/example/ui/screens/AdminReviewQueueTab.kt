package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.Taxonomy
import com.example.data.remote.AiReviewItem
import com.example.ui.theme.VijetaError
import com.example.ui.theme.VijetaSuccess
import com.example.ui.theme.VijetaTertiary
import com.example.ui.theme.VijetaTertiaryContainer
import com.example.ui.viewmodel.AdminViewModel

@Composable
fun AdminReviewQueueTab(
    adminViewModel: AdminViewModel,
    reviewQueue: List<AiReviewItem>
) {
    AdminReviewQueueContent(
        reviewQueue = reviewQueue,
        onApproveItem = { item, title, content, topic, question, options, correctIdx, explanation ->
            adminViewModel.approveReviewItem(
                item = item,
                editedTitleHi = title,
                editedContentHi = content,
                editedTopicHi = topic,
                editedQuestionHi = question,
                editedOptionsHi = options,
                editedCorrectIndex = correctIdx,
                editedExplanationHi = explanation
            )
        },
        onRejectItem = { itemId -> adminViewModel.rejectReviewItem(itemId) }
    )
}

@Composable
fun AdminReviewQueueContent(
    reviewQueue: List<AiReviewItem>,
    onApproveItem: (
        item: AiReviewItem,
        editedTitleHi: String?,
        editedContentHi: String?,
        editedTopicHi: String?,
        editedQuestionHi: String?,
        editedOptionsHi: List<String>?,
        editedCorrectIndex: Int?,
        editedExplanationHi: String?
    ) -> Unit,
    onRejectItem: (String) -> Unit
) {
    var statusFilter by remember { mutableStateOf("PENDING") }
    var editingItem by remember { mutableStateOf<AiReviewItem?>(null) }

    val filtered = remember(reviewQueue, statusFilter) {
        reviewQueue.filter { it.status == statusFilter }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("PENDING" to "लंबित", "APPROVED" to "स्वीकृत", "REJECTED" to "अस्वीकृत").forEach { (code, label) ->
                val count = reviewQueue.count { it.status == code }
                FilterChip(
                    selected = statusFilter == code,
                    onClick = { statusFilter = code },
                    label = { Text("$label ($count)") },
                    modifier = Modifier.testTag("review_filter_$code")
                )
            }
        }

        if (filtered.isEmpty()) {
            AdminEmptyBox("इस श्रेणी में कोई समीक्षा आइटम नहीं है।")
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().testTag("review_queue_lazy_column"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(filtered, key = { it.id }) { item ->
                    ReviewQueueCard(
                        item = item,
                        onEdit = { editingItem = item },
                        onApprove = {
                            onApproveItem(item, null, null, null, null, null, null, null)
                        },
                        onReject = { onRejectItem(item.id) }
                    )
                }
            }
        }
    }

    if (editingItem != null) {
        EditReviewItemDialog(
            item = editingItem!!,
            onDismiss = { editingItem = null },
            onSaveAndApprove = { t, c, topic, q, opts, ci, exp ->
                onApproveItem(editingItem!!, t, c, topic, q, opts, ci, exp)
                editingItem = null
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReviewQueueCard(
    item: AiReviewItem,
    onEdit: () -> Unit,
    onApprove: () -> Unit,
    onReject: () -> Unit
) {
    val requiresManualVerification = item.itemType != "NOTE_GAP" &&
        (item.uncertain || item.correctIndex == null || item.correctIndex !in 0L..3L)

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (requiresManualVerification) VijetaTertiary else MaterialTheme.colorScheme.outline
        ),
        modifier = Modifier.fillMaxWidth().testTag("review_item_card_${item.id}")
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
                    text = "${item.itemType} • ${Taxonomy.getSubjectTitleHi(item.subjectId)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                if (requiresManualVerification) {
                    Surface(shape = RoundedCornerShape(6.dp), color = VijetaTertiaryContainer) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Filled.Warning, contentDescription = null, tint = VijetaTertiary, modifier = Modifier.size(14.dp))
                            Text("सत्यापन आवश्यक", style = MaterialTheme.typography.labelSmall, color = VijetaTertiary)
                        }
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (item.topicHi.isNotBlank()) SmallMetricChip("टॉपिक: ${item.topicHi}")
                if (!item.pageRef.isNullOrBlank()) SmallMetricChip("संदर्भ: ${item.pageRef}")
                if (!item.questionType.isNullOrBlank()) SmallMetricChip("प्रकार: ${item.questionType}")
                if (item.itemType == "NOTE_GAP") SmallMetricChip("परीक्षा नोट्स गैप")
                if (item.sourceNoteIds.isNotEmpty()) SmallMetricChip("स्रोत नोट्स: ${item.sourceNoteIds.size}")
            }

            if (item.itemType == "NOTE_GAP") {
                Text(item.titleHi.orEmpty(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(item.contentHi.orEmpty(), style = MaterialTheme.typography.bodySmall)
                if (!item.examSource.isNullOrBlank()) {
                    Text(
                        text = "स्रोत: ${item.examSource} (मूल नोट्स सुरक्षित)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Text(item.questionHi.orEmpty(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                item.optionsHi.forEachIndexed { idx, opt ->
                    val isRight = !requiresManualVerification && idx == (item.correctIndex?.toInt() ?: -1)
                    Text(
                        text = "${idx + 1}. $opt ${if (isRight) "✓" else ""}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isRight) VijetaSuccess else MaterialTheme.colorScheme.onSurface,
                        fontWeight = if (isRight) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
                if (!item.explanationHi.isNullOrBlank()) {
                    Text(
                        text = "व्याख्या: ${item.explanationHi}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (item.status == "PENDING") {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onEdit,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("edit_review_${item.id}")
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("संपादित", style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = onReject,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = VijetaError),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("reject_review_${item.id}")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("अस्वीकृत", style = MaterialTheme.typography.labelMedium)
                    }
                    if (requiresManualVerification) {
                        Button(
                            onClick = onEdit,
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = VijetaTertiary, contentColor = Color.White),
                            modifier = Modifier.weight(1.2f).height(48.dp).testTag("verify_review_${item.id}")
                        ) {
                            Icon(Icons.Filled.Warning, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("सत्यापित करें", style = MaterialTheme.typography.labelMedium)
                        }
                    } else {
                        Button(
                            onClick = onApprove,
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = VijetaSuccess, contentColor = Color.White),
                            modifier = Modifier.weight(1.2f).height(48.dp).testTag("approve_review_${item.id}")
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("प्रकाशित", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditReviewItemDialog(
    item: AiReviewItem,
    onDismiss: () -> Unit,
    onSaveAndApprove: (
        titleHi: String?,
        contentHi: String?,
        topicHi: String?,
        questionHi: String?,
        optionsHi: List<String>?,
        correctIndex: Int?,
        explanationHi: String?
    ) -> Unit
) {
    var topicHi by remember { mutableStateOf(item.topicHi) }
    var titleHi by remember { mutableStateOf(item.titleHi.orEmpty()) }
    var contentHi by remember { mutableStateOf(item.contentHi.orEmpty()) }
    var questionHi by remember { mutableStateOf(item.questionHi.orEmpty()) }
    var opt0 by remember { mutableStateOf(item.optionsHi.getOrElse(0) { "" }) }
    var opt1 by remember { mutableStateOf(item.optionsHi.getOrElse(1) { "" }) }
    var opt2 by remember { mutableStateOf(item.optionsHi.getOrElse(2) { "" }) }
    var opt3 by remember { mutableStateOf(item.optionsHi.getOrElse(3) { "" }) }
    val initialCi = if (item.uncertain || (item.correctIndex ?: -1L) !in 0L..3L) {
        -1
    } else {
        item.correctIndex!!.toInt()
    }
    var correctIdx by remember { mutableIntStateOf(initialCi) }
    var explanationHi by remember { mutableStateOf(item.explanationHi.orEmpty()) }

    val canPublish = if (item.itemType == "NOTE_GAP") {
        titleHi.isNotBlank() && contentHi.isNotBlank() && topicHi.isNotBlank()
    } else {
        questionHi.isNotBlank() &&
            opt0.isNotBlank() && opt1.isNotBlank() && opt2.isNotBlank() && opt3.isNotBlank() &&
            correctIdx in 0..3
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("संपादन, सत्यापन व प्रकाशन") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = topicHi, onValueChange = { topicHi = it }, label = { Text("टॉपिक") })
                if (item.itemType == "NOTE_GAP") {
                    OutlinedTextField(value = titleHi, onValueChange = { titleHi = it }, label = { Text("नए तथ्य का शीर्षक") })
                    OutlinedTextField(value = contentHi, onValueChange = { contentHi = it }, label = { Text("नया तथ्य व व्याख्या") }, minLines = 4)
                } else {
                    if (correctIdx !in 0..3) {
                        Surface(shape = RoundedCornerShape(6.dp), color = VijetaTertiaryContainer) {
                            Text(
                                text = "आधिकारिक उत्तर अज्ञात है — कृपया नीचे सही विकल्प (1-4) चुनें।",
                                style = MaterialTheme.typography.labelSmall,
                                color = VijetaTertiary,
                                modifier = Modifier.fillMaxWidth().padding(8.dp)
                            )
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        (0..3).forEach { i ->
                            FilterChip(
                                selected = correctIdx == i,
                                onClick = { correctIdx = i },
                                label = { Text("सही: ${i + 1}") },
                                modifier = Modifier.testTag("dialog_select_answer_$i")
                            )
                        }
                    }
                    OutlinedTextField(value = questionHi, onValueChange = { questionHi = it }, label = { Text("प्रश्न") }, minLines = 2)
                    OutlinedTextField(value = opt0, onValueChange = { opt0 = it }, label = { Text("विकल्प 1") })
                    OutlinedTextField(value = opt1, onValueChange = { opt1 = it }, label = { Text("विकल्प 2") })
                    OutlinedTextField(value = opt2, onValueChange = { opt2 = it }, label = { Text("विकल्प 3") })
                    OutlinedTextField(value = opt3, onValueChange = { opt3 = it }, label = { Text("विकल्प 4") })
                    OutlinedTextField(value = explanationHi, onValueChange = { explanationHi = it }, label = { Text("व्याख्या") }, minLines = 2)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (item.itemType == "NOTE_GAP") {
                        onSaveAndApprove(titleHi, contentHi, topicHi, null, null, null, null)
                    } else {
                        onSaveAndApprove(null, null, topicHi, questionHi, listOf(opt0, opt1, opt2, opt3), correctIdx, explanationHi)
                    }
                },
                enabled = canPublish,
                modifier = Modifier.testTag("dialog_save_and_approve_button")
            ) {
                Text("सहेजें व प्रकाशित करें")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("रद्द करें") }
        }
    )
}
