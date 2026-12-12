package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.SubjectInventory
import com.example.data.remote.AdminAuditLog
import com.example.ui.viewmodel.AdminViewModel

@Composable
fun AdminScreen(
    adminViewModel: AdminViewModel,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val isAuthorized by adminViewModel.isAdminAuthorized.collectAsStateWithLifecycle()
    var selectedTab by remember { mutableIntStateOf(0) }
    var launchReplaceModeInBulk by remember { mutableStateOf(false) }
    val tabs = listOf("सारांश", "बल्क इम्पोर्ट", "डेटा प्रबंधन", "AI मस्तिष्क", "समीक्षा कतार", "रिपोर्ट्स")

    val totalNotes by adminViewModel.totalNotesCount.collectAsStateWithLifecycle()
    val totalCards by adminViewModel.totalFlashcardsCount.collectAsStateWithLifecycle()
    val totalMcqs by adminViewModel.totalMcqsCount.collectAsStateWithLifecycle()
    val pyqCount by adminViewModel.pyqCount.collectAsStateWithLifecycle()
    val aiMcqCount by adminViewModel.aiMcqCount.collectAsStateWithLifecycle()
    val totalUsers by adminViewModel.totalUsersCount.collectAsStateWithLifecycle()
    val inventories by adminViewModel.subjectInventories.collectAsStateWithLifecycle()
    val importJobs by adminViewModel.importJobs.collectAsStateWithLifecycle()
    val recoverableJobs by adminViewModel.recoverableJobs.collectAsStateWithLifecycle()
    val aiExamJobs by adminViewModel.aiExamJobs.collectAsStateWithLifecycle()
    val blueprints by adminViewModel.blueprints.collectAsStateWithLifecycle()
    val reviewQueue by adminViewModel.reviewQueue.collectAsStateWithLifecycle()
    val auditLogs by adminViewModel.auditLogs.collectAsStateWithLifecycle()
    val aiState by adminViewModel.aiState.collectAsStateWithLifecycle()

    val isAnalyzing by adminViewModel.isAnalyzingFile.collectAsStateWithLifecycle()
    val readingProgress by adminViewModel.readingProgress.collectAsStateWithLifecycle()
    val readingFilename by adminViewModel.readingFilename.collectAsStateWithLifecycle()
    val readingFileSize by adminViewModel.readingFileSize.collectAsStateWithLifecycle()
    val validationPreview by adminViewModel.validationPreview.collectAsStateWithLifecycle()
    val isImporting by adminViewModel.isImporting.collectAsStateWithLifecycle()
    val activeImportJob by adminViewModel.activeImportJob.collectAsStateWithLifecycle()
    val activeImportBatches by adminViewModel.activeImportBatches.collectAsStateWithLifecycle()

    val browserType by adminViewModel.browserType.collectAsStateWithLifecycle()
    val browserSubjectId by adminViewModel.browserSubjectId.collectAsStateWithLifecycle()
    val browserQuery by adminViewModel.browserQuery.collectAsStateWithLifecycle()
    val browserNotes by adminViewModel.browserNotes.collectAsStateWithLifecycle()
    val browserFlashcards by adminViewModel.browserFlashcards.collectAsStateWithLifecycle()
    val browserMcqs by adminViewModel.browserMcqs.collectAsStateWithLifecycle()
    val selectedIds by adminViewModel.selectedRecordIds.collectAsStateWithLifecycle()
    val packManifest by adminViewModel.packManifest.collectAsStateWithLifecycle()
    val isRebuildingPack by adminViewModel.isRebuildingPack.collectAsStateWithLifecycle()
    val groundedCitations by adminViewModel.groundedCitations.collectAsStateWithLifecycle()
    val openReports by adminViewModel.openReports.collectAsStateWithLifecycle()
    val isLoadingReports by adminViewModel.isLoadingReports.collectAsStateWithLifecycle()

    val pendingReviewCount = reviewQueue.count { it.status == "PENDING" }
    val failedJobsCount = aiExamJobs.count { it.status == "FAILED" }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.statusBarsPadding()
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier.testTag("admin_back_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "वापस जाएं")
                            }
                            Column {
                                Text("विजेता एडमिन डैशबोर्ड", style = MaterialTheme.typography.titleLarge)
                                Text(
                                    text = "डेटाबेस प्रबंधन व AI परीक्षा मस्तिष्क",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(
                            onClick = { adminViewModel.refreshUserCount() },
                            modifier = Modifier.testTag("admin_refresh_stats_button")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = "आंकड़े ताज़ा करें")
                        }
                    }

                    if (isAuthorized) {
                        ScrollableTabRow(
                            selectedTabIndex = selectedTab,
                            containerColor = MaterialTheme.colorScheme.surface,
                            edgePadding = 12.dp
                        ) {
                            tabs.forEachIndexed { idx, title ->
                                val label = when {
                                    idx == 4 && pendingReviewCount > 0 -> "$title ($pendingReviewCount)"
                                    idx == 5 && openReports.isNotEmpty() -> "$title (${openReports.size})"
                                    else -> title
                                }
                                Tab(
                                    selected = selectedTab == idx,
                                    onClick = { selectedTab = idx },
                                    text = { Text(label) },
                                    modifier = Modifier.testTag("admin_tab_$idx")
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
                .navigationBarsPadding()
        ) {
            if (!isAuthorized) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth().padding(20.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("एडमिन प्रमाणीकरण आवश्यक", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "यह खंड केवल अधिकृत एडमिन खाते के लिए सुरक्षित है।",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(onClick = onBack) { Text("वापस जाएं") }
                    }
                }
                return@Column
            }

            when (selectedTab) {
                0 -> AdminOverviewTab(
                    totalNotes = totalNotes,
                    totalCards = totalCards,
                    pyqCount = pyqCount,
                    aiMcqCount = aiMcqCount,
                    totalUsers = totalUsers,
                    uploadedExamsCount = aiExamJobs.size,
                    pendingReviewCount = pendingReviewCount,
                    failedJobsCount = failedJobsCount,
                    inventories = inventories,
                    auditLogs = auditLogs
                )
                1 -> AdminBulkImportTab(
                    isAnalyzing = isAnalyzing,
                    readingProgress = readingProgress,
                    readingFilename = readingFilename,
                    readingFileSizeBytes = readingFileSize,
                    validationPreview = validationPreview,
                    isImporting = isImporting,
                    activeImportJob = activeImportJob,
                    activeImportBatches = activeImportBatches,
                    recoverableJobs = recoverableJobs,
                    importJobs = importJobs,
                    initialReplaceMode = launchReplaceModeInBulk,
                    onPickJson = { uri, name, size, type, batchSize ->
                        adminViewModel.analyzeJsonFile(uri, name, size, type, batchSize)
                    },
                    onStartImport = { skipDup, replace, replaceSubId, dupOverride ->
                        launchReplaceModeInBulk = false
                        adminViewModel.executeStagedImport(skipDup, replace, replaceSubId, dupOverride)
                    },
                    onPauseImport = { adminViewModel.pauseActiveImport() },
                    onResumeJob = { job, retryOnly -> adminViewModel.resumeImportJob(job, retryOnly) },
                    onDownloadJobErrorReport = { job, cb -> adminViewModel.prepareErrorReport(job, cb) },
                    onDownloadPreviewErrorReport = { prev, cb -> adminViewModel.preparePreviewErrorReport(prev, cb) },
                    onCancelPreview = {
                        launchReplaceModeInBulk = false
                        adminViewModel.clearValidationPreview()
                    }
                )
                2 -> AdminDataManagementTab(
                    totalNotes = totalNotes,
                    totalCards = totalCards,
                    totalMcqs = totalMcqs,
                    pyqCount = pyqCount,
                    aiMcqCount = aiMcqCount,
                    inventories = inventories,
                    browserType = browserType,
                    browserSubjectId = browserSubjectId,
                    browserQuery = browserQuery,
                    browserNotes = browserNotes,
                    browserFlashcards = browserFlashcards,
                    browserMcqs = browserMcqs,
                    selectedIds = selectedIds,
                    packManifest = packManifest,
                    isRebuildingPack = isRebuildingPack,
                    onRebuildPack = { sid -> adminViewModel.rebuildSubjectPack(sid) },
                    onEditMcq = { orig, q, o0, o1, o2, o3, ci, exp, topic ->
                        adminViewModel.updateMcqInline(orig, q, o0, o1, o2, o3, ci, exp, topic)
                    },
                    onSelectBrowserType = { adminViewModel.setBrowserType(it) },
                    onSelectBrowserSubject = { adminViewModel.setBrowserSubject(it) },
                    onQueryChange = { adminViewModel.setBrowserQuery(it) },
                    onToggleSelectId = { adminViewModel.toggleRecordSelection(it) },
                    onSelectAllVisible = { adminViewModel.selectAllVisibleRecords(it) },
                    onClearCollection = { type, sid -> adminViewModel.clearCollection(type, sid) },
                    onDeleteSelectedRecords = { type, ids -> adminViewModel.deleteSelectedRecords(type, ids) },
                    onLaunchReplaceCollection = {
                        launchReplaceModeInBulk = true
                        selectedTab = 1
                    }
                )
                3 -> AdminAiBrainTab(
                    adminViewModel = adminViewModel,
                    aiState = aiState,
                    aiExamJobs = aiExamJobs,
                    blueprints = blueprints,
                    groundedCitations = groundedCitations
                )
                4 -> AdminReviewQueueTab(
                    adminViewModel = adminViewModel,
                    reviewQueue = reviewQueue
                )
                5 -> AdminReportsTab(
                    adminViewModel = adminViewModel,
                    reports = openReports,
                    isLoading = isLoadingReports
                )
            }
        }
    }
}

@Composable
internal fun AdminOverviewTab(
    totalNotes: Int,
    totalCards: Int,
    pyqCount: Int,
    aiMcqCount: Int,
    totalUsers: Int,
    uploadedExamsCount: Int,
    pendingReviewCount: Int,
    failedJobsCount: Int,
    inventories: List<SubjectInventory>,
    auditLogs: List<AdminAuditLog>
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("admin_overview_lazy_column"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("लाइव डेटाबेस मेट्रिक्स", style = MaterialTheme.typography.titleMedium)
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AdminMetricCard("कुल नोट्स", "$totalNotes", Modifier.weight(1f))
                    AdminMetricCard("फ्लैशकार्ड", "$totalCards", Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AdminMetricCard("PYQ प्रश्न", "$pyqCount", Modifier.weight(1f))
                    AdminMetricCard("AI MCQ", "$aiMcqCount", Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AdminMetricCard("कुल उपयोगकर्ता", "$totalUsers", Modifier.weight(1f))
                    AdminMetricCard("अपलोड परीक्षाएं", "$uploadedExamsCount", Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AdminMetricCard("समीक्षा लंबित", "$pendingReviewCount", Modifier.weight(1f))
                    AdminMetricCard("विफल AI जॉब", "$failedJobsCount", Modifier.weight(1f))
                }
            }
        }

        item {
            Text("विषयवार सर्वर इन्वेंटरी", style = MaterialTheme.typography.titleMedium)
        }

        items(inventories, key = { it.subjectId }) { sub ->
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(sub.shortTitleHi, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    Text(
                        text = "नोट्स ${sub.notesCount} • कार्ड ${sub.flashcardsCount} • MCQ ${sub.mcqsCount}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (auditLogs.isNotEmpty()) {
            item {
                Text("एडमिन ऑडिट लॉग (हाल की गतिविधियाँ)", style = MaterialTheme.typography.titleMedium)
            }
            items(auditLogs.take(20), key = { it.id }) { log ->
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text("${log.action} • ${log.targetCollection}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        Text(log.details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminMetricCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun AdminReportsTab(
    adminViewModel: AdminViewModel,
    reports: List<com.example.data.remote.api.AdminReportDto>,
    isLoading: Boolean
) {
    var editingReport by remember { mutableStateOf<com.example.data.remote.api.AdminReportDto?>(null) }
    var editQuestion by remember { mutableStateOf("") }
    var editOpt0 by remember { mutableStateOf("") }
    var editOpt1 by remember { mutableStateOf("") }
    var editOpt2 by remember { mutableStateOf("") }
    var editOpt3 by remember { mutableStateOf("") }
    var editCorrectIdx by remember { mutableIntStateOf(0) }
    var editExplanation by remember { mutableStateOf("") }
    var resolutionNote by remember { mutableStateOf("सत्यापित व सुधारा गया") }

    androidx.compose.runtime.LaunchedEffect(editingReport?.id) {
        val rep = editingReport ?: return@LaunchedEffect
        val mcq = adminViewModel.loadMcqForReport(rep.mcqId)
        if (mcq != null) {
            editQuestion = mcq.questionHi
            editOpt0 = mcq.option0Hi
            editOpt1 = mcq.option1Hi
            editOpt2 = mcq.option2Hi
            editOpt3 = mcq.option3Hi
            editCorrectIdx = mcq.correctIndex
            editExplanation = mcq.explanationHi
        } else {
            editQuestion = ""
            editOpt0 = ""
            editOpt1 = ""
            editOpt2 = ""
            editOpt3 = ""
            editCorrectIdx = 0
            editExplanation = ""
        }
        resolutionNote = "सत्यापित व सुधारा गया"
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("admin_reports_lazy_column"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("उपयोगकर्ता प्रश्न रिपोर्ट्स (${reports.size})", style = MaterialTheme.typography.titleMedium)
                TextButton(
                    onClick = { adminViewModel.refreshReports() },
                    modifier = Modifier.testTag("admin_reports_refresh_button")
                ) {
                    Text(if (isLoading) "लोड..." else "ताज़ा करें")
                }
            }
        }

        if (reports.isEmpty()) {
            item {
                AdminEmptyBox(
                    if (isLoading) "रिपोर्ट्स लोड हो रही हैं..." else "कोई लंबित प्रश्न रिपोर्ट नहीं है।"
                )
            }
        } else {
            items(reports, key = { it.id }) { rep ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth().testTag("admin_report_card_${rep.id}")
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "${com.example.core.Taxonomy.getSubjectShortTitleHi(rep.subjectId)} • ${rep.topicHi.ifBlank { rep.mcqId }}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = rep.reason.ifBlank { "त्रुटि रिपोर्ट" },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (rep.details.isNotBlank()) {
                            Text(
                                text = rep.details,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            androidx.compose.material3.OutlinedButton(
                                onClick = {
                                    adminViewModel.resolveReport(
                                        report = rep,
                                        editedQuestionHi = null,
                                        editedOptionsHi = null,
                                        editedCorrectIndex = null,
                                        editedExplanationHi = null,
                                        resolutionNote = "बिना बदलाव निस्तारित"
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("सीधे बंद करें")
                            }
                            androidx.compose.material3.Button(
                                onClick = { editingReport = rep },
                                modifier = Modifier.weight(1.2f)
                            ) {
                                Text("संपादित कर सुलझाएं")
                            }
                        }
                    }
                }
            }
        }
    }

    val activeReport = editingReport
    if (activeReport != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { editingReport = null },
            title = { Text("रिपोर्ट संपादित कर निस्तारण") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "MCQ ID: ${activeReport.mcqId}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    androidx.compose.material3.OutlinedTextField(
                        value = editQuestion,
                        onValueChange = { editQuestion = it },
                        label = { Text("प्रश्न (वैकल्पिक)") },
                        maxLines = 3
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (0..3).forEach { idx ->
                            androidx.compose.material3.FilterChip(
                                selected = editCorrectIdx == idx,
                                onClick = { editCorrectIdx = idx },
                                label = { Text("${'A' + idx}") }
                            )
                        }
                    }
                    androidx.compose.material3.OutlinedTextField(
                        value = editExplanation,
                        onValueChange = { editExplanation = it },
                        label = { Text("सही व्याख्या") },
                        maxLines = 3
                    )
                    androidx.compose.material3.OutlinedTextField(
                        value = resolutionNote,
                        onValueChange = { resolutionNote = it },
                        label = { Text("निस्तारण टिप्पणी") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                androidx.compose.material3.Button(onClick = {
                    val opts = listOf(editOpt0, editOpt1, editOpt2, editOpt3)
                    adminViewModel.resolveReport(
                        report = activeReport,
                        editedQuestionHi = editQuestion.takeIf { it.isNotBlank() },
                        editedOptionsHi = opts.takeIf { it.all { o -> o.isNotBlank() } },
                        editedCorrectIndex = editCorrectIdx.takeIf { editQuestion.isNotBlank() || editExplanation.isNotBlank() },
                        editedExplanationHi = editExplanation.takeIf { it.isNotBlank() },
                        resolutionNote = resolutionNote
                    )
                    editingReport = null
                }) {
                    Text("सहेजें व सुलझाएं")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingReport = null }) { Text("रद्द करें") }
            }
        )
    }
}
