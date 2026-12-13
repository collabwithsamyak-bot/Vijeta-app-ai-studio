package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.core.Taxonomy
import com.example.data.local.McqEntity
import com.example.data.local.NoteEntity
import com.example.data.remote.AiPatternBlueprint
import com.example.data.remote.AiReviewItem
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AiExamBrain"
private const val PRIMARY_TIMEOUT_MS = 28_000L
private const val FALLBACK_TIMEOUT_MS = 40_000L
private const val MAX_INLINE_PDF_BYTES = 18 * 1024 * 1024 // Keep under Gemini 20MB inline limit

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

data class ExamExtractionBundle(
    val extractedQuestions: List<AiReviewItem>,
    val blueprint: AiPatternBlueprint,
    val knowledgeGaps: List<AiReviewItem>
)

data class McqGenerationResult(
    val accepted: List<AiReviewItem>,
    val rejectedCount: Int
)

data class TranslatedMcq(
    val questionEn: String,
    val optionsEn: List<String>,
    val explanationEn: String
)

class AiExamBrainRepository {

    private val subjectEnum = listOf(
        "itihas",
        "bhugol",
        "kala_sanskriti",
        "rajvyavastha",
        "arthvyavastha",
        "samanya_gyan"
    )

    private val extractionSchema = Schema.obj(
        properties = mapOf(
            "questions" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "question_hi" to Schema.string("Question in Hindi Devanagari"),
                        "options_hi" to Schema.array(Schema.string(), "Exactly 4 options in Hindi"),
                        "correctIndex" to Schema.integer("0 to 3 if strictly verified from official answer key, else -1"),
                        "explanation_hi" to Schema.string("Brief explanation in Hindi"),
                        "subjectId" to Schema.enumeration(subjectEnum),
                        "topic_hi" to Schema.string("Topic name in Hindi"),
                        "questionType" to Schema.string("Direct / Statement / Assertion-Reason / Match / Chronological"),
                        "pageRef" to Schema.string("Page or question reference from paper, e.g. पृष्ठ 2 / Q.14"),
                        "uncertain" to Schema.boolean("true if official answer cannot be verified with certainty")
                    )
                )
            ),
            "blueprint" to Schema.obj(
                properties = mapOf(
                    "directFactualPct" to Schema.integer(),
                    "statementBasedPct" to Schema.integer(),
                    "assertionReasonPct" to Schema.integer(),
                    "matchFollowingPct" to Schema.integer(),
                    "chronologicalPct" to Schema.integer(),
                    "easyPct" to Schema.integer("Percentage of easy questions 0..100"),
                    "mediumPct" to Schema.integer("Percentage of medium questions 0..100"),
                    "hardPct" to Schema.integer("Percentage of hard questions 0..100"),
                    "difficultySummary" to Schema.string(),
                    "trapPatterns" to Schema.string(),
                    "topicWeightage" to Schema.string(),
                    "repeatedConcepts" to Schema.string(),
                    "confidenceLevel" to Schema.string()
                )
            ),
            "knowledgeGaps" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "subjectId" to Schema.enumeration(subjectEnum),
                        "topic_hi" to Schema.string(),
                        "title_hi" to Schema.string("Concise title for the new fact, date, or scheme"),
                        "content_hi" to Schema.string("Detailed verified fact and exam explanation in Hindi")
                    )
                )
            )
        )
    )

    private val generatedMcqSchema = Schema.obj(
        properties = mapOf(
            "mcqs" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "question_hi" to Schema.string(),
                        "options_hi" to Schema.array(Schema.string()),
                        "correctIndex" to Schema.integer(),
                        "explanation_hi" to Schema.string(),
                        "subjectId" to Schema.enumeration(subjectEnum),
                        "topic_hi" to Schema.string(),
                        "difficulty" to Schema.enumeration(listOf("सरल", "मध्यम", "कठिन")),
                        "sourceNoteIds" to Schema.array(Schema.string())
                    )
                )
            )
        )
    )

    private fun createStructuredModel(
        modelName: String,
        level: ThinkingLevel,
        schema: Schema
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = schema
            maxOutputTokens = 8192
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        }
    )

    private fun createTextModel(
        modelName: String,
        level: ThinkingLevel
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            maxOutputTokens = 1024
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        }
    )

    private val explanationSchema = Schema.obj(
        properties = mapOf(
            "items" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "id" to Schema.string(),
                        "explanation_hi" to Schema.string("Clear factual Hindi explanation grounded in provided notes")
                    )
                )
            )
        )
    )

    private val translationSchema = Schema.obj(
        properties = mapOf(
            "question_en" to Schema.string(),
            "options_en" to Schema.array(Schema.string()),
            "explanation_en" to Schema.string()
        )
    )

    private val primaryExtractionModel by lazy {
        createStructuredModel("gemini-4-hydrogen", ThinkingLevel.LOW, extractionSchema)
    }
    private val fallbackExtractionModel by lazy {
        createStructuredModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, extractionSchema)
    }

    private val primaryMcqGenModel by lazy {
        createStructuredModel("gemini-4-hydrogen", ThinkingLevel.LOW, generatedMcqSchema)
    }
    private val fallbackMcqGenModel by lazy {
        createStructuredModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, generatedMcqSchema)
    }

    private val primaryExplanationModel by lazy {
        createStructuredModel("gemini-4-hydrogen", ThinkingLevel.LOW, explanationSchema)
    }
    private val fallbackExplanationModel by lazy {
        createStructuredModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, explanationSchema)
    }

    private val primaryTranslateModel by lazy {
        createStructuredModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, translationSchema)
    }

    private val primaryTutorModel by lazy {
        createTextModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }
    private val fallbackTutorModel by lazy {
        createTextModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun processExamPaper(
        examName: String,
        examYear: String,
        paperShift: String,
        source: String,
        rawText: String,
        answerKeyText: String,
        imageBitmap: Bitmap?,
        pdfBytes: ByteArray? = null,
        existingNotesSample: List<NoteEntity>,
        nextBlueprintVersion: Long,
        adminUid: String
    ): ExamExtractionBundle {
        if (pdfBytes != null && pdfBytes.size > MAX_INLINE_PDF_BYTES) {
            throw IllegalArgumentException("PDF फ़ाइल का आकार 18 MB से कम होना चाहिए।")
        }

        val notesContext = existingNotesSample.take(35).joinToString("\n") {
            "[${it.subjectId} | ${it.topicHi}] ${it.titleHi}: ${it.contentHi.take(180)}"
        }

        val instruction = """
            You are an expert RPSC / RSSB Rajasthan GK Exam Analyst.
            Analyze the provided exam paper ($examName $examYear, Shift: $paperShift, Source: $source).
            1. Extract Rajasthan GK MCQs in Hindi Devanagari with exactly 4 options.
               Include accurate questionType (Direct / Statement / Assertion-Reason / Match / Chronological) and pageRef (e.g. "पृष्ठ 1 / Q.4").
               CRITICAL RULE: Never guess or invent official answers. If an official answer key is NOT provided or does not cover a question with certainty, set correctIndex = -1 and uncertain = true.
            2. Analyze the exam pattern blueprint:
               - Question type mix (%): directFactualPct, statementBasedPct, assertionReasonPct, matchFollowingPct, chronologicalPct.
               - Difficulty distribution (%): easyPct, mediumPct, hardPct (should sum to ~100) plus difficultySummary.
               - trapPatterns, topicWeightage, repeatedConcepts, and confidenceLevel (in Hindi).
            3. Knowledge Gap Detection:
               Compare extracted facts, dates, schemes, and historical details against the Existing Notes Reference below.
               Propose ONLY genuinely missing facts/dates/schemes/details as new supplementary notes (subjectId, topic_hi, title_hi, content_hi with detailed explanation). Never rewrite or overwrite existing notes.
            Existing Notes Reference:
            $notesContext
        """.trimIndent()

        val prompt = content {
            text(instruction)
            if (imageBitmap != null) {
                image(imageBitmap)
            }
            if (pdfBytes != null) {
                inlineData(pdfBytes, "application/pdf")
            }
            if (rawText.isNotBlank()) {
                text("Exam Paper Text / JSON:\n${rawText.take(18000)}")
            }
            if (answerKeyText.isNotBlank()) {
                text("Official Answer Key:\n${answerKeyText.take(4500)}")
            }
        }

        val jsonString = runWithFallback(primaryExtractionModel, fallbackExtractionModel) { model ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            buf.toString()
        }

        return parseExtractionResponse(
            jsonString = jsonString,
            examName = examName,
            examYear = examYear,
            source = source,
            nextBlueprintVersion = nextBlueprintVersion,
            adminUid = adminUid
        )
    }

    fun parseExtractionResponse(
        jsonString: String,
        examName: String,
        examYear: String,
        source: String,
        nextBlueprintVersion: Long,
        adminUid: String
    ): ExamExtractionBundle {
        val root = JSONObject(jsonString)
        val examLabel = "$examName $examYear".trim()

        val extractedItems = mutableListOf<AiReviewItem>()
        val qArray = root.optJSONArray("questions")
        if (qArray != null) {
            for (i in 0 until qArray.length()) {
                val qObj = qArray.optJSONObject(i) ?: continue
                val qHi = qObj.optString("question_hi").trim()
                val optsArr = qObj.optJSONArray("options_hi") ?: continue
                if (qHi.isBlank() || optsArr.length() != 4) continue
                val opts = (0 until 4).map { optsArr.optString(it).trim() }
                if (opts.any { it.isBlank() }) continue

                val rawCi = qObj.optInt("correctIndex", -1)
                val isUncertain = qObj.optBoolean("uncertain", rawCi !in 0..3) || rawCi !in 0..3
                // Never invent or fall back to 0 for unverified official answers
                val safeCorrectIndex: Long = if (isUncertain) -1L else rawCi.toLong()
                val sid = Taxonomy.normalizeSubjectId(qObj.optString("subjectId")) ?: "samanya_gyan"
                val qType = qObj.optString("questionType").trim().ifBlank { "Direct" }
                val pageRef = qObj.optString("pageRef").trim().ifBlank { "प्रश्न #${i + 1}" }

                extractedItems.add(
                    AiReviewItem(
                        itemType = "EXTRACTED_MCQ",
                        status = "PENDING",
                        subjectId = sid,
                        topicHi = qObj.optString("topic_hi").trim().ifBlank { "विविध" },
                        uncertain = isUncertain,
                        questionHi = qHi,
                        optionsHi = opts,
                        correctIndex = safeCorrectIndex,
                        explanationHi = qObj.optString("explanation_hi").trim()
                            .ifBlank { if (isUncertain) "आधिकारिक उत्तर कुंजी से मैन्युअल सत्यापन आवश्यक है।" else "" },
                        examSource = "$examLabel ($source)",
                        questionType = qType,
                        difficulty = qType,
                        pageRef = pageRef,
                        stemHash = Taxonomy.sha256Hex(Taxonomy.normalizeStemForDedup(qHi)),
                        createdBy = adminUid
                    )
                )
            }
        }

        val bpObj = root.optJSONObject("blueprint") ?: JSONObject()
        val easy = bpObj.optInt("easyPct", 30).toLong().coerceIn(0L, 100L)
        val medium = bpObj.optInt("mediumPct", 50).toLong().coerceIn(0L, 100L)
        val hard = bpObj.optInt("hardPct", 20).toLong().coerceIn(0L, 100L)
        val diffSummary = bpObj.optString("difficultySummary").trim()
            .ifBlank { "सरल $easy% • मध्यम $medium% • कठिन $hard%" }

        val blueprint = AiPatternBlueprint(
            version = nextBlueprintVersion,
            examName = examName,
            examYear = examYear,
            status = "PENDING",
            directFactualPct = bpObj.optInt("directFactualPct", 50).toLong().coerceIn(0L, 100L),
            statementBasedPct = bpObj.optInt("statementBasedPct", 20).toLong().coerceIn(0L, 100L),
            assertionReasonPct = bpObj.optInt("assertionReasonPct", 10).toLong().coerceIn(0L, 100L),
            matchFollowingPct = bpObj.optInt("matchFollowingPct", 10).toLong().coerceIn(0L, 100L),
            chronologicalPct = bpObj.optInt("chronologicalPct", 10).toLong().coerceIn(0L, 100L),
            easyPct = easy,
            mediumPct = medium,
            hardPct = hard,
            difficultySummary = diffSummary,
            trapPatterns = bpObj.optString("trapPatterns").ifBlank { "तथ्यात्मक व तिथियों से जुड़े भ्रामक विकल्प" },
            topicWeightage = bpObj.optString("topicWeightage").ifBlank { "इतिहास, भूगोल एवं कला-संस्कृति प्रमुख" },
            repeatedConcepts = bpObj.optString("repeatedConcepts").ifBlank { "प्रजामण्डल, दुर्ग, नदियाँ एवं योजनाएँ" },
            confidenceLevel = bpObj.optString("confidenceLevel").ifBlank { "मध्यम-उच्च" },
            sourcePaper = "$examLabel ($source)",
            createdBy = adminUid
        )

        val gapItems = mutableListOf<AiReviewItem>()
        val gapsArr = root.optJSONArray("knowledgeGaps")
        if (gapsArr != null) {
            for (i in 0 until gapsArr.length()) {
                val gObj = gapsArr.optJSONObject(i) ?: continue
                val titleHi = gObj.optString("title_hi").trim()
                val contentHi = gObj.optString("content_hi").trim()
                if (titleHi.isBlank() || contentHi.isBlank()) continue
                val sid = Taxonomy.normalizeSubjectId(gObj.optString("subjectId")) ?: "samanya_gyan"
                gapItems.add(
                    AiReviewItem(
                        itemType = "NOTE_GAP",
                        status = "PENDING",
                        subjectId = sid,
                        topicHi = gObj.optString("topic_hi").trim().ifBlank { titleHi.take(40) },
                        uncertain = false,
                        titleHi = titleHi,
                        contentHi = contentHi,
                        explanationHi = "परीक्षा स्रोत ($examLabel) से प्राप्त अतिरिक्त प्रमाणित तथ्य।",
                        examSource = "$examLabel ($source)",
                        createdBy = adminUid
                    )
                )
            }
        }

        return ExamExtractionBundle(
            extractedQuestions = extractedItems,
            blueprint = blueprint,
            knowledgeGaps = gapItems
        )
    }

    suspend fun generatePatternMatchedMcqs(
        subjectId: String,
        sourceNotes: List<NoteEntity>,
        activeBlueprint: AiPatternBlueprint?,
        existingStemHashes: Set<String>,
        count: Int,
        adminUid: String
    ): McqGenerationResult {
        if (sourceNotes.isEmpty()) return McqGenerationResult(emptyList(), 0)
        val boundedNotes = sourceNotes.take(18)
        val notesPayload = boundedNotes.joinToString("\n") {
            "NoteID=${it.id} | Topic=${it.topicHi} | Title=${it.titleHi}\nContent=${it.contentHi.take(500)}"
        }
        val blueprintSpec = if (activeBlueprint != null) {
            """
            Active Pattern Blueprint (${activeBlueprint.examName} ${activeBlueprint.examYear} v${activeBlueprint.version}):
            - Question Types: Direct ${activeBlueprint.directFactualPct}%, Statement ${activeBlueprint.statementBasedPct}%, Assertion-Reason ${activeBlueprint.assertionReasonPct}%, Match ${activeBlueprint.matchFollowingPct}%, Chronological ${activeBlueprint.chronologicalPct}%
            - Difficulty Distribution: Easy ${activeBlueprint.easyPct}%, Medium ${activeBlueprint.mediumPct}%, Hard ${activeBlueprint.hardPct}% (${activeBlueprint.difficultySummary})
            - Topic Weightage Guidance: ${activeBlueprint.topicWeightage}
            - Trap Option Patterns: ${activeBlueprint.trapPatterns}
            """.trimIndent()
        } else {
            "Standard RPSC/RSSB Pattern: Direct 50%, Statement-based 25%, Match-following 15%, Chronological 10%; Difficulty: Easy 30%, Medium 50%, Hard 20%."
        }

        val prompt = """
            Generate $count original, unambiguous Rajasthan GK MCQs in Hindi Devanagari strictly grounded ONLY in the provided approved source notes.
            SubjectId: $subjectId
            $blueprintSpec

            Strict Grounding & Quality Rules:
            - Every question MUST be directly verifiable from the provided Source Notes. Do not use external facts not present in the notes.
            - Match the active blueprint's question patterns, topic weightage, and difficulty distribution.
            - Exactly 4 distinct Hindi options, exactly 1 unambiguously correct answer (correctIndex 0..3).
            - Include detailed explanation_hi grounded in the cited note.
            - Include sourceNoteIds containing ONLY exact NoteID string(s) from the list below.

            Source Notes:
            $notesPayload
        """.trimIndent()

        val jsonString = runWithFallback(primaryMcqGenModel, fallbackMcqGenModel) { model ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            buf.toString()
        }

        return parseAndValidateGeneratedMcqs(
            jsonString = jsonString,
            subjectId = subjectId,
            sourceNotes = boundedNotes,
            activeBlueprint = activeBlueprint,
            existingStemHashes = existingStemHashes,
            adminUid = adminUid
        )
    }

    fun parseAndValidateGeneratedMcqs(
        jsonString: String,
        subjectId: String,
        sourceNotes: List<NoteEntity>,
        activeBlueprint: AiPatternBlueprint?,
        existingStemHashes: Set<String>,
        adminUid: String
    ): McqGenerationResult {
        val root = JSONObject(jsonString)
        val arr = root.optJSONArray("mcqs") ?: return McqGenerationResult(emptyList(), 0)
        val validNoteIds = sourceNotes.map { it.id }.toSet()
        val seenStems = existingStemHashes.toMutableSet()
        val results = mutableListOf<AiReviewItem>()
        var rejectedCount = 0

        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val qHi = obj.optString("question_hi").trim()
            val optsArr = obj.optJSONArray("options_hi")
            val ci = obj.optInt("correctIndex", -1)
            val expHi = obj.optString("explanation_hi").trim()

            if (qHi.isBlank() || optsArr == null || optsArr.length() != 4 || ci !in 0..3 || expHi.length < 8) {
                rejectedCount++
                continue
            }

            val opts = (0 until 4).map { optsArr.optString(it).trim() }
            val normalizedOpts = opts.map { it.lowercase().replace(Regex("\\s+"), " ") }
            if (opts.any { it.isBlank() } || normalizedOpts.distinct().size < 4) {
                rejectedCount++
                continue
            }

            // Verify sourceNoteIds strictly reference real approved note IDs provided to the model
            val noteIdsArr = obj.optJSONArray("sourceNoteIds")
            val verifiedNoteIds = if (noteIdsArr != null) {
                (0 until noteIdsArr.length())
                    .mapNotNull { noteIdsArr.optString(it).trim().takeIf { id -> id in validNoteIds } }
                    .distinct()
            } else emptyList()

            if (verifiedNoteIds.isEmpty()) {
                rejectedCount++
                continue
            }

            val stemHash = Taxonomy.sha256Hex(Taxonomy.normalizeStemForDedup(qHi))
            if (!seenStems.add(stemHash)) {
                rejectedCount++
                continue
            }

            val matchedNote = sourceNotes.firstOrNull { it.id == verifiedNoteIds.first() }
            results.add(
                AiReviewItem(
                    itemType = "AI_MCQ",
                    status = "PENDING",
                    subjectId = Taxonomy.normalizeSubjectId(obj.optString("subjectId")) ?: subjectId,
                    topicHi = obj.optString("topic_hi").trim()
                        .ifBlank { matchedNote?.topicHi ?: sourceNotes.first().topicHi },
                    uncertain = false,
                    questionHi = qHi,
                    optionsHi = opts,
                    correctIndex = ci.toLong(),
                    explanationHi = expHi,
                    examSource = activeBlueprint?.let { "AI Blueprint v${it.version} (${it.examName})" } ?: "AI Pattern Matched",
                    questionType = obj.optString("questionType").trim().ifBlank { "Pattern-Matched" },
                    difficulty = obj.optString("difficulty").trim().ifBlank { "मध्यम" },
                    blueprintId = activeBlueprint?.id,
                    stemHash = stemHash,
                    sourceNoteIds = verifiedNoteIds,
                    createdBy = adminUid
                )
            )
        }
        return McqGenerationResult(accepted = results, rejectedCount = rejectedCount)
    }

    /**
     * Resolves missing, placeholder, or cross-reference explanations ("उपर्युक्त प्रश्न की व्याख्या देखें", etc.)
     * using matching server-side Notes + Gemini AI (Firebase AI Logic), with a deterministic note-grounded
     * fallback when Firebase AI is offline/unavailable.
     */
    suspend fun enrichMissingExplanations(
        mcqs: List<McqEntity>,
        notesByMcqId: Map<String, List<NoteEntity>>,
        firebaseReady: Boolean
    ): Map<String, String> {
        val targets = mcqs.filter { Taxonomy.needsExplanationEnrichment(it.explanationHi) }
        if (targets.isEmpty()) return emptyMap()

        val resolved = linkedMapOf<String, String>()

        if (firebaseReady) {
            for (chunk in targets.chunked(8)) {
                val payload = chunk.joinToString("\n\n") { m ->
                    val opts = m.optionsList()
                    val ans = opts.getOrElse(m.correctIndex) { "" }
                    val notes = notesByMcqId[m.id].orEmpty().take(3).joinToString(" | ") { n ->
                        "${n.titleHi}: ${n.contentHi.take(360)}"
                    }
                    """
                    ID: ${m.id}
                    Topic: ${m.topicHi} (${Taxonomy.getSubjectTitleHi(m.subjectId)})
                    Question: ${m.questionHi}
                    Correct Option (${m.correctIndex + 1}): $ans
                    Other Options: ${opts.joinToString(" / ")}
                    Reference Notes: ${notes.ifBlank { "None" }}
                    """.trimIndent()
                }

                val prompt = """
                    You are an expert RPSC/RSSB Rajasthan GK educator.
                    For each MCQ below, its original explanation was missing or a cross-reference like "उपर्युक्त प्रश्न की व्याख्या देखें".
                    Write a clear, self-contained, accurate Hindi (Devanagari) explanation ('explanation_hi') grounded in the Reference Notes and matching the verified Correct Option.
                    Format each explanation_hi cleanly using these exact section labels and bullet lines:
                    मुख्य बिंदु:
                    • [Main factual reason explaining the correct option]
                    • [Supporting date, ruler, location, or scheme detail]
                    अतिरिक्त जानकारी:
                    • [1-2 concise related Rajasthan GK exam facts]
                    Never write cross-references like "उपर्युक्त प्रश्न", "ऊपर देखें", or page numbers.

                    MCQs:
                    $payload
                """.trimIndent()

                try {
                    val jsonStr = runWithFallback(primaryExplanationModel, fallbackExplanationModel) { model ->
                        val buf = StringBuilder()
                        model.generateContentStream(prompt).collect { c -> buf.append(c.text.orEmpty()) }
                        buf.toString()
                    }
                    val arr = JSONObject(jsonStr).optJSONArray("items")
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val obj = arr.optJSONObject(i) ?: continue
                            val id = obj.optString("id").trim()
                            val exp = obj.optString("explanation_hi").trim()
                            if (id.isNotBlank() && !Taxonomy.needsExplanationEnrichment(exp)) {
                                resolved[id] = exp
                            }
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "AI explanation enrichment failed for chunk; using Note-grounded resolver", e)
                }
            }
        }

        for (m in targets) {
            if (!resolved.containsKey(m.id)) {
                resolved[m.id] = buildNoteGroundedExplanation(m, notesByMcqId[m.id].orEmpty())
            }
        }
        return resolved
    }

    fun buildNoteGroundedExplanation(mcq: McqEntity, matchingNotes: List<NoteEntity>): String {
        val correctAns = mcq.optionsList().getOrNull(mcq.correctIndex).orEmpty().trim()
        val keywords = Taxonomy.extractSearchKeywords(correctAns, mcq.questionHi, mcq.topicHi, maxKeywords = 6)

        // Score note sentences/bullets by overlap with correct answer & question keywords
        val scoredLines = matchingNotes.flatMap { note ->
            val rawLines = note.contentHi.split('\n', '।')
                .map { it.trim().trimStart('•', '-', ' ') }
                .filter { it.length >= 20 && !Taxonomy.needsExplanationEnrichment(it) }
            rawLines.map { line ->
                var score = 0
                if (correctAns.length >= 2 && line.contains(correctAns, ignoreCase = true)) score += 6
                keywords.forEach { kw ->
                    if (line.contains(kw, ignoreCase = true)) score += 2
                }
                if (note.topicHi.isNotBlank() && mcq.topicHi.contains(note.topicHi.take(10), ignoreCase = true)) {
                    score += 1
                }
                Triple(score, line, note.titleHi)
            }
        }.sortedByDescending { it.first }

        val bestMatches = scoredLines.filter { it.first >= 2 }.take(3)
        val cleanTopic = mcq.topicHi.replace(Regex("^\\d+\\.\\s*"), "").trim()
        val extraNote = matchingNotes.firstOrNull { n ->
            bestMatches.none { it.third == n.titleHi }
        } ?: matchingNotes.firstOrNull()
        val extraFact = extraNote?.contentHi
            ?.split('\n', '।')
            ?.map { it.trim().trimStart('•', '-', ' ') }
            ?.firstOrNull { line ->
                line.length >= 24 && bestMatches.none { it.second == line }
            }
            ?.take(180)
            ?.trimEnd('।')

        if (bestMatches.isNotEmpty()) {
            return buildString {
                appendLine("मुख्य बिंदु:")
                bestMatches.forEach { (_, line, title) ->
                    val snippet = line.take(220).trimEnd('।')
                    appendLine("• $snippet। ($title)")
                }
                if (!extraFact.isNullOrBlank()) {
                    appendLine("अतिरिक्त जानकारी:")
                    append("• संदर्भ (${extraNote.titleHi}): $extraFact।")
                } else if (cleanTopic.isNotBlank()) {
                    appendLine("अतिरिक्त जानकारी:")
                    append("• यह तथ्य ${Taxonomy.getSubjectTitleHi(mcq.subjectId)} के '$cleanTopic' प्रकरण से संबंधित है।")
                }
            }.trim()
        }

        val fallbackNote = matchingNotes.firstOrNull()
        val fallbackFact = fallbackNote?.contentHi
            ?.split('\n', '।')
            ?.firstOrNull { it.trim().length >= 20 }
            ?.trim()
            ?.take(200)
            ?.trimEnd('।')

        return buildString {
            appendLine("मुख्य बिंदु:")
            if (correctAns.isNotBlank()) {
                append("• सही उत्तर '${correctAns}' है")
                if (cleanTopic.isNotBlank()) append(" (प्रकरण: $cleanTopic)")
                appendLine("।")
            }
            if (!fallbackFact.isNullOrBlank()) {
                appendLine("अतिरिक्त जानकारी:")
                append("• संदर्भ तथ्य (${fallbackNote.titleHi}): $fallbackFact।")
            } else {
                append("• ${Taxonomy.getSubjectTitleHi(mcq.subjectId)} के अंतर्गत '$cleanTopic' से संबंधित यह तथ्य RPSC/RSSB परीक्षाओं में प्रमुखता से पूछा जाता है।")
            }
        }.trim()
    }

    suspend fun translateMcqToEnglish(mcq: McqEntity, firebaseReady: Boolean): TranslatedMcq? {
        if (mcq.hasEnglishContent()) {
            return TranslatedMcq(mcq.questionEn, mcq.optionsEnList(), mcq.explanationEn)
        }
        if (!firebaseReady) return null
        val prompt = """
            Translate this Rajasthan GK multiple-choice question accurately into crisp academic English.
            Preserve proper nouns (Mewar, Marwar, Kalibanga, RPSC, etc.) faithfully.
            Question (Hindi): ${mcq.questionHi}
            Options (Hindi 1..4):
            1. ${mcq.option0Hi}
            2. ${mcq.option1Hi}
            3. ${mcq.option2Hi}
            4. ${mcq.option3Hi}
            Explanation (Hindi): ${mcq.explanationHi}
        """.trimIndent()

        return try {
            val jsonStr = withTimeout(PRIMARY_TIMEOUT_MS) {
                val buf = StringBuilder()
                primaryTranslateModel.generateContentStream(prompt).collect { c -> buf.append(c.text.orEmpty()) }
                buf.toString()
            }
            val obj = JSONObject(jsonStr)
            val qEn = obj.optString("question_en").trim()
            val arr = obj.optJSONArray("options_en")
            val opts = if (arr != null && arr.length() == 4) {
                (0 until 4).map { arr.optString(it).trim() }
            } else emptyList()
            val expEn = obj.optString("explanation_en").trim()
            if (qEn.isNotBlank() && opts.size == 4 && opts.all { it.isNotBlank() }) {
                TranslatedMcq(qEn, opts, expEn)
            } else null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "English toggle translation failed", e)
            null
        }
    }

    suspend fun explainMcqDoubtForStudent(
        mcq: McqEntity,
        groundingNotes: List<NoteEntity>,
        studentQuestion: String = "",
        firebaseReady: Boolean = false
    ): String {
        val ans = mcq.optionsList().getOrElse(mcq.correctIndex) { "" }
        if (firebaseReady) {
            val notesContext = groundingNotes.take(4).joinToString("\n") {
                "- [${it.subjectId} | ${it.topicHi}] ${it.titleHi}: ${it.contentHi.take(280)}"
            }
            val prompt = """
                You are a friendly expert RPSC / RSSB Rajasthan GK Tutor in Hindi Devanagari.
                Question: ${mcq.questionHi}
                Verified Correct Option (${mcq.correctIndex + 1}): $ans
                All Options: ${mcq.optionsList().joinToString(" | ")}
                Student's Specific Doubt/Question: ${studentQuestion.ifBlank { "मुझे इस प्रश्न और सही उत्तर की सरल व्याख्या समझाइए।" }}

                Reference Approved Facts:
                $notesContext

                Task: Provide a crisp, structured Hindi Devanagari explanation addressing the student's doubt directly.
                Structure:
                मुख्य बिंदु:
                • [स्पष्ट कारण कि यह उत्तर क्यों सही है]
                • [प्रमाणित संदर्भ या ऐतिहासिक/भौगोलिक विवरण]
                परीक्षा टिप (Exam Tip):
                • [RPSC/RSSB में इस विषय से जुड़े याद रखने योग्य मुख्य बिंदु]
            """.trimIndent()

            try {
                val response = withTimeout(PRIMARY_TIMEOUT_MS) {
                    val buf = StringBuilder()
                    primaryTutorModel.generateContentStream(prompt).collect { chunk ->
                        buf.append(chunk.text.orEmpty())
                    }
                    buf.toString().trim()
                }
                if (response.isNotBlank() && response.length >= 20) {
                    return response
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Ai tutor query failed; falling back to note-grounded explanation", e)
            }
        }
        return buildNoteGroundedExplanation(mcq, groundingNotes)
    }
}

