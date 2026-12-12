package com.example.ui.viewmodel

import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.Taxonomy
import com.example.core.friendlyFirestoreMessage
import com.example.data.ai.AiExamBrainRepository
import com.example.data.ai.AiJobStagingStore
import com.example.data.ai.StagedExamPayload
import com.example.data.local.ContentRepository
import com.example.data.local.DEFAULT_IMPORT_BATCH_SIZE
import com.example.data.local.FlashcardEntity
import com.example.data.local.ImportBatchEntity
import com.example.data.local.ImportJobEntity
import com.example.data.local.ImportType
import com.example.data.local.McqEntity
import com.example.data.local.NoteEntity
import com.example.data.local.SubjectInventory
import com.example.data.local.ValidationPreview
import com.example.data.remote.AdminAuditLog
import com.example.data.remote.AiExamJob
import com.example.data.remote.AiPatternBlueprint
import com.example.data.remote.AiReviewItem
import com.example.data.remote.FirestoreRepository
import com.example.data.remote.api.AdminReportDto
import com.example.data.remote.api.ApiClient
import com.example.data.remote.api.ContentEditRequestDto
import com.example.data.remote.api.GroundedGenerateRequestDto
import com.example.data.remote.api.GroundingCitationDto
import com.example.data.remote.api.PackManifestDto
import com.example.data.remote.api.ResolveReportRequestDto
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface AiPipelineUiState {
    data object Idle : AiPipelineUiState
    data class Running(val messageHi: String) : AiPipelineUiState
    data class Success(val messageHi: String) : AiPipelineUiState
    data class Error(val message: String) : AiPipelineUiState
}

@OptIn(ExperimentalCoroutinesApi::class)
class AdminViewModel(
    private val contentRepo: ContentRepository,
    private val firestoreRepo: FirestoreRepository,
    private val aiRepo: AiExamBrainRepository,
    private val aiJobStagingStore: AiJobStagingStore,
    private val currentUserId: String
) : ViewModel() {

    private val _isAdminAuthorized = MutableStateFlow(false)
    val isAdminAuthorized: StateFlow<Boolean> = _isAdminAuthorized.asStateFlow()

    val totalNotesCount: StateFlow<Int> = contentRepo.observeTotalNoteCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
    val totalFlashcardsCount: StateFlow<Int> = contentRepo.observeTotalFlashcardCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
    val totalMcqsCount: StateFlow<Int> = contentRepo.observeTotalMcqCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
    val pyqCount: StateFlow<Int> = contentRepo.observePyqCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
    val aiMcqCount: StateFlow<Int> = contentRepo.observeAiMcqCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
    val subjectInventories: StateFlow<List<SubjectInventory>> = contentRepo.observeSubjectInventories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val importJobs: StateFlow<List<ImportJobEntity>> = contentRepo.observeImportJobs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _recoverableJobs = MutableStateFlow<List<ImportJobEntity>>(emptyList())
    val recoverableJobs: StateFlow<List<ImportJobEntity>> = _recoverableJobs.asStateFlow()

    val aiExamJobs: StateFlow<List<AiExamJob>> = firestoreRepo.observeAiExamJobs()
        .catch { unwrapError("aiExamJobs", it); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val blueprints: StateFlow<List<AiPatternBlueprint>> = firestoreRepo.observeBlueprints()
        .catch { unwrapError("blueprints", it); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val reviewQueue: StateFlow<List<AiReviewItem>> = firestoreRepo.observeReviewQueue()
        .catch { unwrapError("reviewQueue", it); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val auditLogs: StateFlow<List<AdminAuditLog>> = firestoreRepo.observeAuditLogs()
        .catch { unwrapError("auditLogs", it); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _totalUsersCount = MutableStateFlow(0)
    val totalUsersCount: StateFlow<Int> = _totalUsersCount.asStateFlow()

    // Bulk JSON Import 4-stage state
    private val _readingProgress = MutableStateFlow(0f)
    val readingProgress: StateFlow<Float> = _readingProgress.asStateFlow()

    private val _readingFilename = MutableStateFlow("")
    val readingFilename: StateFlow<String> = _readingFilename.asStateFlow()

    private val _readingFileSize = MutableStateFlow(0L)
    val readingFileSize: StateFlow<Long> = _readingFileSize.asStateFlow()

    private val _isAnalyzingFile = MutableStateFlow(false)
    val isAnalyzingFile: StateFlow<Boolean> = _isAnalyzingFile.asStateFlow()

    private val _validationPreview = MutableStateFlow<ValidationPreview?>(null)
    val validationPreview: StateFlow<ValidationPreview?> = _validationPreview.asStateFlow()

    private val _isImporting = MutableStateFlow(false)
    val isImporting: StateFlow<Boolean> = _isImporting.asStateFlow()

    private val _activeImportJobId = MutableStateFlow<String?>(null)
    private val _activeImportJob = MutableStateFlow<ImportJobEntity?>(null)
    val activeImportJob: StateFlow<ImportJobEntity?> = _activeImportJob.asStateFlow()

    val activeImportBatches: StateFlow<List<ImportBatchEntity>> = _activeImportJobId
        .flatMapLatest { jobId ->
            if (jobId.isNullOrBlank()) flowOf(emptyList())
            else contentRepo.observeImportBatches(jobId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Collection Management & Record Browser state
    private val _browserType = MutableStateFlow(ImportType.MCQS)
    val browserType: StateFlow<ImportType> = _browserType.asStateFlow()

    private val _browserSubjectId = MutableStateFlow<String?>(null)
    val browserSubjectId: StateFlow<String?> = _browserSubjectId.asStateFlow()

    private val _browserQuery = MutableStateFlow("")
    val browserQuery: StateFlow<String> = _browserQuery.asStateFlow()

    private val _selectedRecordIds = MutableStateFlow<Set<String>>(emptySet())
    val selectedRecordIds: StateFlow<Set<String>> = _selectedRecordIds.asStateFlow()

    val browserNotes: StateFlow<List<NoteEntity>> = combine(_browserSubjectId, _browserQuery) { sid, q ->
        sid.orEmpty() to q
    }.flatMapLatest { (sid, q) -> contentRepo.observeAdminNotes(sid, q) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val browserFlashcards: StateFlow<List<FlashcardEntity>> = combine(_browserSubjectId, _browserQuery) { sid, q ->
        sid.orEmpty() to q
    }.flatMapLatest { (sid, q) -> contentRepo.observeAdminFlashcards(sid, q) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val browserMcqs: StateFlow<List<McqEntity>> = combine(_browserSubjectId, _browserQuery) { sid, q ->
        sid.orEmpty() to q
    }.flatMapLatest { (sid, q) -> contentRepo.observeAdminMcqs(sid, q) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // AI Pipeline State
    private val _aiState = MutableStateFlow<AiPipelineUiState>(AiPipelineUiState.Idle)
    val aiState: StateFlow<AiPipelineUiState> = _aiState.asStateFlow()

    private val _adminToast = MutableStateFlow<String?>(null)
    val adminToast: StateFlow<String?> = _adminToast.asStateFlow()

    private val _packManifest = MutableStateFlow<PackManifestDto?>(null)
    val packManifest: StateFlow<PackManifestDto?> = _packManifest.asStateFlow()

    private val _isRebuildingPack = MutableStateFlow(false)
    val isRebuildingPack: StateFlow<Boolean> = _isRebuildingPack.asStateFlow()

    private val _groundedCitations = MutableStateFlow<List<GroundingCitationDto>>(emptyList())
    val groundedCitations: StateFlow<List<GroundingCitationDto>> = _groundedCitations.asStateFlow()

    private val _openReports = MutableStateFlow<List<AdminReportDto>>(emptyList())
    val openReports: StateFlow<List<AdminReportDto>> = _openReports.asStateFlow()

    private val _isLoadingReports = MutableStateFlow(false)
    val isLoadingReports: StateFlow<Boolean> = _isLoadingReports.asStateFlow()

    private val activeAiJobIds = mutableSetOf<String>()
    private var startupRecoveryExecuted = false

    init {
        viewModelScope.launch {
            _isAdminAuthorized.value = firestoreRepo.checkIsAdmin()
            if (_isAdminAuthorized.value) {
                refreshUserCount()
                refreshRecoverableJobs()
                refreshCloudManifest()
                refreshReports()
            }
        }
        viewModelScope.launch {
            aiExamJobs.collect { jobs ->
                if (_isAdminAuthorized.value && !startupRecoveryExecuted && jobs.isNotEmpty()) {
                    startupRecoveryExecuted = true
                    recoverInterruptedAiJobs(jobs)
                }
            }
        }
    }

    private suspend fun requireAdminAuthorized(): Boolean {
        val authorized = _isAdminAuthorized.value || firestoreRepo.checkIsAdmin()
        _isAdminAuthorized.value = authorized
        if (!authorized) {
            _adminToast.value = "अनधिकृत पहुँच: केवल सत्यापित एडमिन ही यह कार्य कर सकते हैं।"
        }
        return authorized
    }

    fun refreshUserCount() {
        viewModelScope.launch {
            if (!requireAdminAuthorized()) return@launch
            _totalUsersCount.value = firestoreRepo.fetchTotalUsersCount()
        }
    }

    fun refreshRecoverableJobs() {
        viewModelScope.launch {
            _recoverableJobs.value = contentRepo.getRecoverableImportJobs()
        }
    }

    fun clearToast() { _adminToast.value = null }
    fun clearAiState() { _aiState.value = AiPipelineUiState.Idle }
    fun clearValidationPreview() { _validationPreview.value = null }

    fun analyzeJsonFile(
        uri: Uri,
        filename: String,
        fileSizeHint: Long = -1L,
        importType: ImportType,
        batchSize: Int = DEFAULT_IMPORT_BATCH_SIZE
    ) {
        viewModelScope.launch {
            if (!requireAdminAuthorized()) return@launch
            _isAnalyzingFile.value = true
            _readingProgress.value = 0f
            _readingFilename.value = filename
            _readingFileSize.value = fileSizeHint.coerceAtLeast(0L)
            _validationPreview.value = null

            val res = contentRepo.analyzeJsonUpload(
                uri = uri,
                filename = filename,
                importType = importType,
                batchSize = batchSize.coerceIn(300, 500)
            ) { progress ->
                _readingProgress.value = progress
            }
            _isAnalyzingFile.value = false
            res.onSuccess { preview ->
                _validationPreview.value = preview
                _readingFileSize.value = preview.fileSizeBytes
                _activeImportJobId.value = preview.jobId
                refreshRecoverableJobs()
            }.onFailure { err ->
                _adminToast.value = "फ़ाइल सत्यापन विफल: ${err.localizedMessage}"
            }
        }
    }

    fun executeStagedImport(
        skipDuplicates: Boolean,
        replaceCollection: Boolean = false,
        replaceSubjectId: String? = null,
        allowDuplicateFileOverride: Boolean = true
    ) {
        val preview = _validationPreview.value ?: return
        if (_isImporting.value) return
        viewModelScope.launch {
            if (!requireAdminAuthorized()) return@launch
            _isImporting.value = true
            _activeImportJobId.value = preview.jobId
            if (replaceCollection) {
                val replaceFilter = when (preview.importType) {
                    ImportType.NOTES -> "NOTE"
                    ImportType.FLASHCARDS -> "FLASHCARD"
                    ImportType.MCQS -> "MCQ"
                }
                firestoreRepo.clearPublishedContent(replaceFilter, replaceSubjectId)
            }
            val res = contentRepo.runOrResumeImportJob(
                jobId = preview.jobId,
                skipDuplicates = skipDuplicates,
                replaceCollection = replaceCollection,
                replaceSubjectId = replaceSubjectId,
                retryFailedOnly = false,
                allowDuplicateFile = allowDuplicateFileOverride,
                onBatchProgress = { updatedJob ->
                    _activeImportJob.value = updatedJob
                    firestoreRepo.syncAdminImportJob(updatedJob)
                },
                onBatchPublish = { type, notes, cards, mcqs ->
                    firestoreRepo.publishImportedBatchToFirestore(
                        importType = type,
                        notes = notes,
                        flashcards = cards,
                        mcqs = mcqs
                    ).map { Unit }
                }
            )
            _isImporting.value = false
            refreshRecoverableJobs()
            res.onSuccess { job ->
                _activeImportJob.value = job
                if (job.status == "COMPLETED") {
                    _validationPreview.value = null
                    _adminToast.value = "इम्पोर्ट पूर्ण: ${job.importedCount} रिकॉर्ड सहेजे गए (डुप्लिकेट छोड़े: ${job.skippedDuplicates})"
                    firestoreRepo.logAdminAction(
                        if (replaceCollection) "REPLACE_AND_IMPORT" else "BULK_JSON_IMPORT",
                        preview.importType.name,
                        "Imported ${job.importedCount}/${job.totalRecords} (${job.totalBatches} batches) from ${job.filename}"
                    )
                } else if (job.status == "PAUSED") {
                    _adminToast.value = "इम्पोर्ट बैच ${job.currentBatch}/${job.totalBatches} पर रोका गया (पुनः शुरू करने योग्य)।"
                } else {
                    _adminToast.value = "आंशिक/विफल इम्पोर्ट: स्थिति ${job.status}। विफल बैच पुनः प्रयास करें।"
                }
            }.onFailure { err ->
                _adminToast.value = "इम्पोर्ट त्रुटि: ${err.localizedMessage}"
            }
        }
    }

    fun pauseActiveImport() {
        val id = _activeImportJob.value?.id ?: _activeImportJobId.value ?: return
        contentRepo.requestImportPause(id)
        _adminToast.value = "वर्तमान बैच पूरा होने पर इम्पोर्ट रोका जाएगा..."
    }

    fun resumeImportJob(job: ImportJobEntity, retryFailedOnly: Boolean = false) {
        if (_isImporting.value) return
        viewModelScope.launch {
            if (!requireAdminAuthorized()) return@launch
            _isImporting.value = true
            _activeImportJobId.value = job.id
            _activeImportJob.value = job
            val res = contentRepo.runOrResumeImportJob(
                jobId = job.id,
                skipDuplicates = job.skipDuplicates,
                replaceCollection = job.replaceCollection,
                retryFailedOnly = retryFailedOnly,
                allowDuplicateFile = true,
                onBatchProgress = { updatedJob ->
                    _activeImportJob.value = updatedJob
                    firestoreRepo.syncAdminImportJob(updatedJob)
                },
                onBatchPublish = { type, notes, cards, mcqs ->
                    firestoreRepo.publishImportedBatchToFirestore(
                        importType = type,
                        notes = notes,
                        flashcards = cards,
                        mcqs = mcqs
                    ).map { Unit }
                }
            )
            _isImporting.value = false
            refreshRecoverableJobs()
            res.onSuccess { updated ->
                _activeImportJob.value = updated
                _adminToast.value = when (updated.status) {
                    "COMPLETED" -> "पुनः इम्पोर्ट पूर्ण: ${updated.importedCount} रिकॉर्ड सहेजे गए।"
                    "PAUSED" -> "इम्पोर्ट रोका गया (${updated.currentBatch}/${updated.totalBatches})।"
                    else -> "बैच पुनः प्रयास पूर्ण (${updated.status}): ${updated.importedCount} सहेजे गए।"
                }
                firestoreRepo.logAdminAction(
                    if (retryFailedOnly) "RETRY_IMPORT_BATCHES" else "RESUME_IMPORT_JOB",
                    updated.importType,
                    "Resumed ${updated.filename}: ${updated.importedCount}/${updated.totalRecords}, status=${updated.status}"
                )
            }.onFailure { err ->
                _adminToast.value = "पुनः प्रयास विफल: ${err.localizedMessage}"
            }
        }
    }

    fun prepareErrorReport(job: ImportJobEntity, onReady: (suggestedFilename: String, csvContent: String) -> Unit) {
        viewModelScope.launch {
            val content = contentRepo.getErrorReportContent(job)
            val cleanName = job.filename.substringBeforeLast(".").replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            onReady("error_report_${cleanName}_${job.id}.csv", content)
        }
    }

    fun preparePreviewErrorReport(preview: ValidationPreview, onReady: (suggestedFilename: String, csvContent: String) -> Unit) {
        viewModelScope.launch {
            val content = if (preview.errorReportPath.isNotBlank()) {
                val f = java.io.File(preview.errorReportPath)
                if (f.exists()) f.readText(Charsets.UTF_8) else preview.validationErrors.joinToString("\n")
            } else {
                preview.validationErrors.joinToString("\n")
            }
            val cleanName = preview.filename.substringBeforeLast(".").replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            onReady("validation_errors_${cleanName}.csv", content)
        }
    }

    // --- Collection Management & Record Browser ---

    fun setBrowserType(type: ImportType) {
        _browserType.value = type
        _selectedRecordIds.value = emptySet()
    }

    fun setBrowserSubject(subjectId: String?) {
        _browserSubjectId.value = subjectId
        _selectedRecordIds.value = emptySet()
    }

    fun setBrowserQuery(query: String) {
        _browserQuery.value = query
    }

    fun toggleRecordSelection(id: String) {
        val current = _selectedRecordIds.value.toMutableSet()
        if (!current.add(id)) current.remove(id)
        _selectedRecordIds.value = current
    }

    fun selectAllVisibleRecords(visibleIds: List<String>) {
        _selectedRecordIds.value = if (_selectedRecordIds.value.size == visibleIds.size && visibleIds.isNotEmpty()) {
            emptySet()
        } else {
            visibleIds.toSet()
        }
    }

    fun clearRecordSelection() {
        _selectedRecordIds.value = emptySet()
    }

    fun clearCollection(type: ImportType, subjectId: String? = null) {
        viewModelScope.launch {
            if (!requireAdminAuthorized()) return@launch
            contentRepo.clearCollection(type, subjectId)
            val contentTypeFilter = when (type) {
                ImportType.NOTES -> "NOTE"
                ImportType.MCQS -> "MCQ"
                ImportType.FLASHCARDS -> "FLASHCARD"
            }
            firestoreRepo.clearPublishedContent(contentTypeFilter, subjectId)
            firestoreRepo.logAdminAction(
                "CLEAR_COLLECTION",
                type.name,
                "Cleared ${type.name} (${subjectId ?: "ALL"}) via transaction"
            )
            _selectedRecordIds.value = emptySet()
            _adminToast.value = "${type.labelHi} संग्रह लेन-देन सहित साफ किया गया।"
        }
    }

    fun deleteSelectedRecords(type: ImportType, ids: Set<String>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            if (!requireAdminAuthorized()) return@launch
            val idList = ids.toList()
            val mcqSubjectMap = if (type == ImportType.MCQS) {
                browserMcqs.value.associate { it.id to it.subjectId }
            } else emptyMap()
            val deletedLocal = contentRepo.deleteSelectedRecords(type, idList)
            firestoreRepo.deletePublishedContentByIds(idList)
            if (ApiClient.isConfigured && type == ImportType.MCQS) {
                idList.forEach { itemId ->
                    val sid = mcqSubjectMap[itemId] ?: _browserSubjectId.value ?: return@forEach
                    runCatching { ApiClient.service.adminDeleteContent(sid, itemId) }
                        .onFailure { Log.w("AdminVM", "Cloud delete skipped for $itemId", it) }
                }
            }
            firestoreRepo.logAdminAction(
                "DELETE_SELECTED_RECORDS",
                type.name,
                "Deleted $deletedLocal selected records from ${type.name}"
            )
            _selectedRecordIds.value = emptySet()
            _adminToast.value = "$deletedLocal चयनित रिकॉर्ड सफलतापूर्वक हटाए गए।"
        }
    }

    fun refreshCloudManifest() {
        if (!ApiClient.isConfigured) return
        viewModelScope.launch {
            runCatching { ApiClient.service.getManifest() }
                .onSuccess { _packManifest.value = it }
                .onFailure { Log.w("AdminVM", "Manifest fetch failed", it) }
        }
    }

    fun rebuildSubjectPack(subjectId: String) {
        viewModelScope.launch {
            if (!requireAdminAuthorized()) return@launch
            if (!ApiClient.isConfigured) {
                _adminToast.value = "Cloud Run बैकएंड URL कॉन्फ़िगर नहीं है (BACKEND_BASE_URL)।"
                return@launch
            }
            _isRebuildingPack.value = true
            runCatching { ApiClient.service.rebuildPack(subjectId) }
                .onSuccess { res ->
                    refreshCloudManifest()
                    firestoreRepo.logAdminAction(
                        "REBUILD_R2_PACK",
                        subjectId,
                        "Rebuilt pack v${res.pack?.version ?: 0}: ${res.pack?.mcqsCount ?: 0} MCQs"
                    )
                    _adminToast.value = "${Taxonomy.getSubjectShortTitleHi(subjectId)} पैक रीबिल्ड पूर्ण (v${res.pack?.version ?: 1})"
                }
                .onFailure { err ->
                    _adminToast.value = "पैक रीबिल्ड विफल: ${err.localizedMessage ?: "नेटवर्क त्रुटि"}"
                }
            _isRebuildingPack.value = false
        }
    }

    fun updateMcqInline(
        original: McqEntity,
        questionHi: String,
        option0Hi: String,
        option1Hi: String,
        option2Hi: String,
        option3Hi: String,
        correctIndex: Int,
        explanationHi: String,
        topicHi: String
    ) {
        val cleanQ = questionHi.trim()
        val opts = listOf(option0Hi.trim(), option1Hi.trim(), option2Hi.trim(), option3Hi.trim())
        if (cleanQ.isBlank() || opts.any { it.isBlank() } || correctIndex !in 0..3) {
            _adminToast.value = "मान्य प्रश्न, सभी 4 विकल्प व सही उत्तर (1–4) आवश्यक हैं।"
            return
        }
        viewModelScope.launch {
            if (!requireAdminAuthorized()) return@launch
            val updated = original.copy(
                questionHi = cleanQ,
                option0Hi = opts[0],
                option1Hi = opts[1],
                option2Hi = opts[2],
                option3Hi = opts[3],
                correctIndex = correctIndex,
                explanationHi = explanationHi.trim(),
                topicHi = topicHi.trim().ifBlank { original.topicHi },
                stemHash = Taxonomy.sha256Hex(Taxonomy.normalizeStemForDedup(cleanQ))
            )
            contentRepo.updateMcq(updated)
            firestoreRepo.updatePublishedContentMcq(updated)

            var cloudNote = ""
            if (ApiClient.isConfigured) {
                runCatching {
                    ApiClient.service.adminEditContent(
                        subjectId = updated.subjectId,
                        itemId = updated.id,
                        payload = ContentEditRequestDto(
                            questionHi = updated.questionHi,
                            optionsHi = opts,
                            correctIndex = updated.correctIndex,
                            explanationHi = updated.explanationHi,
                            topicHi = updated.topicHi
                        )
                    )
                }.onSuccess {
                    refreshCloudManifest()
                    cloudNote = " व R2 पैक अपडेट"
                }.onFailure { err ->
                    Log.w("AdminVM", "Cloud MCQ edit fallback", err)
                }
            }
            firestoreRepo.logAdminAction(
                "INLINE_EDIT_MCQ",
                "mcqs",
                "Edited ${updated.id} (${updated.subjectId})$cloudNote"
            )
            _adminToast.value = "प्रश्न सफलतापूर्वक अपडेट किया गया$cloudNote।"
        }
    }

    // --- AI Exam Brain Operations ---

    private fun recoverInterruptedAiJobs(jobs: List<AiExamJob>) {
        jobs.forEach { job ->
            if (job.id in activeAiJobIds) return@forEach
            when (job.status) {
                "QUEUED" -> {
                    val staged = aiJobStagingStore.loadStagedPayload(job.localStagingId)
                    if (staged != null) {
                        viewModelScope.launch {
                            executeStagedAiJob(
                                jobId = job.id,
                                attemptCount = job.attemptCount.coerceAtLeast(1L),
                                previousFailureLog = job.failureLog,
                                payload = staged
                            )
                        }
                    } else {
                        viewModelScope.launch {
                            val newLog = appendFailureLog(job.failureLog, job.attemptCount, "रीस्टार्ट रिकवरी: कतारबद्ध पेलोड नहीं मिला")
                            firestoreRepo.updateAiExamJobStatus(
                                jobId = job.id,
                                status = "FAILED",
                                extractedCount = 0,
                                progressPct = 0,
                                stageMessage = "विफल (रीस्टार्ट रिकवरी)",
                                failureLog = newLog,
                                errorMessage = "ऐप रीस्टार्ट के बाद स्थानीय फ़ाइल उपलब्ध नहीं थी।"
                            )
                        }
                    }
                }
                "PROCESSING" -> {
                    viewModelScope.launch {
                        val newLog = appendFailureLog(job.failureLog, job.attemptCount, "रीस्टार्ट रिकवरी: ऐप बंद होने से जॉब बाधित")
                        firestoreRepo.updateAiExamJobStatus(
                            jobId = job.id,
                            status = "FAILED",
                            extractedCount = job.extractedCount.toInt(),
                            progressPct = 0,
                            stageMessage = "बाधित — पुनः प्रयास (Retry) उपलब्ध",
                            failureLog = newLog,
                            errorMessage = "पिछला सत्र बीच में बाधित हुआ। पुनः प्रयास बटन दबाएँ।"
                        )
                    }
                }
            }
        }
    }

    fun runExamPaperExtraction(
        examName: String,
        examYear: String,
        paperShift: String,
        source: String,
        rawText: String,
        answerKeyText: String,
        imageBitmap: Bitmap?,
        pdfBytes: ByteArray? = null,
        pdfFilename: String = ""
    ) {
        if (examName.isBlank() || examYear.isBlank()) {
            _aiState.value = AiPipelineUiState.Error("परीक्षा का नाम और वर्ष दर्ज करें।")
            return
        }
        if (rawText.isBlank() && imageBitmap == null && pdfBytes == null) {
            _aiState.value = AiPipelineUiState.Error("प्रश्न पत्र का टेक्स्ट, JSON, PDF या छवि प्रदान करें।")
            return
        }
        viewModelScope.launch {
            if (!requireAdminAuthorized()) return@launch
            _aiState.value = AiPipelineUiState.Running("फ़ाइल जांची जा रही है व डुप्लिकेट जांच जारी है...")

            val trimmedText = rawText.trim()
            val inputType = when {
                pdfBytes != null -> "PDF"
                imageBitmap != null -> "IMAGE"
                trimmedText.startsWith("{") || trimmedText.startsWith("[") -> "JSON"
                else -> "TEXT"
            }

            val staged = aiJobStagingStore.stagePayload(
                examName = examName.trim(),
                examYear = examYear.trim(),
                paperShift = paperShift.trim().ifBlank { "Shift 1" },
                source = source.trim().ifBlank { "RPSC / RSSB Official" },
                inputType = inputType,
                rawText = trimmedText,
                answerKeyText = answerKeyText.trim(),
                pdfFilename = pdfFilename,
                pdfBytes = pdfBytes,
                imageBitmap = imageBitmap
            )

            // Duplicate Job Prevention via SHA-256 paperHash
            val duplicate = aiExamJobs.value.firstOrNull {
                it.paperHash == staged.paperHash && it.status != "FAILED"
            } ?: firestoreRepo.findDuplicateNonFailedAiExamJob(staged.paperHash)

            if (duplicate != null) {
                _aiState.value = AiPipelineUiState.Error(
                    "डुप्लिकेट जॉब रोकी गई: '${duplicate.examName} (${duplicate.examYear})' पहले से '${duplicate.status}' स्थिति में मौजूद है।"
                )
                return@launch
            }

            val jobRes = firestoreRepo.createAiExamJob(
                examName = staged.examName,
                examYear = staged.examYear,
                paperShift = staged.paperShift,
                source = staged.source,
                inputType = staged.inputType,
                paperHash = staged.paperHash,
                localStagingId = staged.stagingId
            )
            val jobId = jobRes.getOrElse { err ->
                _aiState.value = AiPipelineUiState.Error(friendlyFirestoreMessage(err))
                return@launch
            }

            executeStagedAiJob(
                jobId = jobId,
                attemptCount = 1L,
                previousFailureLog = "",
                payload = staged
            )
        }
    }

    fun retryAiExamJob(job: AiExamJob) {
        if (job.id in activeAiJobIds) return
        viewModelScope.launch {
            if (!requireAdminAuthorized()) return@launch
            val staged = aiJobStagingStore.loadStagedPayload(job.localStagingId)
            if (staged == null) {
                _adminToast.value = "पुनः प्रयास के लिए स्थानीय पेपर डेटा उपलब्ध नहीं है — कृपया ऊपर से फ़ाइल पुनः चुनें।"
                _aiState.value = AiPipelineUiState.Error("स्थानीय जॉब पेलोड नहीं मिला (${job.id})।")
                return@launch
            }
            val nextAttempt = (job.attemptCount.coerceAtLeast(1L) + 1L)
            firestoreRepo.updateAiExamJobStatus(
                jobId = job.id,
                status = "QUEUED",
                extractedCount = 0,
                progressPct = 5,
                stageMessage = "पुनः प्रयास #$nextAttempt कतारबद्ध...",
                attemptCount = nextAttempt,
                errorMessage = ""
            )
            executeStagedAiJob(
                jobId = job.id,
                attemptCount = nextAttempt,
                previousFailureLog = job.failureLog,
                payload = staged
            )
        }
    }

    private suspend fun executeStagedAiJob(
        jobId: String,
        attemptCount: Long,
        previousFailureLog: String,
        payload: StagedExamPayload
    ) {
        activeAiJobIds.add(jobId)
        try {
            _aiState.value = AiPipelineUiState.Running("नोट्स संदर्भ तैयार किया जा रहा है (प्रयास #$attemptCount)...")
            firestoreRepo.updateAiExamJobStatus(
                jobId = jobId,
                status = "PROCESSING",
                extractedCount = 0,
                progressPct = 20,
                stageMessage = "अनुमोदित नोट्स संदर्भ लोड हो रहा है",
                attemptCount = attemptCount
            )

            val sampleNotes = contentRepo.getNotesForSubject("itihas", 12) +
                contentRepo.getNotesForSubject("bhugol", 12) +
                contentRepo.getNotesForSubject("kala_sanskriti", 12) +
                contentRepo.getNotesForSubject("rajvyavastha", 6)
            val nextVer = (blueprints.value.maxOfOrNull { it.version } ?: 0L) + 1L

            _aiState.value = AiPipelineUiState.Running("Gemini AI विश्लेषण, पैटर्न ब्लूप्रिंट व नॉलेज गैप जांच जारी...")
            firestoreRepo.updateAiExamJobStatus(
                jobId = jobId,
                status = "PROCESSING",
                extractedCount = 0,
                progressPct = 45,
                stageMessage = "Gemini AI परीक्षा विश्लेषण जारी (${payload.inputType})"
            )

            val bundle = aiRepo.processExamPaper(
                examName = payload.examName,
                examYear = payload.examYear,
                paperShift = payload.paperShift,
                source = payload.source,
                rawText = payload.rawText,
                answerKeyText = payload.answerKeyText,
                imageBitmap = payload.imageBitmap,
                pdfBytes = payload.pdfBytes,
                existingNotesSample = sampleNotes,
                nextBlueprintVersion = nextVer,
                adminUid = currentUserId
            )

            firestoreRepo.updateAiExamJobStatus(
                jobId = jobId,
                status = "PROCESSING",
                extractedCount = bundle.extractedQuestions.size,
                progressPct = 80,
                stageMessage = "समीक्षा कतार व पैटर्न ब्लूप्रिंट सहेजा जा रहा है"
            )

            val allQueueItems = bundle.extractedQuestions + bundle.knowledgeGaps
            firestoreRepo.enqueueReviewItems(allQueueItems)
            firestoreRepo.savePendingBlueprint(bundle.blueprint)

            val finalStatus = if (allQueueItems.isNotEmpty()) "REVIEW_REQUIRED" else "COMPLETED"
            firestoreRepo.updateAiExamJobStatus(
                jobId = jobId,
                status = finalStatus,
                extractedCount = bundle.extractedQuestions.size,
                progressPct = 100,
                stageMessage = "पूर्ण: ${bundle.extractedQuestions.size} प्रश्न, ${bundle.knowledgeGaps.size} नोट्स गैप",
                errorMessage = ""
            )
            firestoreRepo.logAdminAction(
                "AI_EXAM_EXTRACTION",
                "ai_exam_jobs",
                "Job $jobId (${payload.inputType}): extracted ${bundle.extractedQuestions.size} MCQs, ${bundle.knowledgeGaps.size} note gaps from ${payload.examName} ${payload.examYear}"
            )
            _aiState.value = AiPipelineUiState.Success(
                "${bundle.extractedQuestions.size} प्रश्न, ${bundle.knowledgeGaps.size} नए नोट्स सुझाव और पैटर्न ब्लूप्रिंट v$nextVer समीक्षा कतार में भेजे गए।"
            )
        } catch (e: TimeoutCancellationException) {
            Log.e("AdminVM", "AI exam extraction timed out", e)
            val errMsg = "समय सीमा समाप्त (Timeout)"
            val updatedLog = appendFailureLog(previousFailureLog, attemptCount, errMsg)
            firestoreRepo.updateAiExamJobStatus(
                jobId = jobId,
                status = "FAILED",
                extractedCount = 0,
                progressPct = 0,
                stageMessage = "विफल — पुनः प्रयास करें",
                attemptCount = attemptCount,
                failureLog = updatedLog,
                errorMessage = errMsg
            )
            _aiState.value = AiPipelineUiState.Error("AI विश्लेषण में अधिक समय लगा। जॉब इतिहास से पुनः प्रयास करें।")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("AdminVM", "AI exam extraction failed", e)
            val errMsg = e.localizedMessage ?: "AI निष्कर्षण विफल रहा।"
            val updatedLog = appendFailureLog(previousFailureLog, attemptCount, errMsg)
            firestoreRepo.updateAiExamJobStatus(
                jobId = jobId,
                status = "FAILED",
                extractedCount = 0,
                progressPct = 0,
                stageMessage = "विफल — पुनः प्रयास करें",
                attemptCount = attemptCount,
                failureLog = updatedLog,
                errorMessage = errMsg
            )
            _aiState.value = AiPipelineUiState.Error(errMsg)
        } finally {
            activeAiJobIds.remove(jobId)
        }
    }

    private fun appendFailureLog(existingLog: String, attempt: Long, reason: String): String {
        val ts = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date())
        val entry = "[प्रयास #$attempt @ $ts] $reason"
        return if (existingLog.isBlank()) entry else "$existingLog\n$entry"
    }

    fun generatePatternMatchedMcqs(subjectId: String, count: Int) {
        viewModelScope.launch {
            if (!requireAdminAuthorized()) return@launch
            _aiState.value = AiPipelineUiState.Running("अनुमोदित नोट्स और सक्रिय ब्लूप्रिंट के आधार पर AI प्रश्न तैयार किए जा रहे हैं...")
            try {
                val notes = contentRepo.getNotesForSubject(subjectId, limit = 18)
                if (notes.isEmpty()) {
                    _aiState.value = AiPipelineUiState.Error("इस विषय में कोई अनुमोदित नोट उपलब्ध नहीं है।")
                    return@launch
                }
                val activeBlueprint = blueprints.value.firstOrNull { it.status == "APPROVED" }
                val existingStems = contentRepo.getAllExistingStemHashes()

                val genResult = aiRepo.generatePatternMatchedMcqs(
                    subjectId = subjectId,
                    sourceNotes = notes,
                    activeBlueprint = activeBlueprint,
                    existingStemHashes = existingStems,
                    count = count.coerceIn(3, 15),
                    adminUid = currentUserId
                )
                if (genResult.accepted.isEmpty()) {
                    _aiState.value = AiPipelineUiState.Error(
                        "अप्रमाणित/डुप्लिकेट फ़िल्टर (${genResult.rejectedCount} अस्वीकृत) के बाद कोई नया प्रश्न शेष नहीं रहा।"
                    )
                    return@launch
                }
                firestoreRepo.enqueueReviewItems(genResult.accepted)
                firestoreRepo.logAdminAction(
                    "AI_GENERATE_MCQS",
                    "ai_review_queue",
                    "Generated ${genResult.accepted.size} grounded MCQs (rejected ${genResult.rejectedCount}) for $subjectId"
                )
                val rejNote = if (genResult.rejectedCount > 0) " (${genResult.rejectedCount} अप्रमाणित/डुप्लिकेट अस्वीकृत)" else ""
                _aiState.value = AiPipelineUiState.Success(
                    "${genResult.accepted.size} नए ग्राउंडेड प्रश्न समीक्षा कतार में जोड़े गए$rejNote।"
                )
            } catch (e: TimeoutCancellationException) {
                Log.e("AdminVM", "AI MCQ generation timed out", e)
                _aiState.value = AiPipelineUiState.Error("AI प्रश्न निर्माण में समय सीमा समाप्त हुई। पुनः प्रयास करें।")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("AdminVM", "AI MCQ generation failed", e)
                _aiState.value = AiPipelineUiState.Error(e.localizedMessage ?: "AI प्रश्न निर्माण विफल रहा।")
            }
        }
    }

    fun approveBlueprint(bp: AiPatternBlueprint) {
        viewModelScope.launch {
            if (!requireAdminAuthorized()) return@launch
            val currentlyApprovedIds = blueprints.value.filter { it.status == "APPROVED" }.map { it.id }
            firestoreRepo.approveBlueprint(bp.id, currentlyApprovedIds)
                .onSuccess { _adminToast.value = "ब्लूप्रिंट v${bp.version} सक्रिय किया गया।" }
                .onFailure { _adminToast.value = friendlyFirestoreMessage(it) }
        }
    }

    fun approveReviewItem(
        item: AiReviewItem,
        editedTitleHi: String? = null,
        editedContentHi: String? = null,
        editedTopicHi: String? = null,
        editedQuestionHi: String? = null,
        editedOptionsHi: List<String>? = null,
        editedCorrectIndex: Int? = null,
        editedExplanationHi: String? = null
    ) {
        viewModelScope.launch {
            if (!requireAdminAuthorized()) return@launch
            firestoreRepo.approveReviewItem(
                item = item,
                editedTitleHi = editedTitleHi,
                editedContentHi = editedContentHi,
                editedTopicHi = editedTopicHi,
                editedQuestionHi = editedQuestionHi,
                editedOptionsHi = editedOptionsHi,
                editedCorrectIndex = editedCorrectIndex,
                editedExplanationHi = editedExplanationHi
            ).onSuccess {
                _adminToast.value = "स्वीकृत एवं शिक्षार्थियों के लिए प्रकाशित किया गया।"
            }.onFailure {
                _adminToast.value = it.localizedMessage ?: friendlyFirestoreMessage(it)
            }
        }
    }

    fun rejectReviewItem(itemId: String) {
        viewModelScope.launch {
            if (!requireAdminAuthorized()) return@launch
            firestoreRepo.rejectReviewItem(itemId)
                .onSuccess { _adminToast.value = "सुझाव अस्वीकृत किया गया।" }
                .onFailure { _adminToast.value = friendlyFirestoreMessage(it) }
        }
    }

    fun generateGroundedCurrentAffairs(subjectId: String, topicHi: String, count: Int = 5) {
        viewModelScope.launch {
            if (!requireAdminAuthorized()) return@launch
            val cleanTopic = topicHi.trim()
            if (cleanTopic.isBlank()) {
                _aiState.value = AiPipelineUiState.Error("कृपया करंट अफेर्स / वेब खोज का प्रकरण दर्ज करें।")
                return@launch
            }
            if (!ApiClient.isConfigured) {
                _aiState.value = AiPipelineUiState.Error("वेब-ग्राउंडिंग के लिए Cloud Run BACKEND_BASE_URL कॉन्फ़िगर होना आवश्यक है।")
                return@launch
            }
            _aiState.value = AiPipelineUiState.Running("Google Search वेब ग्राउंडिंग से प्रश्न तैयार हो रहे हैं...")
            _groundedCitations.value = emptyList()
            try {
                val res = ApiClient.service.generateGroundedContent(
                    GroundedGenerateRequestDto(
                        subjectId = subjectId,
                        topicHi = cleanTopic,
                        count = count.coerceIn(1, 10),
                        useWebSearch = true
                    )
                )
                _groundedCitations.value = res.citations
                _aiState.value = AiPipelineUiState.Success(
                    "${res.generatedCount} वेब-ग्राउंडेड प्रश्न समीक्षा कतार में जोड़े गए (${res.citations.size} स्रोत लिंक)।"
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("AdminVM", "Grounded generation failed", e)
                _aiState.value = AiPipelineUiState.Error(e.localizedMessage ?: "वेब-ग्राउंडेड निर्माण विफल रहा।")
            }
        }
    }

    fun refreshReports() {
        viewModelScope.launch {
            if (!requireAdminAuthorized()) return@launch
            _isLoadingReports.value = true
            try {
                if (ApiClient.isConfigured) {
                    val res = ApiClient.service.getAdminReports(status = "OPEN")
                    _openReports.value = res.reports
                } else {
                    firestoreRepo.fetchOpenQuestionReports(status = "OPEN")
                        .onSuccess { _openReports.value = it }
                        .onFailure { _adminToast.value = friendlyFirestoreMessage(it) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("AdminVM", "Report fetch failed", e)
                firestoreRepo.fetchOpenQuestionReports(status = "OPEN")
                    .onSuccess { _openReports.value = it }
            } finally {
                _isLoadingReports.value = false
            }
        }
    }

    fun resolveReport(
        report: AdminReportDto,
        editedQuestionHi: String?,
        editedOptionsHi: List<String>?,
        editedCorrectIndex: Int?,
        editedExplanationHi: String?,
        resolutionNote: String
    ) {
        viewModelScope.launch {
            if (!requireAdminAuthorized()) return@launch
            val mcqUpdates = buildMap<String, Any?> {
                if (!editedQuestionHi.isNullOrBlank()) put("questionHi", editedQuestionHi.trim())
                if (editedOptionsHi != null && editedOptionsHi.size == 4 && editedOptionsHi.all { it.isNotBlank() }) {
                    put("optionsHi", editedOptionsHi.map { it.trim() })
                }
                if (editedCorrectIndex != null && editedCorrectIndex in 0..3) {
                    put("correctIndex", editedCorrectIndex)
                }
                if (!editedExplanationHi.isNullOrBlank()) put("explanationHi", editedExplanationHi.trim())
            }
            try {
                if (ApiClient.isConfigured) {
                    ApiClient.service.resolveReport(
                        reportId = report.id,
                        payload = ResolveReportRequestDto(
                            mcqUpdates = mcqUpdates,
                            resolutionNote = resolutionNote.trim()
                        )
                    )
                } else {
                    if (mcqUpdates.isNotEmpty() && report.mcqId.isNotBlank()) {
                        val existingMcq = contentRepo.getMcqsByIds(listOf(report.mcqId)).firstOrNull()
                        if (existingMcq != null) {
                            val updatedMcq = existingMcq.copy(
                                questionHi = (mcqUpdates["questionHi"] as? String) ?: existingMcq.questionHi,
                                option0Hi = (mcqUpdates["optionsHi"] as? List<*>)?.getOrNull(0)?.toString() ?: existingMcq.option0Hi,
                                option1Hi = (mcqUpdates["optionsHi"] as? List<*>)?.getOrNull(1)?.toString() ?: existingMcq.option1Hi,
                                option2Hi = (mcqUpdates["optionsHi"] as? List<*>)?.getOrNull(2)?.toString() ?: existingMcq.option2Hi,
                                option3Hi = (mcqUpdates["optionsHi"] as? List<*>)?.getOrNull(3)?.toString() ?: existingMcq.option3Hi,
                                correctIndex = (mcqUpdates["correctIndex"] as? Int) ?: existingMcq.correctIndex,
                                explanationHi = (mcqUpdates["explanationHi"] as? String) ?: existingMcq.explanationHi
                            )
                            contentRepo.updateMcq(updatedMcq)
                            firestoreRepo.updatePublishedContentMcq(updatedMcq)
                        }
                    }
                    firestoreRepo.resolveQuestionReport(report.id, resolutionNote.trim()).getOrThrow()
                }
                _openReports.value = _openReports.value.filterNot { it.id == report.id }
                _adminToast.value = "रिपोर्ट #${report.id.take(8)} सफलतापूर्वक सुलझाई गई।"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("AdminVM", "Resolve report failed", e)
                _adminToast.value = e.localizedMessage ?: "रिपोर्ट निस्तारण विफल रहा।"
            }
        }
    }

    suspend fun loadMcqForReport(mcqId: String): McqEntity? {
        if (mcqId.isBlank()) return null
        return contentRepo.getMcqsByIds(listOf(mcqId)).firstOrNull()
    }

    private fun unwrapError(tag: String, err: Throwable) {
        val fs = generateSequence(err) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fs == null && err is CancellationException) throw err
        val root = fs ?: err
        Log.w("AdminVM", "Admin stream error ($tag)", root)
        _adminToast.value = friendlyFirestoreMessage(root)
    }
}
