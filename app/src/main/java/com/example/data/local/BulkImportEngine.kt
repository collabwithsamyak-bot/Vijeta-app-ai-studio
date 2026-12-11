package com.example.data.local

import android.content.Context
import android.net.Uri
import android.util.JsonReader
import android.util.JsonToken
import android.util.JsonWriter
import android.util.Log
import androidx.room.withTransaction
import com.example.core.Taxonomy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "BulkImportEngine"
const val DEFAULT_IMPORT_BATCH_SIZE = 400

class BulkImportEngine(
    private val context: Context,
    private val db: VijetaDatabase
) {
    private val noteDao = db.noteDao()
    private val flashcardDao = db.flashcardDao()
    private val mcqDao = db.mcqDao()
    private val importJobDao = db.importJobDao()
    private val importBatchDao = db.importBatchDao()
    private val importMutex = Mutex()
    private val pauseFlags = ConcurrentHashMap<String, AtomicBoolean>()

    fun requestPause(jobId: String) {
        pauseFlags.getOrPut(jobId) { AtomicBoolean(false) }.set(true)
    }

    suspend fun analyzeUri(
        uri: Uri,
        filename: String,
        importType: ImportType,
        batchSize: Int = DEFAULT_IMPORT_BATCH_SIZE,
        onReadingProgress: (Float) -> Unit
    ): Result<ValidationPreview> = withContext(Dispatchers.IO) {
        val estimatedSize = runCatching {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: -1L
        }.getOrDefault(-1L)

        val stream = context.contentResolver.openInputStream(uri)
            ?: return@withContext Result.failure(IllegalStateException("फ़ाइल खोली नहीं जा सकी।"))

        stream.use { input ->
            analyzeStream(
                inputStream = input,
                estimatedSizeBytes = estimatedSize,
                filename = filename,
                importType = importType,
                batchSize = batchSize,
                onReadingProgress = onReadingProgress
            )
        }
    }

    suspend fun analyzeStream(
        inputStream: InputStream,
        estimatedSizeBytes: Long,
        filename: String,
        importType: ImportType,
        batchSize: Int = DEFAULT_IMPORT_BATCH_SIZE,
        onReadingProgress: (Float) -> Unit
    ): Result<ValidationPreview> = withContext(Dispatchers.IO) {
        val boundedBatchSize = batchSize.coerceIn(300, 500)
        val jobId = "imp_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val stagingRoot = File(context.filesDir, "import_staging").apply { mkdirs() }
        val jobDir = File(stagingRoot, jobId).apply { mkdirs() }
        val stagedJsonFile = File(jobDir, "source.json")
        val errorFile = File(jobDir, "error_report.csv")

        try {
            // Stage 1: Stream file to local disk + compute SHA-256 + real byte progress
            val initialJob = ImportJobEntity(
                id = jobId,
                filename = filename,
                fileSizeBytes = estimatedSizeBytes.coerceAtLeast(0L),
                sha256Checksum = "",
                importType = importType.name,
                totalRecords = 0,
                processedRecords = 0,
                importedCount = 0,
                failedCount = 0,
                skippedDuplicates = 0,
                currentBatch = 0,
                totalBatches = 0,
                status = "READING",
                stagedJsonPath = stagedJsonFile.absolutePath,
                stagingDirPath = jobDir.absolutePath,
                batchSize = boundedBatchSize
            )
            importJobDao.upsert(initialJob)

            val digest = MessageDigest.getInstance("SHA-256")
            var totalBytes = 0L
            BufferedInputStream(inputStream, 64 * 1024).use { bis ->
                BufferedOutputStream(FileOutputStream(stagedJsonFile), 64 * 1024).use { bos ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = bis.read(buffer)
                        if (read <= 0) break
                        digest.update(buffer, 0, read)
                        bos.write(buffer, 0, read)
                        totalBytes += read
                        if (estimatedSizeBytes > 0L) {
                            onReadingProgress((totalBytes.toFloat() / estimatedSizeBytes.toFloat()).coerceIn(0f, 0.99f))
                        }
                    }
                    bos.flush()
                }
            }
            onReadingProgress(1f)

            val checksum = digest.digest().joinToString("") { "%02x".format(it) }
            val actualSize = stagedJsonFile.length()

            // Stage 2 & 3: Streaming validation + duplicate detection
            importJobDao.upsert(
                initialJob.copy(
                    fileSizeBytes = actualSize,
                    sha256Checksum = checksum,
                    status = "VALIDATING",
                    updatedAt = System.currentTimeMillis()
                )
            )

            val duplicateMatches = importJobDao.findCompletedDuplicates(checksum, filename, actualSize)
            val duplicateWarning = duplicateMatches.firstOrNull()?.let { match ->
                if (match.sha256Checksum == checksum) {
                    "चेतावनी: समान SHA-256 चेकसम वाली फ़ाइल (${match.filename}) पहले ही इम्पोर्ट हो चुकी है।"
                } else {
                    "चेतावनी: समान नाम व आकार वाली फ़ाइल (${match.filename}, ${match.fileSizeBytes} bytes) पहले ही इम्पोर्ट हो चुकी है।"
                }
            }

            val existingCount = when (importType) {
                ImportType.NOTES -> noteDao.getTotalCount(includeCa = 1)
                ImportType.FLASHCARDS -> flashcardDao.getTotalCount()
                ImportType.MCQS -> mcqDao.getTotalCount(includeCa = 1)
            }
            val existingStems = if (importType == ImportType.MCQS) {
                mcqDao.getAllStemHashes().toHashSet()
            } else {
                hashSetOf()
            }
            val existingTitleOrFrontHashes = when (importType) {
                ImportType.NOTES -> noteDao.getAllTitles().mapTo(HashSet()) { Taxonomy.sha256Hex(Taxonomy.normalizeStemForDedup(it)) }
                ImportType.FLASHCARDS -> flashcardDao.getAllFronts().mapTo(HashSet()) { Taxonomy.sha256Hex(Taxonomy.normalizeStemForDedup(it)) }
                ImportType.MCQS -> emptySet()
            }
            val intraFileStems = HashSet<String>()

            val subjectDist = linkedMapOf<String, Int>()
            val errorSamples = mutableListOf<String>()
            var detected = 0
            var validCount = 0
            var invalidCount = 0
            var duplicateStems = 0
            var existingMatchingRecords = 0

            val batches = mutableListOf<ImportBatchEntity>()
            val noteChunk = ArrayList<NoteEntity>(boundedBatchSize)
            val cardChunk = ArrayList<FlashcardEntity>(boundedBatchSize)
            val mcqChunk = ArrayList<McqEntity>(boundedBatchSize)
            val sampleNotes = ArrayList<NoteEntity>(10)
            val sampleCards = ArrayList<FlashcardEntity>(10)
            val sampleMcqs = ArrayList<McqEntity>(10)

            var batchIndex = 0
            fun flushChunk() {
                val count = when (importType) {
                    ImportType.NOTES -> noteChunk.size
                    ImportType.FLASHCARDS -> cardChunk.size
                    ImportType.MCQS -> mcqChunk.size
                }
                if (count == 0) return
                val chunkFile = File(jobDir, "batch_${batchIndex}.json")
                writeChunkFile(chunkFile, importType, noteChunk, cardChunk, mcqChunk)
                batches.add(
                    ImportBatchEntity(
                        batchKey = "${jobId}_b_${batchIndex}",
                        jobId = jobId,
                        batchIndex = batchIndex,
                        recordCount = count,
                        chunkFilePath = chunkFile.absolutePath,
                        status = "PENDING"
                    )
                )
                batchIndex++
                noteChunk.clear()
                cardChunk.clear()
                mcqChunk.clear()
            }

            BufferedWriter(OutputStreamWriter(FileOutputStream(errorFile), Charsets.UTF_8)).use { errWriter ->
                // UTF-8 BOM for spreadsheet compatibility
                errWriter.write("\uFEFFRowIndex,ImportType,Reason\n")

                fun recordError(rowIdx: Int, reason: String) {
                    invalidCount++
                    val line = "${importType.name} #$rowIdx: $reason"
                    if (errorSamples.size < 200) errorSamples.add(line)
                    val safeReason = reason.replace("\"", "\"\"")
                    errWriter.write("$rowIdx,${importType.name},\"$safeReason\"\n")
                }

                JsonReader(
                    BufferedReader(
                        InputStreamReader(FileInputStream(stagedJsonFile), Charsets.UTF_8),
                        64 * 1024
                    )
                ).use { reader ->
                    reader.isLenient = true
                    if (reader.peek() != JsonToken.BEGIN_ARRAY) {
                        throw IllegalArgumentException("JSON फ़ाइल के शीर्ष स्तर पर [...] सरणी (Array) होनी चाहिए।")
                    }
                    reader.beginArray()
                    var rowIdx = 0
                    while (reader.hasNext()) {
                        if (reader.peek() != JsonToken.BEGIN_OBJECT) {
                            reader.skipValue()
                            detected++
                            recordError(rowIdx, "JSON ऑब्जेक्ट मान्य नहीं है।")
                            rowIdx++
                            continue
                        }
                        detected++
                        val obj = readObjectFields(reader)
                        when (importType) {
                            ImportType.NOTES -> {
                                val rawSid = obj.optStr("subjectId")
                                val sid = Taxonomy.normalizeSubjectId(rawSid)
                                val titleHi = obj.optStr("title_hi").trim()
                                val contentHi = obj.optStr("content_hi").trim()
                                val titleEn = obj.optStr("title_en").trim()
                                val contentEn = obj.optStr("content_en").trim()
                                if (sid == null) {
                                    recordError(rowIdx, "अमान्य subjectId '$rawSid'")
                                } else if (titleHi.isEmpty() && titleEn.isEmpty()) {
                                    recordError(rowIdx, "शीर्षक (title_hi/title_en) रिक्त है।")
                                } else {
                                    val resolvedTitle = Taxonomy.resolveHindiText(titleHi, titleEn)
                                    val hash = Taxonomy.sha256Hex(Taxonomy.normalizeStemForDedup(resolvedTitle))
                                    if (hash in existingTitleOrFrontHashes) existingMatchingRecords++
                                    subjectDist[sid] = (subjectDist[sid] ?: 0) + 1
                                    val entity = NoteEntity(
                                        id = "imp_${checksum.take(10)}_n_$rowIdx",
                                        titleHi = resolvedTitle,
                                        contentHi = Taxonomy.resolveHindiText(contentHi, contentEn),
                                        titleEn = titleEn,
                                        contentEn = contentEn,
                                        subjectId = sid,
                                        topicHi = obj.optStr("topic_hi").trim().ifBlank { resolvedTitle.take(40) },
                                        isCurrentAffairs = obj.optBool("isCurrentAffairs", false),
                                        source = "bulk_json"
                                    )
                                    noteChunk.add(entity)
                                    if (sampleNotes.size < 10) sampleNotes.add(entity)
                                    validCount++
                                    if (noteChunk.size >= boundedBatchSize) flushChunk()
                                }
                            }
                            ImportType.FLASHCARDS -> {
                                val rawSid = obj.optStr("subjectId")
                                val sid = Taxonomy.normalizeSubjectId(rawSid)
                                val frontHi = obj.optStr("front_hi").trim()
                                val backHi = obj.optStr("back_hi").trim()
                                val frontEn = obj.optStr("front_en").trim()
                                val backEn = obj.optStr("back_en").trim()
                                if (sid == null) {
                                    recordError(rowIdx, "अमान्य subjectId '$rawSid'")
                                } else if ((frontHi.isEmpty() && frontEn.isEmpty()) || (backHi.isEmpty() && backEn.isEmpty())) {
                                    recordError(rowIdx, "front या back रिक्त है।")
                                } else {
                                    val resolvedFront = Taxonomy.resolveHindiText(frontHi, frontEn)
                                    val hash = Taxonomy.sha256Hex(Taxonomy.normalizeStemForDedup(resolvedFront))
                                    if (hash in existingTitleOrFrontHashes) existingMatchingRecords++
                                    subjectDist[sid] = (subjectDist[sid] ?: 0) + 1
                                    val entity = FlashcardEntity(
                                        id = "imp_${checksum.take(10)}_fc_$rowIdx",
                                        frontHi = resolvedFront,
                                        backHi = Taxonomy.resolveHindiText(backHi, backEn),
                                        frontEn = frontEn,
                                        backEn = backEn,
                                        subjectId = sid,
                                        topicHi = obj.optStr("topic_hi").trim().ifBlank { Taxonomy.getSubjectTitleHi(sid) }
                                    )
                                    cardChunk.add(entity)
                                    if (sampleCards.size < 10) sampleCards.add(entity)
                                    validCount++
                                    if (cardChunk.size >= boundedBatchSize) flushChunk()
                                }
                            }
                            ImportType.MCQS -> {
                                val rawSid = obj.optStr("subjectId")
                                val sid = Taxonomy.normalizeSubjectId(rawSid)
                                val qHi = obj.optStr("question_hi").trim()
                                val qEn = obj.optStr("question_en").trim()
                                val optsHi = obj.optStrList("options_hi")
                                val optsEn = obj.optStrList("options_en")
                                val ci = obj.optInt("correctIndex", -1)

                                if (sid == null) {
                                    recordError(rowIdx, "अमान्य subjectId '$rawSid'")
                                } else if (qHi.isEmpty() && qEn.isEmpty()) {
                                    recordError(rowIdx, "प्रश्न (question_hi/question_en) रिक्त है।")
                                } else {
                                    val activeCount = when {
                                        optsHi.isNotEmpty() -> optsHi.size
                                        else -> optsEn.size
                                    }
                                    if (activeCount != 4 || (optsHi.isNotEmpty() && optsHi.size != 4)) {
                                        recordError(rowIdx, "विकल्पों की संख्या ठीक 4 होनी चाहिए (पाए गए: $activeCount)।")
                                    } else {
                                        val resolvedOpts = (0 until 4).map { idx ->
                                            Taxonomy.resolveHindiText(optsHi.getOrNull(idx), optsEn.getOrNull(idx))
                                        }
                                        if (resolvedOpts.any { it.isBlank() }) {
                                            recordError(rowIdx, "कोई विकल्प रिक्त नहीं हो सकता।")
                                        } else if (ci !in 0..3) {
                                            recordError(rowIdx, "correctIndex ($ci) 0 से 3 के बीच होना चाहिए।")
                                        } else {
                                            val resolvedQ = Taxonomy.resolveHindiText(qHi, qEn)
                                            val stemHash = Taxonomy.sha256Hex(Taxonomy.normalizeStemForDedup(resolvedQ))
                                            val matchesDb = stemHash in existingStems
                                            val matchesIntra = !intraFileStems.add(stemHash)
                                            if (matchesDb) existingMatchingRecords++
                                            if (matchesDb || matchesIntra) duplicateStems++

                                            subjectDist[sid] = (subjectDist[sid] ?: 0) + 1
                                            val entity = McqEntity(
                                                id = "imp_${checksum.take(10)}_m_$rowIdx",
                                                questionHi = resolvedQ,
                                                option0Hi = resolvedOpts[0],
                                                option1Hi = resolvedOpts[1],
                                                option2Hi = resolvedOpts[2],
                                                option3Hi = resolvedOpts[3],
                                                correctIndex = ci,
                                                explanationHi = Taxonomy.resolveHindiText(
                                                    obj.optStr("explanation_hi"),
                                                    obj.optStr("explanation_en")
                                                ),
                                                subjectId = sid,
                                                topicHi = obj.optStr("topic_hi").trim().ifBlank { "विविध" },
                                                questionEn = qEn,
                                                explanationEn = obj.optStr("explanation_en").trim(),
                                                source = obj.optStr("source").ifBlank { "bulk_json" },
                                                isAiGenerated = obj.optBool("isAIgenerated", false),
                                                isCurrentAffairs = obj.optBool("isCurrentAffairs", false),
                                                examSource = obj.optStr("examSource"),
                                                difficulty = obj.optStr("difficulty").ifBlank { "मध्यम" },
                                                blueprintId = obj.optStr("blueprintId"),
                                                stemHash = stemHash,
                                                option0En = optsEn.getOrElse(0) { "" },
                                                option1En = optsEn.getOrElse(1) { "" },
                                                option2En = optsEn.getOrElse(2) { "" },
                                                option3En = optsEn.getOrElse(3) { "" }
                                            )
                                            mcqChunk.add(entity)
                                            if (sampleMcqs.size < 10) sampleMcqs.add(entity)
                                            validCount++
                                            if (mcqChunk.size >= boundedBatchSize) flushChunk()
                                        }
                                    }
                                }
                            }
                        }
                        rowIdx++
                    }
                    reader.endArray()
                }
            }

            flushChunk()

            val totalBatches = batches.size
            val readyStatus = if (validCount > 0) "READY" else "FAILED"
            val distJson = JSONObject(subjectDist).toString()
            val errorText = errorSamples.joinToString("\n")

            val readyJob = ImportJobEntity(
                id = jobId,
                filename = filename,
                fileSizeBytes = actualSize,
                sha256Checksum = checksum,
                importType = importType.name,
                totalRecords = detected,
                processedRecords = 0,
                importedCount = 0,
                failedCount = invalidCount,
                skippedDuplicates = 0,
                currentBatch = 0,
                totalBatches = totalBatches,
                status = readyStatus,
                errorReportText = errorText,
                stagedJsonPath = stagedJsonFile.absolutePath,
                stagingDirPath = jobDir.absolutePath,
                batchSize = boundedBatchSize,
                subjectDistributionJson = distJson,
                duplicateStemCount = duplicateStems,
                existingRecordsCount = if (existingMatchingRecords > 0) existingMatchingRecords else existingCount,
                errorReportPath = errorFile.absolutePath,
                duplicateFileWarning = duplicateWarning.orEmpty()
            )
            db.withTransaction {
                importJobDao.upsert(readyJob)
                if (batches.isNotEmpty()) {
                    importBatchDao.upsertAll(batches)
                }
            }

            Result.success(
                ValidationPreview(
                    jobId = jobId,
                    filename = filename,
                    fileSizeBytes = actualSize,
                    sha256Checksum = checksum,
                    importType = importType,
                    detectedRecords = detected,
                    validNotes = sampleNotes,
                    validFlashcards = sampleCards,
                    validMcqs = sampleMcqs,
                    validCount = validCount,
                    invalidCount = invalidCount,
                    subjectDistribution = subjectDist,
                    validationErrors = errorSamples,
                    duplicateFileWarning = duplicateWarning,
                    duplicateStemCount = duplicateStems,
                    existingRecordsCount = existingMatchingRecords,
                    totalCollectionRecords = existingCount,
                    stagedJsonPath = stagedJsonFile.absolutePath,
                    stagingDirPath = jobDir.absolutePath,
                    totalBatches = totalBatches,
                    batchSize = boundedBatchSize,
                    errorReportPath = errorFile.absolutePath
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Streaming analyze failed", e)
            val failJob = ImportJobEntity(
                id = jobId,
                filename = filename,
                fileSizeBytes = stagedJsonFile.length(),
                sha256Checksum = "",
                importType = importType.name,
                totalRecords = 0,
                processedRecords = 0,
                importedCount = 0,
                failedCount = 0,
                skippedDuplicates = 0,
                currentBatch = 0,
                totalBatches = 0,
                status = "FAILED",
                errorReportText = e.localizedMessage ?: "JSON विश्लेषण त्रुटि",
                stagedJsonPath = stagedJsonFile.absolutePath,
                stagingDirPath = jobDir.absolutePath,
                batchSize = boundedBatchSize
            )
            importJobDao.upsert(failJob)
            Result.failure(e)
        }
    }

    suspend fun runOrResumeJob(
        jobId: String,
        skipDuplicates: Boolean = true,
        replaceCollection: Boolean = false,
        replaceSubjectId: String? = null,
        retryFailedOnly: Boolean = false,
        allowDuplicateFile: Boolean = true,
        onBatchProgress: suspend (ImportJobEntity) -> Unit = {},
        onBatchPublish: (suspend (ImportType, List<NoteEntity>, List<FlashcardEntity>, List<McqEntity>) -> Result<Unit>)? = null,
        batchFailureInjector: ((batchIndex: Int) -> Boolean)? = null
    ): Result<ImportJobEntity> = importMutex.withLock {
        withContext(Dispatchers.IO) {
            val pauseFlag = pauseFlags.getOrPut(jobId) { AtomicBoolean(false) }
            pauseFlag.set(false)

            val initialJob = importJobDao.getById(jobId)
                ?: return@withContext Result.failure(IllegalStateException("इम्पोर्ट जॉब ($jobId) नहीं मिला।"))
            val batches = importBatchDao.getBatchesForJob(jobId)
            if (batches.isEmpty()) {
                return@withContext Result.failure(IllegalStateException("इस जॉब के लिए कोई बैच फ़ाइल उपलब्ध नहीं है।"))
            }
            if (!allowDuplicateFile && initialJob.duplicateFileWarning.isNotBlank() && initialJob.currentBatch == 0) {
                return@withContext Result.failure(IllegalStateException(initialJob.duplicateFileWarning))
            }

            val importType = ImportType.entries.firstOrNull { it.name == initialJob.importType } ?: ImportType.MCQS

            try {
                val hasAnyCompleted = batches.any { it.status == "COMPLETED" }
                if (replaceCollection && !hasAnyCompleted) {
                    db.withTransaction {
                        when (importType) {
                            ImportType.NOTES -> if (replaceSubjectId == null) noteDao.clearAll() else noteDao.clearSubject(replaceSubjectId)
                            ImportType.FLASHCARDS -> if (replaceSubjectId == null) flashcardDao.clearAll() else flashcardDao.clearSubject(replaceSubjectId)
                            ImportType.MCQS -> if (replaceSubjectId == null) mcqDao.clearAll() else mcqDao.clearSubject(replaceSubjectId)
                        }
                    }
                }

                var job = initialJob.copy(
                    status = "PROCESSING",
                    skipDuplicates = skipDuplicates,
                    replaceCollection = replaceCollection,
                    updatedAt = System.currentTimeMillis()
                )
                importJobDao.upsert(job)
                onBatchProgress(job)

                val existingStems = if (skipDuplicates && importType == ImportType.MCQS) {
                    mcqDao.getAllStemHashes().toHashSet()
                } else {
                    hashSetOf()
                }

                val targetBatches = batches.filter { b ->
                    if (retryFailedOnly) {
                        b.status == "FAILED" || b.status == "PENDING" || b.status == "PROCESSING"
                    } else {
                        b.status != "COMPLETED"
                    }
                }

                for (batch in targetBatches) {
                    if (pauseFlag.get()) {
                        job = recomputeJobTotals(job, statusOverride = "PAUSED")
                        importJobDao.upsert(job)
                        onBatchProgress(job)
                        return@withContext Result.success(job)
                    }

                    importBatchDao.upsert(
                        batch.copy(
                            status = "PROCESSING",
                            attempts = batch.attempts + 1,
                            updatedAt = System.currentTimeMillis()
                        )
                    )

                    try {
                        if (batchFailureInjector?.invoke(batch.batchIndex) == true) {
                            throw IllegalStateException("बैच #${batch.batchIndex + 1} सर्वर लेखन त्रुटि")
                        }
                        val chunkFile = File(batch.chunkFilePath)
                        if (!chunkFile.exists()) {
                            throw IllegalStateException("बैच फ़ाइल उपलब्ध नहीं है: ${chunkFile.name}")
                        }

                        var batchImported = 0
                        var batchSkipped = 0
                        when (importType) {
                            ImportType.NOTES -> {
                                val chunk = readNotesChunk(chunkFile)
                                if (chunk.isNotEmpty() && onBatchPublish != null) {
                                    onBatchPublish(ImportType.NOTES, chunk, emptyList(), emptyList()).getOrThrow()
                                }
                                db.withTransaction {
                                    noteDao.upsertAll(chunk)
                                    batchImported = chunk.size
                                    importBatchDao.upsert(
                                        batch.copy(
                                            importedCount = batchImported,
                                            skippedCount = 0,
                                            failedCount = 0,
                                            status = "COMPLETED",
                                            errorMessage = "",
                                            attempts = batch.attempts + 1,
                                            updatedAt = System.currentTimeMillis()
                                        )
                                    )
                                }
                            }
                            ImportType.FLASHCARDS -> {
                                val chunk = readFlashcardsChunk(chunkFile)
                                if (chunk.isNotEmpty() && onBatchPublish != null) {
                                    onBatchPublish(ImportType.FLASHCARDS, emptyList(), chunk, emptyList()).getOrThrow()
                                }
                                db.withTransaction {
                                    flashcardDao.upsertAll(chunk)
                                    batchImported = chunk.size
                                    importBatchDao.upsert(
                                        batch.copy(
                                            importedCount = batchImported,
                                            skippedCount = 0,
                                            failedCount = 0,
                                            status = "COMPLETED",
                                            errorMessage = "",
                                            attempts = batch.attempts + 1,
                                            updatedAt = System.currentTimeMillis()
                                        )
                                    )
                                }
                            }
                            ImportType.MCQS -> {
                                val chunk = readMcqsChunk(chunkFile)
                                val accepted = if (skipDuplicates) {
                                    chunk.filter { mcq ->
                                        if (mcq.stemHash !in existingStems) true
                                        else {
                                            batchSkipped++
                                            false
                                        }
                                    }.distinctBy { it.stemHash }
                                } else {
                                    chunk
                                }
                                batchSkipped = chunk.size - accepted.size
                                if (accepted.isNotEmpty() && onBatchPublish != null) {
                                    onBatchPublish(ImportType.MCQS, emptyList(), emptyList(), accepted).getOrThrow()
                                }
                                accepted.forEach { existingStems.add(it.stemHash) }
                                db.withTransaction {
                                    if (accepted.isNotEmpty()) {
                                        mcqDao.upsertAll(accepted)
                                    }
                                    batchImported = accepted.size
                                    importBatchDao.upsert(
                                        batch.copy(
                                            importedCount = batchImported,
                                            skippedCount = batchSkipped,
                                            failedCount = 0,
                                            status = "COMPLETED",
                                            errorMessage = "",
                                            attempts = batch.attempts + 1,
                                            updatedAt = System.currentTimeMillis()
                                        )
                                    )
                                }
                            }
                        }

                        job = recomputeJobTotals(job, statusOverride = "PROCESSING")
                        importJobDao.upsert(job)
                        onBatchProgress(job)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        val msg = e.localizedMessage ?: "बैच त्रुटि"
                        Log.e(TAG, "Batch ${batch.batchIndex} failed for job $jobId", e)
                        importBatchDao.upsert(
                            batch.copy(
                                failedCount = batch.recordCount,
                                status = "FAILED",
                                errorMessage = msg,
                                attempts = batch.attempts + 1,
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                        appendBatchErrorToReport(job, batch.batchIndex, msg)
                        job = recomputeJobTotals(
                            job.copy(
                                errorReportText = (listOf(job.errorReportText, "Batch #${batch.batchIndex + 1}: $msg")
                                    .filter { it.isNotBlank() }.joinToString("\n")).take(6000)
                            ),
                            statusOverride = "PROCESSING"
                        )
                        importJobDao.upsert(job)
                        onBatchProgress(job)
                    }
                }

                val latestBatches = importBatchDao.getBatchesForJob(jobId)
                val failedBatchCount = latestBatches.count { it.status == "FAILED" }
                val completedBatchCount = latestBatches.count { it.status == "COMPLETED" }
                val finalStatus = when {
                    failedBatchCount > 0 && completedBatchCount > 0 -> "PARTIAL_FAILURE"
                    failedBatchCount > 0 -> "FAILED"
                    completedBatchCount == latestBatches.size -> "COMPLETED"
                    else -> "PAUSED"
                }

                job = recomputeJobTotals(job, statusOverride = finalStatus)
                importJobDao.upsert(job)
                onBatchProgress(job)

                if (finalStatus == "COMPLETED") {
                    cleanupStagingChunksOnly(job)
                }

                Result.success(job)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Import execution failed for $jobId", e)
                val failedJob = recomputeJobTotals(
                    initialJob.copy(errorReportText = "${initialJob.errorReportText}\n${e.localizedMessage}".trim()),
                    statusOverride = "FAILED"
                )
                importJobDao.upsert(failedJob)
                onBatchProgress(failedJob)
                Result.failure(e)
            }
        }
    }

    suspend fun getBatchesForJob(jobId: String): List<ImportBatchEntity> =
        withContext(Dispatchers.IO) { importBatchDao.getBatchesForJob(jobId) }

    fun observeBatchesForJob(jobId: String) = importBatchDao.observeBatchesForJob(jobId)

    suspend fun getRecoverableJobs(): List<ImportJobEntity> =
        withContext(Dispatchers.IO) { importJobDao.getRecoverableJobs() }

    suspend fun getErrorReportContent(job: ImportJobEntity): String = withContext(Dispatchers.IO) {
        val file = if (job.errorReportPath.isNotBlank()) File(job.errorReportPath) else null
        if (file != null && file.exists()) {
            file.readText(Charsets.UTF_8)
        } else {
            buildString {
                appendLine("JobId,Filename,ImportType,Status,TotalRecords,Imported,SkippedDuplicates,Failed")
                appendLine("${job.id},${job.filename},${job.importType},${job.status},${job.totalRecords},${job.importedCount},${job.skippedDuplicates},${job.failedCount}")
                if (job.errorReportText.isNotBlank()) {
                    appendLine()
                    appendLine("Details:")
                    appendLine(job.errorReportText)
                }
            }
        }
    }

    private suspend fun recomputeJobTotals(base: ImportJobEntity, statusOverride: String): ImportJobEntity {
        val allBatches = importBatchDao.getBatchesForJob(base.id)
        val importedSum = allBatches.sumOf { it.importedCount }
        val skippedSum = allBatches.sumOf { it.skippedCount }
        val completedBatches = allBatches.count { it.status == "COMPLETED" }
        val processedSum = allBatches.filter { it.status == "COMPLETED" }.sumOf { it.recordCount }
        val failedInBatches = allBatches.filter { it.status == "FAILED" }.sumOf { it.recordCount }
        val validationInvalidCount = (base.totalRecords - allBatches.sumOf { it.recordCount }).coerceAtLeast(0)
        return base.copy(
            processedRecords = processedSum,
            importedCount = importedSum,
            skippedDuplicates = skippedSum,
            failedCount = validationInvalidCount + failedInBatches,
            currentBatch = completedBatches,
            totalBatches = allBatches.size,
            status = statusOverride,
            updatedAt = System.currentTimeMillis()
        )
    }

    private fun appendBatchErrorToReport(job: ImportJobEntity, batchIdx: Int, msg: String) {
        if (job.errorReportPath.isBlank()) return
        runCatching {
            File(job.errorReportPath).appendText("Batch#${batchIdx + 1},${job.importType},\"${msg.replace("\"", "\"\"")}\"\n", Charsets.UTF_8)
        }
    }

    private fun cleanupStagingChunksOnly(job: ImportJobEntity) {
        if (job.stagingDirPath.isBlank()) return
        runCatching {
            val dir = File(job.stagingDirPath)
            if (dir.exists()) {
                dir.listFiles()?.forEach { f ->
                    if (f.name != "error_report.csv") {
                        f.delete()
                    }
                }
            }
        }
    }

    private fun writeChunkFile(
        chunkFile: File,
        importType: ImportType,
        notes: List<NoteEntity>,
        cards: List<FlashcardEntity>,
        mcqs: List<McqEntity>
    ) {
        JsonWriter(BufferedWriter(OutputStreamWriter(FileOutputStream(chunkFile), Charsets.UTF_8))).use { w ->
            w.beginArray()
            when (importType) {
                ImportType.NOTES -> notes.forEach { n ->
                    w.beginObject()
                    w.name("id").value(n.id)
                    w.name("titleHi").value(n.titleHi)
                    w.name("contentHi").value(n.contentHi)
                    w.name("titleEn").value(n.titleEn)
                    w.name("contentEn").value(n.contentEn)
                    w.name("subjectId").value(n.subjectId)
                    w.name("topicHi").value(n.topicHi)
                    w.name("isCurrentAffairs").value(n.isCurrentAffairs)
                    w.name("source").value(n.source)
                    w.endObject()
                }
                ImportType.FLASHCARDS -> cards.forEach { c ->
                    w.beginObject()
                    w.name("id").value(c.id)
                    w.name("frontHi").value(c.frontHi)
                    w.name("backHi").value(c.backHi)
                    w.name("frontEn").value(c.frontEn)
                    w.name("backEn").value(c.backEn)
                    w.name("subjectId").value(c.subjectId)
                    w.name("topicHi").value(c.topicHi)
                    w.endObject()
                }
                ImportType.MCQS -> mcqs.forEach { m ->
                    w.beginObject()
                    w.name("id").value(m.id)
                    w.name("questionHi").value(m.questionHi)
                    w.name("option0Hi").value(m.option0Hi)
                    w.name("option1Hi").value(m.option1Hi)
                    w.name("option2Hi").value(m.option2Hi)
                    w.name("option3Hi").value(m.option3Hi)
                    w.name("correctIndex").value(m.correctIndex.toLong())
                    w.name("explanationHi").value(m.explanationHi)
                    w.name("subjectId").value(m.subjectId)
                    w.name("topicHi").value(m.topicHi)
                    w.name("questionEn").value(m.questionEn)
                    w.name("explanationEn").value(m.explanationEn)
                    w.name("source").value(m.source)
                    w.name("isAiGenerated").value(m.isAiGenerated)
                    w.name("isCurrentAffairs").value(m.isCurrentAffairs)
                    w.name("examSource").value(m.examSource)
                    w.name("difficulty").value(m.difficulty)
                    w.name("blueprintId").value(m.blueprintId)
                    w.name("stemHash").value(m.stemHash)
                    w.endObject()
                }
            }
            w.endArray()
        }
    }

    private fun readNotesChunk(chunkFile: File): List<NoteEntity> {
        val list = ArrayList<NoteEntity>(DEFAULT_IMPORT_BATCH_SIZE)
        JsonReader(BufferedReader(InputStreamReader(FileInputStream(chunkFile), Charsets.UTF_8))).use { r ->
            r.beginArray()
            while (r.hasNext()) {
                val obj = readObjectFields(r)
                list.add(
                    NoteEntity(
                        id = obj.optStr("id"),
                        titleHi = obj.optStr("titleHi"),
                        contentHi = obj.optStr("contentHi"),
                        titleEn = obj.optStr("titleEn"),
                        contentEn = obj.optStr("contentEn"),
                        subjectId = obj.optStr("subjectId"),
                        topicHi = obj.optStr("topicHi"),
                        isCurrentAffairs = obj.optBool("isCurrentAffairs", false),
                        source = obj.optStr("source").ifBlank { "bulk_json" }
                    )
                )
            }
            r.endArray()
        }
        return list
    }

    private fun readFlashcardsChunk(chunkFile: File): List<FlashcardEntity> {
        val list = ArrayList<FlashcardEntity>(DEFAULT_IMPORT_BATCH_SIZE)
        JsonReader(BufferedReader(InputStreamReader(FileInputStream(chunkFile), Charsets.UTF_8))).use { r ->
            r.beginArray()
            while (r.hasNext()) {
                val obj = readObjectFields(r)
                list.add(
                    FlashcardEntity(
                        id = obj.optStr("id"),
                        frontHi = obj.optStr("frontHi"),
                        backHi = obj.optStr("backHi"),
                        frontEn = obj.optStr("frontEn"),
                        backEn = obj.optStr("backEn"),
                        subjectId = obj.optStr("subjectId"),
                        topicHi = obj.optStr("topicHi")
                    )
                )
            }
            r.endArray()
        }
        return list
    }

    private fun readMcqsChunk(chunkFile: File): List<McqEntity> {
        val list = ArrayList<McqEntity>(DEFAULT_IMPORT_BATCH_SIZE)
        JsonReader(BufferedReader(InputStreamReader(FileInputStream(chunkFile), Charsets.UTF_8))).use { r ->
            r.beginArray()
            while (r.hasNext()) {
                val obj = readObjectFields(r)
                list.add(
                    McqEntity(
                        id = obj.optStr("id"),
                        questionHi = obj.optStr("questionHi"),
                        option0Hi = obj.optStr("option0Hi"),
                        option1Hi = obj.optStr("option1Hi"),
                        option2Hi = obj.optStr("option2Hi"),
                        option3Hi = obj.optStr("option3Hi"),
                        correctIndex = obj.optInt("correctIndex", 0),
                        explanationHi = obj.optStr("explanationHi"),
                        subjectId = obj.optStr("subjectId"),
                        topicHi = obj.optStr("topicHi"),
                        questionEn = obj.optStr("questionEn"),
                        explanationEn = obj.optStr("explanationEn"),
                        source = obj.optStr("source").ifBlank { "bulk_json" },
                        isAiGenerated = obj.optBool("isAiGenerated", false),
                        isCurrentAffairs = obj.optBool("isCurrentAffairs", false),
                        examSource = obj.optStr("examSource"),
                        difficulty = obj.optStr("difficulty").ifBlank { "मध्यम" },
                        blueprintId = obj.optStr("blueprintId"),
                        stemHash = obj.optStr("stemHash"),
                        option0En = obj.optStr("option0En"),
                        option1En = obj.optStr("option1En"),
                        option2En = obj.optStr("option2En"),
                        option3En = obj.optStr("option3En")
                    )
                )
            }
            r.endArray()
        }
        return list
    }

    private class ParsedJsonRecord(val fields: Map<String, Any?>) {
        fun optStr(key: String): String = (fields[key] as? String) ?: (fields[key]?.toString() ?: "")
        fun optInt(key: String, default: Int): Int {
            return when (val v = fields[key]) {
                is Number -> v.toInt()
                is String -> v.toIntOrNull() ?: default
                else -> default
            }
        }
        fun optBool(key: String, default: Boolean): Boolean {
            return when (val v = fields[key]) {
                is Boolean -> v
                is String -> v.equals("true", ignoreCase = true)
                else -> default
            }
        }
        @Suppress("UNCHECKED_CAST")
        fun optStrList(key: String): List<String> = (fields[key] as? List<String>) ?: emptyList()
    }

    private fun readObjectFields(reader: JsonReader): ParsedJsonRecord {
        val map = LinkedHashMap<String, Any?>(16)
        reader.beginObject()
        while (reader.hasNext()) {
            val name = reader.nextName()
            when (reader.peek()) {
                JsonToken.NULL -> {
                    reader.nextNull()
                    map[name] = null
                }
                JsonToken.STRING -> map[name] = reader.nextString()
                JsonToken.BOOLEAN -> map[name] = reader.nextBoolean()
                JsonToken.NUMBER -> {
                    val str = reader.nextString()
                    map[name] = str.toLongOrNull() ?: str.toDoubleOrNull() ?: str
                }
                JsonToken.BEGIN_ARRAY -> {
                    val arr = mutableListOf<String>()
                    reader.beginArray()
                    while (reader.hasNext()) {
                        when (reader.peek()) {
                            JsonToken.NULL -> { reader.nextNull(); arr.add("") }
                            JsonToken.STRING -> arr.add(reader.nextString())
                            JsonToken.NUMBER, JsonToken.BOOLEAN -> arr.add(reader.nextString())
                            else -> reader.skipValue()
                        }
                    }
                    reader.endArray()
                    map[name] = arr
                }
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        return ParsedJsonRecord(map)
    }
}
