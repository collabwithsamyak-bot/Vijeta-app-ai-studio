package com.example.data.local

import android.content.Context
import android.net.Uri
import android.util.JsonReader
import android.util.Log
import androidx.room.withTransaction
import com.example.core.FeatureFlags
import com.example.core.TargetExamProfile
import com.example.core.Taxonomy
import com.example.data.remote.PublishedContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.util.UUID

data class SubjectInventory(
    val subjectId: String,
    val titleHi: String,
    val shortTitleHi: String,
    val subtitleHi: String,
    val notesCount: Int,
    val flashcardsCount: Int,
    val mcqsCount: Int
)

enum class ImportType(val labelHi: String) {
    NOTES("नोट्स (Notes)"),
    FLASHCARDS("फ्लैशकार्ड (Flashcards)"),
    MCQS("प्रश्न बैंक (MCQs)")
}

data class ValidationPreview(
    val jobId: String,
    val filename: String,
    val fileSizeBytes: Long,
    val sha256Checksum: String,
    val importType: ImportType,
    val detectedRecords: Int,
    val validNotes: List<NoteEntity> = emptyList(),
    val validFlashcards: List<FlashcardEntity> = emptyList(),
    val validMcqs: List<McqEntity> = emptyList(),
    val invalidCount: Int,
    val subjectDistribution: Map<String, Int>,
    val validationErrors: List<String>,
    val duplicateFileWarning: String?,
    val duplicateStemCount: Int,
    val validCount: Int = validNotes.size + validFlashcards.size + validMcqs.size,
    val existingRecordsCount: Int = 0,
    val totalCollectionRecords: Int = 0,
    val stagedJsonPath: String = "",
    val stagingDirPath: String = "",
    val totalBatches: Int = 0,
    val batchSize: Int = DEFAULT_IMPORT_BATCH_SIZE,
    val errorReportPath: String = ""
)

class ContentRepository(
    private val context: Context,
    private val db: VijetaDatabase
) {
    internal val database: VijetaDatabase get() = db
    private val noteDao = db.noteDao()
    private val flashcardDao = db.flashcardDao()
    private val mcqDao = db.mcqDao()
    private val importJobDao = db.importJobDao()
    private val bulkImportEngine = BulkImportEngine(context, db)
    private val seedMutex = Mutex()
    private val importMutex = Mutex()

    private val includeCaInt: Int
        get() = if (FeatureFlags.ENABLE_CURRENT_AFFAIRS) 1 else 0

    suspend fun ensureSeeded() {
        seedMutex.withLock {
            withContext(Dispatchers.IO) {
                val notesCount = noteDao.getTotalCount(includeCa = 1)
                val cardsCount = flashcardDao.getTotalCount()
                val mcqsCount = mcqDao.getTotalCount(includeCa = 1)
                if (notesCount > 0 && cardsCount > 0 && mcqsCount > 0) return@withContext

                val hasBundledSeeds = runCatching {
                    context.assets.list("")?.contains("notes_seed.json") == true
                }.getOrDefault(false)

                if (!hasBundledSeeds) {
                    Log.i("ContentRepo", "Thin APK: bundled seeds omitted; content packs downloaded via Cloudflare R2.")
                    return@withContext
                }

                Log.i("ContentRepo", "Seeding bundled Rajasthan GK datasets into Room...")
                if (notesCount == 0) seedNotesFromAssets()
                if (cardsCount == 0) seedFlashcardsFromAssets()
                if (mcqsCount == 0) seedMcqsFromAssets()
                Log.i("ContentRepo", "Seeding completed.")
            }
        }
    }

    private suspend fun seedNotesFromAssets() {
        val batch = ArrayList<NoteEntity>(500)
        var idx = 0
        context.assets.open("notes_seed.json").use { input ->
            JsonReader(InputStreamReader(BufferedInputStream(input), Charsets.UTF_8)).use { reader ->
                reader.beginArray()
                while (reader.hasNext()) {
                    var titleHi = ""
                    var contentHi = ""
                    var titleEn = ""
                    var contentEn = ""
                    var subjectId = ""
                    var topicHi = ""
                    var isCa = false

                    reader.beginObject()
                    while (reader.hasNext()) {
                        when (reader.nextName()) {
                            "title_hi" -> titleHi = reader.nextStringOrEmpty()
                            "content_hi" -> contentHi = reader.nextStringOrEmpty()
                            "title_en" -> titleEn = reader.nextStringOrEmpty()
                            "content_en" -> contentEn = reader.nextStringOrEmpty()
                            "subjectId" -> subjectId = Taxonomy.normalizeSubjectId(reader.nextStringOrEmpty()) ?: ""
                            "topic_hi" -> topicHi = reader.nextStringOrEmpty()
                            "isCurrentAffairs" -> isCa = reader.nextBooleanOrFalse()
                            else -> reader.skipValue()
                        }
                    }
                    reader.endObject()
                    if (subjectId.isNotEmpty() && (titleHi.isNotEmpty() || contentHi.isNotEmpty())) {
                        batch.add(
                            NoteEntity(
                                id = "seed_note_$idx",
                                titleHi = Taxonomy.resolveHindiText(titleHi, titleEn),
                                contentHi = Taxonomy.resolveHindiText(contentHi, contentEn),
                                titleEn = titleEn,
                                contentEn = contentEn,
                                subjectId = subjectId,
                                topicHi = topicHi.ifBlank { titleHi.take(40) },
                                isCurrentAffairs = isCa,
                                isAutoAddedFromExam = false,
                                source = "bundled",
                                createdAt = 1700000000000L + idx
                            )
                        )
                        idx++
                        if (batch.size >= 500) {
                            noteDao.upsertAll(batch.toList())
                            batch.clear()
                        }
                    }
                }
                reader.endArray()
            }
        }
        if (batch.isNotEmpty()) {
            noteDao.upsertAll(batch)
        }
    }

    private suspend fun seedFlashcardsFromAssets() {
        val batch = ArrayList<FlashcardEntity>(500)
        var idx = 0
        context.assets.open("flashcards_seed.json").use { input ->
            JsonReader(InputStreamReader(BufferedInputStream(input), Charsets.UTF_8)).use { reader ->
                reader.beginArray()
                while (reader.hasNext()) {
                    var frontHi = ""
                    var backHi = ""
                    var frontEn = ""
                    var backEn = ""
                    var subjectId = ""

                    reader.beginObject()
                    while (reader.hasNext()) {
                        when (reader.nextName()) {
                            "front_hi" -> frontHi = reader.nextStringOrEmpty()
                            "back_hi" -> backHi = reader.nextStringOrEmpty()
                            "front_en" -> frontEn = reader.nextStringOrEmpty()
                            "back_en" -> backEn = reader.nextStringOrEmpty()
                            "subjectId" -> subjectId = Taxonomy.normalizeSubjectId(reader.nextStringOrEmpty()) ?: ""
                            else -> reader.skipValue()
                        }
                    }
                    reader.endObject()
                    if (subjectId.isNotEmpty() && (frontHi.isNotEmpty() || backHi.isNotEmpty())) {
                        batch.add(
                            FlashcardEntity(
                                id = "seed_fc_$idx",
                                frontHi = Taxonomy.resolveHindiText(frontHi, frontEn),
                                backHi = Taxonomy.resolveHindiText(backHi, backEn),
                                frontEn = frontEn,
                                backEn = backEn,
                                subjectId = subjectId,
                                topicHi = Taxonomy.getSubjectTitleHi(subjectId),
                                createdAt = 1700000000000L + idx
                            )
                        )
                        idx++
                        if (batch.size >= 500) {
                            flashcardDao.upsertAll(batch.toList())
                            batch.clear()
                        }
                    }
                }
                reader.endArray()
            }
        }
        if (batch.isNotEmpty()) {
            flashcardDao.upsertAll(batch)
        }
    }

    private suspend fun seedMcqsFromAssets() {
        val batch = ArrayList<McqEntity>(500)
        var idx = 0
        context.assets.open("mcqs_seed.json").use { input ->
            JsonReader(InputStreamReader(BufferedInputStream(input), Charsets.UTF_8)).use { reader ->
                reader.beginArray()
                while (reader.hasNext()) {
                    var qHi = ""
                    var qEn = ""
                    var expHi = ""
                    var expEn = ""
                    var subjectId = ""
                    var topicHi = ""
                    var correctIndex = -1
                    val optsHi = mutableListOf<String>()
                    val optsEn = mutableListOf<String>()

                    reader.beginObject()
                    while (reader.hasNext()) {
                        when (reader.nextName()) {
                            "question_hi" -> qHi = reader.nextStringOrEmpty()
                            "question_en" -> qEn = reader.nextStringOrEmpty()
                            "explanation_hi" -> expHi = reader.nextStringOrEmpty()
                            "explanation_en" -> expEn = reader.nextStringOrEmpty()
                            "subjectId" -> subjectId = Taxonomy.normalizeSubjectId(reader.nextStringOrEmpty()) ?: ""
                            "topic_hi" -> topicHi = reader.nextStringOrEmpty()
                            "correctIndex" -> correctIndex = reader.nextIntOrMinusOne()
                            "options_hi" -> {
                                reader.beginArray()
                                while (reader.hasNext()) {
                                    optsHi.add(reader.nextStringOrEmpty())
                                }
                                reader.endArray()
                            }
                            "options_en" -> {
                                reader.beginArray()
                                while (reader.hasNext()) {
                                    optsEn.add(reader.nextStringOrEmpty())
                                }
                                reader.endArray()
                            }
                            else -> reader.skipValue()
                        }
                    }
                    reader.endObject()

                    val resolvedQuestion = Taxonomy.resolveHindiText(qHi, qEn)
                    val resolvedOpts = (0 until 4).map { optIdx ->
                        Taxonomy.resolveHindiText(optsHi.getOrNull(optIdx), optsEn.getOrNull(optIdx))
                    }
                    val hasExactlyFourOptions = (optsHi.isEmpty() || optsHi.size == 4) &&
                        (optsEn.isEmpty() || optsEn.size == 4) &&
                        resolvedOpts.all { it.isNotBlank() }

                    if (subjectId.isNotEmpty() && hasExactlyFourOptions && correctIndex in 0..3 && resolvedQuestion.isNotBlank()) {
                        val stemHash = Taxonomy.sha256Hex(Taxonomy.normalizeStemForDedup(resolvedQuestion))
                        batch.add(
                            McqEntity(
                                id = "seed_mcq_$idx",
                                questionHi = resolvedQuestion,
                                option0Hi = resolvedOpts[0],
                                option1Hi = resolvedOpts[1],
                                option2Hi = resolvedOpts[2],
                                option3Hi = resolvedOpts[3],
                                correctIndex = correctIndex,
                                explanationHi = Taxonomy.resolveHindiText(expHi, expEn, ""),
                                subjectId = subjectId,
                                topicHi = topicHi.trim().ifBlank { "विविध" },
                                questionEn = qEn,
                                explanationEn = expEn,
                                source = "pyq_bundled",
                                isAiGenerated = false,
                                isCurrentAffairs = false,
                                stemHash = stemHash,
                                createdAt = 1700000000000L + idx,
                                option0En = optsEn.getOrElse(0) { "" },
                                option1En = optsEn.getOrElse(1) { "" },
                                option2En = optsEn.getOrElse(2) { "" },
                                option3En = optsEn.getOrElse(3) { "" }
                            )
                        )
                        idx++
                        if (batch.size >= 500) {
                            mcqDao.upsertAll(batch.toList())
                            batch.clear()
                        }
                    }
                }
                reader.endArray()
            }
        }
        if (batch.isNotEmpty()) {
            mcqDao.upsertAll(batch)
        }
    }

    // Sync approved cloud notes, flashcards, and MCQs into Room so learners see them seamlessly
    suspend fun syncApprovedPublishedContent(items: List<PublishedContent>) {
        if (items.isEmpty()) return
        withContext(Dispatchers.IO) {
            val notes = mutableListOf<NoteEntity>()
            val flashcards = mutableListOf<FlashcardEntity>()
            val mcqs = mutableListOf<McqEntity>()
            for (item in items) {
                if (item.status != "APPROVED") continue
                val sid = Taxonomy.normalizeSubjectId(item.subjectId) ?: continue
                if (item.isCurrentAffairs && !FeatureFlags.ENABLE_CURRENT_AFFAIRS) continue
                val localId = if (item.id.startsWith("imp_") || item.id.startsWith("pub_")) item.id else "pub_${item.id}"
                when (item.contentType) {
                    "NOTE" -> {
                        notes.add(
                            NoteEntity(
                                id = localId,
                                titleHi = item.titleHi.orEmpty().ifBlank { item.topicHi },
                                contentHi = item.contentHi.orEmpty(),
                                titleEn = item.titleEn.orEmpty(),
                                contentEn = item.contentEn.orEmpty(),
                                subjectId = sid,
                                topicHi = item.topicHi,
                                isCurrentAffairs = item.isCurrentAffairs,
                                isAutoAddedFromExam = item.isAutoAddedFromExam,
                                examSource = item.examSource.orEmpty(),
                                source = item.source,
                                createdAt = item.createdAt?.toDate()?.time ?: System.currentTimeMillis()
                            )
                        )
                    }
                    "FLASHCARD" -> {
                        val fHi = item.frontHi.orEmpty()
                        val bHi = item.backHi.orEmpty()
                        if (fHi.isNotBlank() && bHi.isNotBlank()) {
                            flashcards.add(
                                FlashcardEntity(
                                    id = localId,
                                    frontHi = fHi,
                                    backHi = bHi,
                                    frontEn = item.frontEn.orEmpty(),
                                    backEn = item.backEn.orEmpty(),
                                    subjectId = sid,
                                    topicHi = item.topicHi.ifBlank { Taxonomy.getSubjectTitleHi(sid) },
                                    createdAt = item.createdAt?.toDate()?.time ?: System.currentTimeMillis()
                                )
                            )
                        }
                    }
                    "MCQ" -> {
                        if (item.optionsHi.size == 4) {
                            val ci = (item.correctIndex ?: 0L).toInt().coerceIn(0, 3)
                            val qHi = item.questionHi.orEmpty()
                            if (qHi.isNotBlank()) {
                                mcqs.add(
                                    McqEntity(
                                        id = localId,
                                        questionHi = qHi,
                                        option0Hi = item.optionsHi[0],
                                        option1Hi = item.optionsHi[1],
                                        option2Hi = item.optionsHi[2],
                                        option3Hi = item.optionsHi[3],
                                        correctIndex = ci,
                                        explanationHi = item.explanationHi.orEmpty(),
                                        subjectId = sid,
                                        topicHi = item.topicHi,
                                        questionEn = item.questionEn.orEmpty(),
                                        explanationEn = item.explanationEn.orEmpty(),
                                        source = item.source,
                                        isAiGenerated = item.isAiGenerated,
                                        isCurrentAffairs = item.isCurrentAffairs,
                                        examSource = item.examSource.orEmpty(),
                                        difficulty = item.difficulty ?: "मध्यम",
                                        blueprintId = item.blueprintId.orEmpty(),
                                        stemHash = item.stemHash ?: Taxonomy.sha256Hex(Taxonomy.normalizeStemForDedup(qHi)),
                                        createdAt = item.createdAt?.toDate()?.time ?: System.currentTimeMillis(),
                                        option0En = item.optionsEn.getOrElse(0) { "" },
                                        option1En = item.optionsEn.getOrElse(1) { "" },
                                        option2En = item.optionsEn.getOrElse(2) { "" },
                                        option3En = item.optionsEn.getOrElse(3) { "" }
                                    )
                                )
                            }
                        }
                    }
                }
            }
            db.withTransaction {
                if (notes.isNotEmpty()) noteDao.upsertAll(notes)
                if (flashcards.isNotEmpty()) flashcardDao.upsertAll(flashcards)
                if (mcqs.isNotEmpty()) mcqDao.upsertAll(mcqs)
            }
        }
    }

    fun observeSubjectInventories(): Flow<List<SubjectInventory>> {
        return combine(
            noteDao.observeCountsBySubject(includeCaInt),
            flashcardDao.observeCountsBySubject(),
            mcqDao.observeCountsBySubject(includeCaInt)
        ) { noteRows, cardRows, mcqRows ->
            val noteMap = noteRows.associate { it.subjectId to it.totalCount }
            val cardMap = cardRows.associate { it.subjectId to it.totalCount }
            val mcqMap = mcqRows.associate { it.subjectId to it.totalCount }
            Taxonomy.SUBJECTS.map { subject ->
                SubjectInventory(
                    subjectId = subject.id,
                    titleHi = subject.titleHi,
                    shortTitleHi = subject.shortTitleHi,
                    subtitleHi = subject.subtitleHi,
                    notesCount = noteMap[subject.id] ?: 0,
                    flashcardsCount = cardMap[subject.id] ?: 0,
                    mcqsCount = mcqMap[subject.id] ?: 0
                )
            }
        }
    }

    fun observeTotalNoteCount(): Flow<Int> = noteDao.observeTotalCount(includeCaInt)
    fun observeTotalFlashcardCount(): Flow<Int> = flashcardDao.observeTotalCount()
    fun observeTotalMcqCount(): Flow<Int> = mcqDao.observeTotalCount(includeCaInt)
    fun observePyqCount(): Flow<Int> = mcqDao.observePyqCount(includeCaInt)
    fun observeAiMcqCount(): Flow<Int> = mcqDao.observeAiMcqCount(includeCaInt)

    fun observeMcqTopics(subjectId: String, aiOnly: Boolean = false): Flow<List<TopicCountRow>> =
        mcqDao.observeTopicsBySubject(subjectId, if (aiOnly) 1 else 0, includeCaInt)

    fun observeNoteTopics(subjectId: String): Flow<List<TopicCountRow>> =
        noteDao.observeTopicsBySubject(subjectId, includeCaInt)

    fun observeNotes(subjectId: String, topicHi: String = ""): Flow<List<NoteEntity>> =
        noteDao.observeNotes(subjectId, topicHi, includeCaInt)

    suspend fun getNotesForSubject(subjectId: String, limit: Int = 25): List<NoteEntity> =
        withContext(Dispatchers.IO) { noteDao.getNotesForSubject(subjectId, limit, includeCaInt) }

    suspend fun getNotesByIds(ids: List<String>): List<NoteEntity> =
        withContext(Dispatchers.IO) { if (ids.isEmpty()) emptyList() else noteDao.getNotesByIds(ids) }

    private fun buildFtsPrefixQuery(rawQuery: String): String {
        val tokens = rawQuery
            .split(Regex("[\\s\\p{Punct}।,?!:;\"'()\\[\\]{}\\-–—/*]+"))
            .map { it.trim() }
            .filter { it.length >= 2 }
            .distinct()
            .take(5)
        if (tokens.isEmpty()) return ""
        return tokens.joinToString(" ") { "$it*" }
    }

    suspend fun searchNotes(query: String): List<NoteEntity> =
        withContext(Dispatchers.IO) {
            val clean = query.trim()
            if (clean.isBlank()) return@withContext emptyList()
            val ftsQuery = buildFtsPrefixQuery(clean)
            val ftsResults = if (ftsQuery.isNotBlank()) {
                runCatching { noteDao.searchNotesFts(ftsQuery, includeCaInt) }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
            if (ftsResults.isNotEmpty()) ftsResults else noteDao.searchNotes(clean, includeCaInt)
        }

    suspend fun searchPracticeTopics(query: String): List<TopicSearchRow> =
        withContext(Dispatchers.IO) {
            val clean = query.trim()
            if (clean.length < 2) emptyList() else mcqDao.searchTopics(clean, includeCaInt)
        }

    suspend fun searchPracticeMcqs(query: String, limit: Int = 25): List<McqEntity> =
        withContext(Dispatchers.IO) {
            val clean = query.trim()
            if (clean.length < 2) return@withContext emptyList()
            val ftsQuery = buildFtsPrefixQuery(clean)
            val ftsResults = if (ftsQuery.isNotBlank()) {
                runCatching { mcqDao.searchMcqsFts(ftsQuery, limit, includeCaInt) }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
            if (ftsResults.isNotEmpty()) ftsResults else mcqDao.searchMcqs(clean, limit, includeCaInt)
        }

    suspend fun findGroundingNotesForMcq(mcq: McqEntity, limit: Int = 6): List<NoteEntity> =
        withContext(Dispatchers.IO) {
            val correctAns = mcq.optionsList().getOrNull(mcq.correctIndex).orEmpty()
            val keywords = Taxonomy.extractSearchKeywords(correctAns, mcq.questionHi, mcq.topicHi)
            val ftsQuery = keywords.take(3).joinToString(" OR ") { "$it*" }
            val ftsMatched = if (ftsQuery.isNotBlank()) {
                runCatching {
                    noteDao.findBySubjectFts(
                        subjectId = mcq.subjectId,
                        ftsQuery = ftsQuery,
                        limit = limit,
                        includeCa = includeCaInt
                    )
                }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
            if (ftsMatched.isNotEmpty()) return@withContext ftsMatched

            val kw1 = keywords.getOrElse(0) { mcq.topicHi.take(16) }
            val kw2 = keywords.getOrElse(1) { "" }
            val matched = noteDao.findBySubjectAndKeywords(
                subjectId = mcq.subjectId,
                kw1 = kw1,
                kw2 = kw2,
                limit = limit,
                includeCa = includeCaInt
            )
            if (matched.isNotEmpty()) matched else noteDao.getNotesForSubject(mcq.subjectId, limit, includeCaInt)
        }

    suspend fun updateMcqExplanation(mcqId: String, explanationHi: String) =
        withContext(Dispatchers.IO) {
            if (explanationHi.isNotBlank()) {
                mcqDao.updateExplanation(mcqId, explanationHi.trim())
            }
        }

    suspend fun updateMcq(mcq: McqEntity) = withContext(Dispatchers.IO) {
        mcqDao.upsertAll(listOf(mcq))
    }

    suspend fun updateMcqEnglishContent(
        mcqId: String,
        questionEn: String,
        optionsEn: List<String>,
        explanationEn: String
    ) = withContext(Dispatchers.IO) {
        if (questionEn.isNotBlank() && optionsEn.size == 4) {
            mcqDao.updateEnglishContent(
                mcqId = mcqId,
                questionEn = questionEn.trim(),
                o0 = optionsEn[0].trim(),
                o1 = optionsEn[1].trim(),
                o2 = optionsEn[2].trim(),
                o3 = optionsEn[3].trim(),
                explanationEn = explanationEn.trim()
            )
        }
    }

    fun observeFlashcards(subjectId: String = "", topicHi: String = ""): Flow<List<FlashcardEntity>> =
        flashcardDao.observeFlashcards(subjectId, topicHi)

    suspend fun getMcqSet(
        subjectId: String,
        topicHi: String,
        setIndex: Int,
        setSize: Int = 25,
        aiOnly: Boolean = false
    ): List<McqEntity> = withContext(Dispatchers.IO) {
        mcqDao.getTopicSet(
            subjectId = subjectId,
            topicHi = topicHi,
            limit = setSize,
            offset = setIndex * setSize,
            aiOnly = if (aiOnly) 1 else 0,
            includeCa = includeCaInt
        )
    }

    suspend fun getMcqIdsForTopic(
        subjectId: String,
        topicHi: String = "",
        aiOnly: Boolean = false
    ): List<String> = withContext(Dispatchers.IO) {
        mcqDao.getMcqIds(
            subjectId = subjectId,
            topicHi = topicHi,
            aiOnly = if (aiOnly) 1 else 0,
            includeCa = includeCaInt
        )
    }

    suspend fun getRandomMixMcqs(
        subjectId: String,
        limit: Int = 25,
        aiOnly: Boolean = false
    ): List<McqEntity> = withContext(Dispatchers.IO) {
        mcqDao.getRandomMix(
            subjectId = subjectId,
            limit = limit,
            aiOnly = if (aiOnly) 1 else 0,
            includeCa = includeCaInt
        )
    }

    suspend fun generateWeightedMockMcqs(
        profile: TargetExamProfile,
        totalQuestions: Int = profile.defaultMockQuestions
    ): List<McqEntity> = withContext(Dispatchers.IO) {
        val targetTotal = totalQuestions.coerceIn(10, 200)
        val picked = LinkedHashMap<String, McqEntity>()
        val weightEntries = profile.subjectWeights.entries.toList()

        // First allocate proportional quotas per subject
        val quotas = LinkedHashMap<String, Int>()
        var allocated = 0
        weightEntries.forEachIndexed { idx, (subjectId, weight) ->
            val q = if (idx == weightEntries.lastIndex) {
                (targetTotal - allocated).coerceAtLeast(0)
            } else {
                kotlin.math.round(targetTotal * weight).toInt().coerceAtLeast(1)
            }
            quotas[subjectId] = q
            allocated += q
        }

        for ((subjectId, quota) in quotas) {
            if (quota <= 0) continue
            val rows = mcqDao.getRandomMix(
                subjectId = subjectId,
                limit = quota,
                aiOnly = 0,
                includeCa = includeCaInt
            )
            rows.forEach { if (picked.size < targetTotal) picked[it.id] = it }
        }

        // Fill any remaining deficit if a subject pack had fewer questions than its quota
        if (picked.size < targetTotal) {
            val extra = mcqDao.getRandomAllSubjects(
                limit = targetTotal * 2,
                includeCa = includeCaInt
            )
            for (mcq in extra) {
                if (picked.size >= targetTotal) break
                picked.putIfAbsent(mcq.id, mcq)
            }
        }

        picked.values.toList().shuffled()
    }

    suspend fun getMcqsByIds(ids: List<String>): List<McqEntity> = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext emptyList()
        val fetched = ids.chunked(400).flatMap { mcqDao.getByIds(it) }
        val map = fetched.associateBy { it.id }
        ids.mapNotNull { map[it] }
    }

    suspend fun getAllExistingStemHashes(): Set<String> = withContext(Dispatchers.IO) {
        mcqDao.getAllStemHashes().toHashSet()
    }

    // --- Admin Bulk JSON Import (4 Stages: Reading -> Validation -> Duplicate Check -> Resumable Batch Import) ---

    fun observeImportJobs(): Flow<List<ImportJobEntity>> = importJobDao.observeJobs()

    fun observeImportBatches(jobId: String): Flow<List<ImportBatchEntity>> =
        bulkImportEngine.observeBatchesForJob(jobId)

    suspend fun getBatchesForJob(jobId: String): List<ImportBatchEntity> =
        bulkImportEngine.getBatchesForJob(jobId)

    suspend fun getRecoverableImportJobs(): List<ImportJobEntity> =
        bulkImportEngine.getRecoverableJobs()

    fun requestImportPause(jobId: String) {
        bulkImportEngine.requestPause(jobId)
    }

    suspend fun getErrorReportContent(job: ImportJobEntity): String =
        bulkImportEngine.getErrorReportContent(job)

    suspend fun analyzeJsonUpload(
        uri: Uri,
        filename: String,
        importType: ImportType,
        batchSize: Int = DEFAULT_IMPORT_BATCH_SIZE,
        onReadingProgress: (Float) -> Unit
    ): Result<ValidationPreview> = bulkImportEngine.analyzeUri(
        uri = uri,
        filename = filename,
        importType = importType,
        batchSize = batchSize,
        onReadingProgress = onReadingProgress
    )

    suspend fun analyzeJsonStream(
        inputStream: InputStream,
        estimatedSizeBytes: Long,
        filename: String,
        importType: ImportType,
        batchSize: Int = DEFAULT_IMPORT_BATCH_SIZE,
        onReadingProgress: (Float) -> Unit
    ): Result<ValidationPreview> = bulkImportEngine.analyzeStream(
        inputStream = inputStream,
        estimatedSizeBytes = estimatedSizeBytes,
        filename = filename,
        importType = importType,
        batchSize = batchSize,
        onReadingProgress = onReadingProgress
    )

    suspend fun runOrResumeImportJob(
        jobId: String,
        skipDuplicates: Boolean = true,
        replaceCollection: Boolean = false,
        replaceSubjectId: String? = null,
        retryFailedOnly: Boolean = false,
        allowDuplicateFile: Boolean = true,
        onBatchProgress: suspend (ImportJobEntity) -> Unit = {},
        onBatchPublish: (suspend (ImportType, List<NoteEntity>, List<FlashcardEntity>, List<McqEntity>) -> Result<Unit>)? = null,
        batchFailureInjector: ((batchIndex: Int) -> Boolean)? = null
    ): Result<ImportJobEntity> = bulkImportEngine.runOrResumeJob(
        jobId = jobId,
        skipDuplicates = skipDuplicates,
        replaceCollection = replaceCollection,
        replaceSubjectId = replaceSubjectId,
        retryFailedOnly = retryFailedOnly,
        allowDuplicateFile = allowDuplicateFile,
        onBatchProgress = onBatchProgress,
        onBatchPublish = onBatchPublish,
        batchFailureInjector = batchFailureInjector
    )

    fun validateAndParseJsonText(
        jsonText: String,
        filename: String,
        fileSizeBytes: Long = jsonText.toByteArray(Charsets.UTF_8).size.toLong(),
        checksum: String = Taxonomy.sha256Hex(jsonText),
        importType: ImportType,
        duplicateFileWarning: String? = null,
        existingStems: Set<String> = emptySet()
    ): ValidationPreview {
        val arr = JSONArray(jsonText)
        val detected = arr.length()
        val subjectDist = linkedMapOf<String, Int>()
        val errors = mutableListOf<String>()
        var invalidCount = 0

        val notes = mutableListOf<NoteEntity>()
        val cards = mutableListOf<FlashcardEntity>()
        val mcqs = mutableListOf<McqEntity>()
        var duplicateStems = 0
        val jobId = "imp_${UUID.randomUUID().toString().take(12)}"

        for (i in 0 until detected) {
            val obj = arr.optJSONObject(i)
            if (obj == null) {
                invalidCount++
                errors.add("Record #$i: JSON ऑब्जेक्ट मान्य नहीं है।")
                continue
            }
            when (importType) {
                ImportType.NOTES -> {
                    val sid = Taxonomy.normalizeSubjectId(obj.optString("subjectId"))
                    val titleHi = obj.optString("title_hi").trim()
                    val contentHi = obj.optString("content_hi").trim()
                    val titleEn = obj.optString("title_en").trim()
                    val contentEn = obj.optString("content_en").trim()
                    if (sid == null) {
                        invalidCount++
                        errors.add("Note #$i: अमान्य subjectId '${obj.optString("subjectId")}'")
                        continue
                    }
                    if (titleHi.isEmpty() && titleEn.isEmpty()) {
                        invalidCount++
                        errors.add("Note #$i: शीर्षक (title_hi/title_en) रिक्त है।")
                        continue
                    }
                    subjectDist[sid] = (subjectDist[sid] ?: 0) + 1
                    val resolvedTitle = Taxonomy.resolveHindiText(titleHi, titleEn)
                    notes.add(
                        NoteEntity(
                            id = "${jobId}_n_$i",
                            titleHi = resolvedTitle,
                            contentHi = Taxonomy.resolveHindiText(contentHi, contentEn),
                            titleEn = titleEn,
                            contentEn = contentEn,
                            subjectId = sid,
                            topicHi = obj.optString("topic_hi").trim().ifBlank { resolvedTitle.take(40) },
                            isCurrentAffairs = obj.optBoolean("isCurrentAffairs", false),
                            source = "bulk_json"
                        )
                    )
                }
                ImportType.FLASHCARDS -> {
                    val sid = Taxonomy.normalizeSubjectId(obj.optString("subjectId"))
                    val frontHi = obj.optString("front_hi").trim()
                    val backHi = obj.optString("back_hi").trim()
                    val frontEn = obj.optString("front_en").trim()
                    val backEn = obj.optString("back_en").trim()
                    if (sid == null) {
                        invalidCount++
                        errors.add("Flashcard #$i: अमान्य subjectId '${obj.optString("subjectId")}'")
                        continue
                    }
                    if ((frontHi.isEmpty() && frontEn.isEmpty()) || (backHi.isEmpty() && backEn.isEmpty())) {
                        invalidCount++
                        errors.add("Flashcard #$i: front या back रिक्त है।")
                        continue
                    }
                    subjectDist[sid] = (subjectDist[sid] ?: 0) + 1
                    cards.add(
                        FlashcardEntity(
                            id = "${jobId}_fc_$i",
                            frontHi = Taxonomy.resolveHindiText(frontHi, frontEn),
                            backHi = Taxonomy.resolveHindiText(backHi, backEn),
                            frontEn = frontEn,
                            backEn = backEn,
                            subjectId = sid,
                            topicHi = obj.optString("topic_hi").trim().ifBlank { Taxonomy.getSubjectTitleHi(sid) }
                        )
                    )
                }
                ImportType.MCQS -> {
                    val sid = Taxonomy.normalizeSubjectId(obj.optString("subjectId"))
                    if (sid == null) {
                        invalidCount++
                        errors.add("MCQ #$i: अमान्य subjectId '${obj.optString("subjectId")}'")
                        continue
                    }
                    val qHi = obj.optString("question_hi").trim()
                    val qEn = obj.optString("question_en").trim()
                    val optsHiArr = obj.optJSONArray("options_hi")
                    val optsEnArr = obj.optJSONArray("options_en")
                    val ci = obj.optInt("correctIndex", -1)
                    if (qHi.isEmpty() && qEn.isEmpty()) {
                        invalidCount++
                        errors.add("MCQ #$i: प्रश्न (question_hi/question_en) रिक्त है।")
                        continue
                    }
                    val activeCount = when {
                        optsHiArr != null && optsHiArr.length() > 0 -> optsHiArr.length()
                        optsEnArr != null -> optsEnArr.length()
                        else -> 0
                    }
                    if (activeCount != 4 || (optsHiArr != null && optsHiArr.length() > 0 && optsHiArr.length() != 4)) {
                        invalidCount++
                        errors.add("MCQ #$i: विकल्पों की संख्या ठीक 4 होनी चाहिए।")
                        continue
                    }
                    val resolvedOpts = (0 until 4).map { optIdx ->
                        Taxonomy.resolveHindiText(
                            optsHiArr?.optString(optIdx),
                            optsEnArr?.optString(optIdx)
                        )
                    }
                    if (resolvedOpts.any { it.isBlank() }) {
                        invalidCount++
                        errors.add("MCQ #$i: कोई विकल्प रिक्त नहीं हो सकता।")
                        continue
                    }
                    if (ci !in 0..3) {
                        invalidCount++
                        errors.add("MCQ #$i: correctIndex ($ci) 0 से 3 के बीच होना चाहिए।")
                        continue
                    }
                    val resolvedQ = Taxonomy.resolveHindiText(qHi, qEn)
                    val stemHash = Taxonomy.sha256Hex(Taxonomy.normalizeStemForDedup(resolvedQ))
                    if (existingStems.contains(stemHash)) {
                        duplicateStems++
                    }
                    subjectDist[sid] = (subjectDist[sid] ?: 0) + 1
                    mcqs.add(
                        McqEntity(
                            id = "${jobId}_m_$i",
                            questionHi = resolvedQ,
                            option0Hi = resolvedOpts[0],
                            option1Hi = resolvedOpts[1],
                            option2Hi = resolvedOpts[2],
                            option3Hi = resolvedOpts[3],
                            correctIndex = ci,
                            explanationHi = Taxonomy.resolveHindiText(
                                obj.optString("explanation_hi"),
                                obj.optString("explanation_en")
                            ),
                            subjectId = sid,
                            topicHi = obj.optString("topic_hi").trim().ifBlank { "विविध" },
                            questionEn = qEn,
                            explanationEn = obj.optString("explanation_en").trim(),
                            source = obj.optString("source").ifBlank { "bulk_json" },
                            isAiGenerated = obj.optBoolean("isAIgenerated", false),
                            isCurrentAffairs = obj.optBoolean("isCurrentAffairs", false),
                            examSource = obj.optString("examSource"),
                            difficulty = obj.optString("difficulty").ifBlank { "मध्यम" },
                            blueprintId = obj.optString("blueprintId"),
                            stemHash = stemHash,
                            option0En = optsEnArr?.optString(0)?.trim().orEmpty(),
                            option1En = optsEnArr?.optString(1)?.trim().orEmpty(),
                            option2En = optsEnArr?.optString(2)?.trim().orEmpty(),
                            option3En = optsEnArr?.optString(3)?.trim().orEmpty()
                        )
                    )
                }
            }
        }

        return ValidationPreview(
            jobId = jobId,
            filename = filename,
            fileSizeBytes = fileSizeBytes,
            sha256Checksum = checksum,
            importType = importType,
            detectedRecords = detected,
            validNotes = notes,
            validFlashcards = cards,
            validMcqs = mcqs,
            invalidCount = invalidCount,
            subjectDistribution = subjectDist,
            validationErrors = errors.take(200),
            duplicateFileWarning = duplicateFileWarning,
            duplicateStemCount = duplicateStems
        )
    }

    suspend fun executeChunkedImport(
        preview: ValidationPreview,
        skipDuplicates: Boolean,
        batchSize: Int = 400
    ): Result<ImportJobEntity> = importMutex.withLock {
        withContext(Dispatchers.IO) {
            try {
                val totalValid = when (preview.importType) {
                    ImportType.NOTES -> preview.validNotes.size
                    ImportType.FLASHCARDS -> preview.validFlashcards.size
                    ImportType.MCQS -> preview.validMcqs.size
                }
                val totalBatches = if (totalValid == 0) 0 else ((totalValid + batchSize - 1) / batchSize)
                var job = ImportJobEntity(
                    id = preview.jobId,
                    filename = preview.filename,
                    fileSizeBytes = preview.fileSizeBytes,
                    sha256Checksum = preview.sha256Checksum,
                    importType = preview.importType.name,
                    totalRecords = preview.detectedRecords,
                    processedRecords = 0,
                    importedCount = 0,
                    failedCount = preview.invalidCount,
                    skippedDuplicates = 0,
                    currentBatch = 0,
                    totalBatches = totalBatches,
                    status = "PROCESSING",
                    errorReportText = preview.validationErrors.joinToString("\n")
                )
                importJobDao.upsert(job)

                val existingStems = if (skipDuplicates && preview.importType == ImportType.MCQS) {
                    mcqDao.getAllStemHashes().toHashSet()
                } else {
                    hashSetOf()
                }

                var imported = 0
                var skipped = 0
                var processed = 0

                when (preview.importType) {
                    ImportType.NOTES -> {
                        preview.validNotes.chunked(batchSize).forEachIndexed { batchIdx, chunk ->
                            db.withTransaction { noteDao.upsertAll(chunk) }
                            imported += chunk.size
                            processed += chunk.size
                            job = job.copy(
                                processedRecords = processed,
                                importedCount = imported,
                                currentBatch = batchIdx + 1,
                                updatedAt = System.currentTimeMillis()
                            )
                            importJobDao.upsert(job)
                        }
                    }
                    ImportType.FLASHCARDS -> {
                        preview.validFlashcards.chunked(batchSize).forEachIndexed { batchIdx, chunk ->
                            db.withTransaction { flashcardDao.upsertAll(chunk) }
                            imported += chunk.size
                            processed += chunk.size
                            job = job.copy(
                                processedRecords = processed,
                                importedCount = imported,
                                currentBatch = batchIdx + 1,
                                updatedAt = System.currentTimeMillis()
                            )
                            importJobDao.upsert(job)
                        }
                    }
                    ImportType.MCQS -> {
                        preview.validMcqs.chunked(batchSize).forEachIndexed { batchIdx, chunk ->
                            val filtered = if (skipDuplicates) {
                                chunk.filter { mcq ->
                                    if (existingStems.add(mcq.stemHash)) true
                                    else {
                                        skipped++
                                        false
                                    }
                                }
                            } else chunk
                            if (filtered.isNotEmpty()) {
                                db.withTransaction { mcqDao.upsertAll(filtered) }
                                imported += filtered.size
                            }
                            processed += chunk.size
                            job = job.copy(
                                processedRecords = processed,
                                importedCount = imported,
                                skippedDuplicates = skipped,
                                currentBatch = batchIdx + 1,
                                updatedAt = System.currentTimeMillis()
                            )
                            importJobDao.upsert(job)
                        }
                    }
                }

                val completedJob = job.copy(
                    status = "COMPLETED",
                    updatedAt = System.currentTimeMillis()
                )
                importJobDao.upsert(completedJob)
                Result.success(completedJob)
            } catch (e: Exception) {
                Log.e("ContentRepo", "Chunked import failed", e)
                val failedJob = ImportJobEntity(
                    id = preview.jobId,
                    filename = preview.filename,
                    fileSizeBytes = preview.fileSizeBytes,
                    sha256Checksum = preview.sha256Checksum,
                    importType = preview.importType.name,
                    totalRecords = preview.detectedRecords,
                    processedRecords = 0,
                    importedCount = 0,
                    failedCount = preview.invalidCount,
                    skippedDuplicates = 0,
                    currentBatch = 0,
                    totalBatches = 0,
                    status = "FAILED",
                    errorReportText = (preview.validationErrors + listOf(e.localizedMessage ?: "Import error")).joinToString("\n")
                )
                importJobDao.upsert(failedJob)
                Result.failure(e)
            }
        }
    }

    suspend fun clearCollection(type: ImportType, subjectId: String? = null) = withContext(Dispatchers.IO) {
        db.withTransaction {
            when (type) {
                ImportType.NOTES -> if (subjectId == null) noteDao.clearAll() else noteDao.clearSubject(subjectId)
                ImportType.FLASHCARDS -> if (subjectId == null) flashcardDao.clearAll() else flashcardDao.clearSubject(subjectId)
                ImportType.MCQS -> if (subjectId == null) mcqDao.clearAll() else mcqDao.clearSubject(subjectId)
            }
        }
    }

    fun observeAdminNotes(subjectId: String = "", query: String = ""): Flow<List<NoteEntity>> =
        noteDao.observeAdminNotes(subjectId, query.trim(), 120)

    fun observeAdminFlashcards(subjectId: String = "", query: String = ""): Flow<List<FlashcardEntity>> =
        flashcardDao.observeAdminFlashcards(subjectId, query.trim(), 120)

    fun observeAdminMcqs(subjectId: String = "", query: String = ""): Flow<List<McqEntity>> =
        mcqDao.observeAdminMcqs(subjectId, query.trim(), 120)

    suspend fun deleteSelectedRecords(type: ImportType, ids: List<String>): Int = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext 0
        db.withTransaction {
            ids.chunked(400).forEach { chunk ->
                when (type) {
                    ImportType.NOTES -> noteDao.deleteByIds(chunk)
                    ImportType.FLASHCARDS -> flashcardDao.deleteByIds(chunk)
                    ImportType.MCQS -> mcqDao.deleteByIds(chunk)
                }
            }
        }
        ids.size
    }

    suspend fun deleteNote(id: String) = withContext(Dispatchers.IO) { noteDao.deleteById(id) }
    suspend fun deleteMcq(id: String) = withContext(Dispatchers.IO) { mcqDao.deleteById(id) }
}

private fun JsonReader.nextStringOrEmpty(): String {
    return if (peek() == android.util.JsonToken.NULL) {
        nextNull()
        ""
    } else {
        nextString()
    }
}

private fun JsonReader.nextBooleanOrFalse(): Boolean {
    return if (peek() == android.util.JsonToken.NULL) {
        nextNull()
        false
    } else {
        nextBoolean()
    }
}

private fun JsonReader.nextIntOrMinusOne(): Int {
    return if (peek() == android.util.JsonToken.NULL) {
        nextNull()
        -1
    } else {
        nextInt()
    }
}
