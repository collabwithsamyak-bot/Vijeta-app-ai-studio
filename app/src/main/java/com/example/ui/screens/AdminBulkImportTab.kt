package com.example.ui.screens

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.Taxonomy
import com.example.data.local.ImportBatchEntity
import com.example.data.local.ImportJobEntity
import com.example.data.local.ImportType
import com.example.data.local.ValidationPreview
import com.example.ui.theme.VijetaError
import com.example.ui.theme.VijetaErrorContainer
import com.example.ui.theme.VijetaSuccess
import com.example.ui.theme.VijetaTertiary
import com.example.ui.theme.VijetaTertiaryContainer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AdminBulkImportTab(
    isAnalyzing: Boolean,
    readingProgress: Float,
    readingFilename: String,
    readingFileSizeBytes: Long,
    validationPreview: ValidationPreview?,
    isImporting: Boolean,
    activeImportJob: ImportJobEntity?,
    activeImportBatches: List<ImportBatchEntity>,
    recoverableJobs: List<ImportJobEntity>,
    importJobs: List<ImportJobEntity>,
    initialReplaceMode: Boolean = false,
    onPickJson: (uri: Uri, filename: String, fileSize: Long, type: ImportType, batchSize: Int) -> Unit,
    onStartImport: (skipDuplicates: Boolean, replaceCollection: Boolean, replaceSubjectId: String?, allowDuplicateOverride: Boolean) -> Unit,
    onPauseImport: () -> Unit,
    onResumeJob: (ImportJobEntity, retryFailedOnly: Boolean) -> Unit,
    onDownloadJobErrorReport: (ImportJobEntity, onReady: (String, String) -> Unit) -> Unit,
    onDownloadPreviewErrorReport: (ValidationPreview, onReady: (String, String) -> Unit) -> Unit,
    onCancelPreview: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var selectedType by remember { mutableStateOf(ImportType.MCQS) }
    var selectedBatchSize by remember { mutableIntStateOf(400) }
    var skipDuplicates by remember { mutableStateOf(true) }
    var replaceMode by remember(initialReplaceMode) { mutableStateOf(initialReplaceMode) }
    var replaceSubjectId by remember { mutableStateOf<String?>(null) }
    var confirmReplaceAndDuplicateDialog by remember { mutableStateOf(false) }

    // Pending error report text awaiting Save-As URI from CreateDocument
    var pendingCsvContent by remember { mutableStateOf<String?>(null) }
    val saveReportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        val content = pendingCsvContent
        pendingCsvContent = null
        if (uri != null && content != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(content.toByteArray(Charsets.UTF_8))
                }
            }
        }
    }

    val docLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val (filename, size) = resolveFileMeta(context, uri)
            val inferredType = inferImportTypeFromFilename(filename) ?: selectedType
            selectedType = inferredType
            onPickJson(uri, filename, size, inferredType, selectedBatchSize)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("bulk_import_lazy_column"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Recoverable / Interrupted Jobs Banner (Server restart or refresh recovery)
        if (recoverableJobs.isNotEmpty() && !isImporting) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = VijetaTertiaryContainer,
                    border = BorderStroke(1.dp, VijetaTertiary.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "पुनः प्राप्ति योग्य अधूरे इम्पोर्ट (${recoverableJobs.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = VijetaTertiary,
                            fontWeight = FontWeight.Bold
                        )
                        recoverableJobs.take(3).forEach { job ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${job.filename} (${formatByteSize(job.fileSizeBytes)})",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "स्थिति: ${job.status} • बैच ${job.currentBatch}/${job.totalBatches} • सहेजे गए: ${job.importedCount}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        onResumeJob(job, job.status == "PARTIAL_FAILURE" || job.status == "FAILED")
                                    },
                                    modifier = Modifier.testTag("resume_job_${job.id}")
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = if (job.status == "PARTIAL_FAILURE" || job.status == "FAILED") "पुनः प्रयास" else "जारी रखें",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Stage 1 Card: Pick file & Read progress
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("चरण 1: फ़ाइल चुनें (notes.json / flashcard.json / mcq_classified.json)", style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ImportType.entries.forEach { t ->
                            FilterChip(
                                selected = selectedType == t,
                                onClick = { selectedType = t },
                                label = { Text(t.labelHi) },
                                modifier = Modifier.testTag("import_type_${t.name}")
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("बैच आकार:", style = MaterialTheme.typography.labelMedium)
                        listOf(300, 400, 500).forEach { sz ->
                            FilterChip(
                                selected = selectedBatchSize == sz,
                                onClick = { selectedBatchSize = sz },
                                label = { Text("$sz") },
                                modifier = Modifier.testTag("batch_size_$sz")
                            )
                        }
                    }

                    Button(
                        onClick = { docLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        enabled = !isAnalyzing && !isImporting,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pick_json_file_button")
                    ) {
                        Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("बड़ी JSON फ़ाइल चुनें (7–8+ MB समर्थित)")
                    }

                    if (isAnalyzing) {
                        val sizeStr = if (readingFileSizeBytes > 0) " (${formatByteSize(readingFileSizeBytes)})" else ""
                        Text(
                            text = "चरण 1-2: $readingFilename$sizeStr स्ट्रीम और सत्यापित हो रहा है (${(readingProgress * 100).toInt()}%)...",
                            style = MaterialTheme.typography.bodySmall
                        )
                        LinearProgressIndicator(
                            progress = { readingProgress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(6.dp)
                        )
                    }
                }
            }
        }

        // Stage 2 & 3 Preview Card
        if (validationPreview != null) {
            item {
                StageValidationAndDuplicateCard(
                    preview = validationPreview,
                    skipDuplicates = skipDuplicates,
                    replaceMode = replaceMode,
                    replaceSubjectId = replaceSubjectId,
                    isImporting = isImporting,
                    onToggleSkipDuplicates = { skipDuplicates = it },
                    onToggleReplaceMode = { replaceMode = it },
                    onSelectReplaceSubject = { replaceSubjectId = it },
                    onCopyErrors = {
                        clipboard.setText(AnnotatedString(validationPreview.validationErrors.joinToString("\n")))
                    },
                    onDownloadErrors = {
                        onDownloadPreviewErrorReport(validationPreview) { suggestedName, csv ->
                            pendingCsvContent = csv
                            saveReportLauncher.launch(suggestedName)
                        }
                    },
                    onCancel = onCancelPreview,
                    onRequestImport = {
                        if (replaceMode || !validationPreview.duplicateFileWarning.isNullOrBlank()) {
                            confirmReplaceAndDuplicateDialog = true
                        } else {
                            onStartImport(skipDuplicates, false, null, false)
                        }
                    }
                )
            }
        }

        // Stage 4 Live Batch Progress Card
        if (activeImportJob != null && (isImporting || activeImportJob.status == "PAUSED" || activeImportJob.status == "PARTIAL_FAILURE")) {
            item {
                Stage4ServerImportProgressCard(
                    job = activeImportJob,
                    batches = activeImportBatches,
                    isImporting = isImporting,
                    onPause = onPauseImport,
                    onResume = { onResumeJob(activeImportJob, activeImportJob.status == "PARTIAL_FAILURE") }
                )
            }
        }

        // Upload History
        item {
            Text("अपलोड इतिहास (Upload History • ${importJobs.size})", style = MaterialTheme.typography.titleMedium)
        }

        if (importJobs.isEmpty()) {
            item {
                AdminEmptyBox("अभी तक कोई बल्क JSON इम्पोर्ट नहीं किया गया है।")
            }
        } else {
            items(importJobs, key = { it.id }) { job ->
                UploadHistoryCard(
                    job = job,
                    isImporting = isImporting,
                    onResumeOrRetry = {
                        onResumeJob(job, job.status == "PARTIAL_FAILURE" || job.status == "FAILED")
                    },
                    onDownloadReport = {
                        onDownloadJobErrorReport(job) { suggestedName, csv ->
                            pendingCsvContent = csv
                            saveReportLauncher.launch(suggestedName)
                        }
                    }
                )
            }
        }
    }

    if (confirmReplaceAndDuplicateDialog && validationPreview != null) {
        val dupMsg = validationPreview.duplicateFileWarning
        val replaceTarget = if (replaceSubjectId == null) "सभी विषय" else Taxonomy.getSubjectTitleHi(replaceSubjectId!!)
        AlertDialog(
            onDismissRequest = { confirmReplaceAndDuplicateDialog = false },
            title = {
                Text(if (replaceMode) "संग्रह प्रतिस्थापन (Replace Collection)?" else "डुप्लिकेट फ़ाइल चेतावनी")
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (!dupMsg.isNullOrBlank()) {
                        Text(dupMsg, color = VijetaTertiary, style = MaterialTheme.typography.bodySmall)
                    }
                    if (replaceMode) {
                        Text(
                            "यह क्रिया $replaceTarget के मौजूदा ${validationPreview.importType.labelHi} हटाकर नए ${validationPreview.validCount} रिकॉर्ड लागू करेगी।",
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
                        Text(
                            "क्या आप वाकई इस फ़ाइल को दोबारा इम्पोर्ट करना चाहते हैं?",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmReplaceAndDuplicateDialog = false
                        onStartImport(skipDuplicates, replaceMode, if (replaceMode) replaceSubjectId else null, true)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (replaceMode) VijetaError else MaterialTheme.colorScheme.primary
                    )
                ) {
                    Text("पुष्टि करें व इम्पोर्ट शुरू करें")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmReplaceAndDuplicateDialog = false }) { Text("रद्द करें") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StageValidationAndDuplicateCard(
    preview: ValidationPreview,
    skipDuplicates: Boolean,
    replaceMode: Boolean,
    replaceSubjectId: String?,
    isImporting: Boolean,
    onToggleSkipDuplicates: (Boolean) -> Unit,
    onToggleReplaceMode: (Boolean) -> Unit,
    onSelectReplaceSubject: (String?) -> Unit,
    onCopyErrors: () -> Unit,
    onDownloadErrors: () -> Unit,
    onCancel: () -> Unit,
    onRequestImport: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "चरण 2–3: सत्यापन एवं डुप्लिकेट जांच",
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = "फ़ाइल: ${preview.filename} • आकार: ${formatByteSize(preview.fileSizeBytes)}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "SHA-256: ${preview.sha256Checksum.take(20)}...",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "मिले रिकॉर्ड: ${preview.detectedRecords} • मान्य: ${preview.validCount} • अमान्य: ${preview.invalidCount} • बैच (${preview.batchSize}/बैच): ${preview.totalBatches}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "डेटाबेस में मौजूदा संग्रह: ${preview.totalCollectionRecords} • मिलान करने वाले रिकॉर्ड: ${preview.existingRecordsCount}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (preview.subjectDistribution.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    preview.subjectDistribution.forEach { (sid, cnt) ->
                        SmallMetricChip("${Taxonomy.getSubject(sid)?.shortTitleHi ?: sid}: $cnt")
                    }
                }
            }

            if (!preview.duplicateFileWarning.isNullOrBlank()) {
                Surface(shape = RoundedCornerShape(8.dp), color = VijetaTertiaryContainer) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Warning, contentDescription = null, tint = VijetaTertiary)
                        Text(preview.duplicateFileWarning, style = MaterialTheme.typography.bodySmall, color = VijetaTertiary)
                    }
                }
            }

            if (preview.importType == ImportType.MCQS) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "डुप्लिकेट प्रश्न छोड़ें (मिले: ${preview.duplicateStemCount})",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = skipDuplicates,
                        onCheckedChange = onToggleSkipDuplicates,
                        modifier = Modifier.testTag("skip_duplicates_switch")
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp), tint = VijetaError)
                    Text(
                        text = "मौजूदा संग्रह बदलें (Replace Collection)",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Switch(
                    checked = replaceMode,
                    onCheckedChange = onToggleReplaceMode,
                    modifier = Modifier.testTag("replace_collection_switch")
                )
            }

            if (replaceMode) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = replaceSubjectId == null,
                        onClick = { onSelectReplaceSubject(null) },
                        label = { Text("सभी विषय बदलें") }
                    )
                    Taxonomy.SUBJECTS.forEach { s ->
                        FilterChip(
                            selected = replaceSubjectId == s.id,
                            onClick = { onSelectReplaceSubject(s.id) },
                            label = { Text(s.shortTitleHi) }
                        )
                    }
                }
            }

            if (preview.validationErrors.isNotEmpty() || preview.invalidCount > 0) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = VijetaErrorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("त्रुटि विवरण (${preview.invalidCount}):", style = MaterialTheme.typography.labelMedium, color = VijetaError)
                            Row {
                                TextButton(onClick = onCopyErrors) {
                                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("कॉपी", style = MaterialTheme.typography.labelSmall)
                                }
                                TextButton(onClick = onDownloadErrors, modifier = Modifier.testTag("download_preview_errors_button")) {
                                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("CSV रिपोर्ट", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                        preview.validationErrors.take(5).forEach { err ->
                            Text("• $err", style = MaterialTheme.typography.labelSmall, color = VijetaError)
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onCancel,
                    enabled = !isImporting,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Text("रद्द करें")
                }
                Button(
                    onClick = onRequestImport,
                    enabled = !isImporting && preview.validCount > 0,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.weight(1.5f).height(48.dp).testTag("execute_chunked_import_button")
                ) {
                    if (isImporting) {
                        CircularProgressIndicator(Modifier.size(18.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("बैच इम्पोर्ट जारी...")
                    } else {
                        Text("चरण 4: बैच इम्पोर्ट (${preview.validCount})")
                    }
                }
            }
        }
    }
}

@Composable
private fun Stage4ServerImportProgressCard(
    job: ImportJobEntity,
    batches: List<ImportBatchEntity>,
    isImporting: Boolean,
    onPause: () -> Unit,
    onResume: () -> Unit
) {
    val pct = if (job.totalBatches > 0) (job.currentBatch.toFloat() / job.totalBatches).coerceIn(0f, 1f) else 0f
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth().testTag("stage4_progress_card")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("चरण 4: सर्वर बैच इम्पोर्ट (${job.status})", style = MaterialTheme.typography.titleSmall)
                if (isImporting) {
                    OutlinedButton(onClick = onPause, modifier = Modifier.testTag("pause_import_button")) {
                        Icon(Icons.Filled.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("रोकें")
                    }
                } else {
                    Button(onClick = onResume, modifier = Modifier.testTag("resume_active_import_button")) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (job.status == "PARTIAL_FAILURE") "विफल बैच पुनः प्रयास" else "जारी रखें")
                    }
                }
            }

            LinearProgressIndicator(progress = { pct }, modifier = Modifier.fillMaxWidth().height(6.dp))
            Text(
                text = "बैच: ${job.currentBatch}/${job.totalBatches} • सहेजे गए: ${job.importedCount} • डुप्लिकेट छोड़े: ${job.skippedDuplicates} • विफल: ${job.failedCount}",
                style = MaterialTheme.typography.bodySmall
            )
            if (batches.isNotEmpty()) {
                val doneCount = batches.count { it.status == "COMPLETED" }
                val failCount = batches.count { it.status == "FAILED" }
                val pendingCount = batches.count { it.status == "PENDING" || it.status == "PROCESSING" }
                Text(
                    text = "बैच स्थिति — पूर्ण: $doneCount • शेष: $pendingCount • विफल: $failCount",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (failCount > 0) VijetaError else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun UploadHistoryCard(
    job: ImportJobEntity,
    isImporting: Boolean,
    onResumeOrRetry: () -> Unit,
    onDownloadReport: () -> Unit
) {
    val dateStr = remember(job.createdAt) {
        SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date(job.createdAt))
    }
    val canResumeOrRetry = !isImporting &&
        job.stagingDirPath.isNotBlank() &&
        job.status in setOf("READY", "PAUSED", "PARTIAL_FAILURE", "FAILED", "PROCESSING")
    val hasErrors = job.failedCount > 0 || job.errorReportText.isNotBlank()

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("${job.filename} (${job.importType})", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "${formatByteSize(job.fileSizeBytes)} • $dateStr",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(job.status, isSuccess = job.status == "COMPLETED")
            }

            Text(
                text = "सहेजे गए: ${job.importedCount} • विफल: ${job.failedCount} • डुप्लिकेट छोड़े: ${job.skippedDuplicates} • बैच ${job.currentBatch}/${job.totalBatches}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (canResumeOrRetry || hasErrors) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (canResumeOrRetry) {
                        OutlinedButton(onClick = onResumeOrRetry, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (job.status == "PARTIAL_FAILURE" || job.status == "FAILED") "विफल बैच पुनः प्रयास" else "पुनः शुरू करें",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                    if (hasErrors) {
                        OutlinedButton(onClick = onDownloadReport, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("त्रुटि रिपोर्ट डाउनलोड", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}

private fun inferImportTypeFromFilename(filename: String): ImportType? {
    val lower = filename.lowercase()
    return when {
        lower.contains("note") -> ImportType.NOTES
        lower.contains("flashcard") || lower.contains("card") -> ImportType.FLASHCARDS
        lower.contains("mcq") -> ImportType.MCQS
        else -> null
    }
}

internal fun formatByteSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    return String.format(Locale.US, "%.2f MB", mb)
}

private fun resolveFileMeta(context: Context, uri: Uri): Pair<String, Long> {
    var name = uri.lastPathSegment ?: "upload.json"
    var size = -1L
    runCatching {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
            }
        }
    }
    return name to size
}
