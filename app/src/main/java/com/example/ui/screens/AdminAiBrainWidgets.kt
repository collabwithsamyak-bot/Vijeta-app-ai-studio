package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.remote.AiExamJob
import com.example.data.remote.AiPatternBlueprint
import com.example.ui.theme.VijetaError
import com.example.ui.theme.VijetaErrorContainer
import com.example.ui.theme.VijetaSuccess

@Composable
fun BlueprintComparisonCard(
    oldBlueprint: AiPatternBlueprint,
    newBlueprint: AiPatternBlueprint,
    candidateBlueprints: List<AiPatternBlueprint>,
    onSelectCandidate: (AiPatternBlueprint) -> Unit,
    onApproveNew: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth().testTag("blueprint_comparison_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.CompareArrows, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = "ब्लूप्रिंट तुलना: पुराना v${oldBlueprint.version} बनाम नया v${newBlueprint.version}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (candidateBlueprints.size > 1) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    candidateBlueprints.forEach { bp ->
                        FilterChip(
                            selected = bp.id == newBlueprint.id,
                            onClick = { onSelectCandidate(bp) },
                            label = { Text("v${bp.version} (${bp.examYear})") }
                        )
                    }
                }
            }

            CompareMetricRow("सीधे तथ्य", "${oldBlueprint.directFactualPct}%", "${newBlueprint.directFactualPct}%")
            CompareMetricRow("कथन आधारित", "${oldBlueprint.statementBasedPct}%", "${newBlueprint.statementBasedPct}%")
            CompareMetricRow("कथन-कारण", "${oldBlueprint.assertionReasonPct}%", "${newBlueprint.assertionReasonPct}%")
            CompareMetricRow("सुमेलित कीजिए", "${oldBlueprint.matchFollowingPct}%", "${newBlueprint.matchFollowingPct}%")
            CompareMetricRow("कालानुक्रम", "${oldBlueprint.chronologicalPct}%", "${newBlueprint.chronologicalPct}%")
            CompareMetricRow(
                "कठिनाई (सरल/मध्यम/कठिन)",
                "${oldBlueprint.easyPct}/${oldBlueprint.mediumPct}/${oldBlueprint.hardPct}%",
                "${newBlueprint.easyPct}/${newBlueprint.mediumPct}/${newBlueprint.hardPct}%"
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Text("पुराना भारांक: ${oldBlueprint.topicWeightage}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("नया भारांक: ${newBlueprint.topicWeightage}", style = MaterialTheme.typography.bodySmall)
            Text("नए ट्रैप पैटर्न: ${newBlueprint.trapPatterns}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            if (newBlueprint.status != "APPROVED") {
                Button(
                    onClick = onApproveNew,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("approve_compared_blueprint_button")
                ) {
                    Text("समीक्षा उपरांत नया ब्लूप्रिंट v${newBlueprint.version} सक्रिय करें")
                }
            }
        }
    }
}

@Composable
private fun CompareMetricRow(label: String, oldVal: String, newVal: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1.3f))
        Text(oldVal, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.7f))
        Text("→", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        Text(newVal, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(0.7f))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BlueprintVersionCard(
    bp: AiPatternBlueprint,
    onApprove: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (bp.status == "APPROVED") 1.5.dp else 1.dp,
            color = if (bp.status == "APPROVED") VijetaSuccess else MaterialTheme.colorScheme.outline
        ),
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
                    text = "ब्लूप्रिंट v${bp.version} • ${bp.examName} (${bp.examYear})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                StatusPill(
                    label = when (bp.status) {
                        "APPROVED" -> "सक्रिय (ACTIVE)"
                        "ARCHIVED" -> "संग्रहीत"
                        else -> "अनुमोदन शेष"
                    },
                    isSuccess = bp.status == "APPROVED"
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SmallMetricChip("सीधे तथ्य: ${bp.directFactualPct}%")
                SmallMetricChip("कथन: ${bp.statementBasedPct}%")
                SmallMetricChip("कथन-कारण: ${bp.assertionReasonPct}%")
                SmallMetricChip("सुमेलन: ${bp.matchFollowingPct}%")
                SmallMetricChip("कालानुक्रम: ${bp.chronologicalPct}%")
                SmallMetricChip("कठिनाई: ${bp.easyPct}/${bp.mediumPct}/${bp.hardPct}%")
            }

            if (bp.difficultySummary.isNotBlank()) {
                Text("कठिनाई विश्लेषण: ${bp.difficultySummary}", style = MaterialTheme.typography.bodySmall)
            }
            if (bp.topicWeightage.isNotBlank()) {
                Text("टॉपिक भारांक: ${bp.topicWeightage}", style = MaterialTheme.typography.bodySmall)
            }
            if (bp.trapPatterns.isNotBlank()) {
                Text(
                    text = "ट्रैप पैटर्न: ${bp.trapPatterns}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (bp.repeatedConcepts.isNotBlank()) {
                Text(
                    text = "पुनरावृत्त अवधारणाएँ: ${bp.repeatedConcepts}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (bp.confidenceLevel.isNotBlank()) {
                Text(
                    text = "विश्वास स्तर: ${bp.confidenceLevel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (bp.status != "APPROVED") {
                Button(
                    onClick = onApprove,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("activate_blueprint_${bp.id}")
                ) {
                    Text("ब्लूप्रिंट सक्रिय करें")
                }
            }
        }
    }
}

@Composable
fun AiExamJobCard(
    job: AiExamJob,
    onRetry: () -> Unit
) {
    var showFailureLog by remember { mutableStateOf(false) }
    val isActive = job.status == "QUEUED" || job.status == "PROCESSING"
    val isSuccess = job.status == "COMPLETED" || job.status == "REVIEW_REQUIRED"

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (job.status == "FAILED") VijetaError.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline
        ),
        modifier = Modifier.fillMaxWidth().testTag("ai_job_card_${job.id}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${job.examName} (${job.examYear}) • ${job.inputType}",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "स्थिति: ${job.status} • प्रयास #${job.attemptCount} • प्रश्न: ${job.extractedCount}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (job.status == "FAILED") VijetaError else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(label = "${job.progressPct}%", isSuccess = isSuccess)
            }

            if (job.stageMessage.isNotBlank()) {
                Text(
                    text = job.stageMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (isActive) {
                LinearProgressIndicator(
                    progress = { (job.progressPct.coerceIn(0L, 100L) / 100f) },
                    modifier = Modifier.fillMaxWidth().height(4.dp)
                )
            }

            if (!job.errorMessage.isNullOrBlank()) {
                Surface(shape = RoundedCornerShape(6.dp), color = VijetaErrorContainer) {
                    Text(
                        text = job.errorMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = VijetaError,
                        modifier = Modifier.fillMaxWidth().padding(8.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (job.failureLog.isNotBlank()) {
                    TextButton(
                        onClick = { showFailureLog = !showFailureLog },
                        modifier = Modifier.testTag("toggle_failure_log_${job.id}")
                    ) {
                        Text(if (showFailureLog) "विफलता लॉग छिपाएँ" else "विफलता लॉग देखें")
                    }
                } else {
                    Spacer(Modifier.width(1.dp))
                }

                if (job.status == "FAILED") {
                    OutlinedButton(
                        onClick = onRetry,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.height(48.dp).testTag("retry_ai_job_${job.id}")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("पुनः प्रयास (Retry)")
                    }
                }
            }

            if (showFailureLog && job.failureLog.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Text(
                        text = job.failureLog,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.fillMaxWidth().padding(8.dp)
                    )
                }
            }
        }
    }
}
