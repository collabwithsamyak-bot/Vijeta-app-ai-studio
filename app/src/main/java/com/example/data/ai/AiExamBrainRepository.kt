package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.core.Taxonomy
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
}
