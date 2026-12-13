package com.example.data.local

import android.content.Context
import android.util.Log
import androidx.room.withTransaction
import com.example.BuildConfig
import com.example.core.FeatureFlags
import com.example.core.Taxonomy
import com.example.data.remote.api.ApiClient
import com.example.data.remote.api.PackEntryDto
import com.example.data.remote.api.PackManifestDto
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.security.MessageDigest
import java.util.zip.GZIPInputStream

data class PackSyncSummary(
    val updatedSubjects: List<String> = emptyList(),
    val skippedSubjects: List<String> = emptyList(),
    val failedSubjects: List<String> = emptyList(),
    val manifestVersion: Long = 0L,
    val message: String = ""
)

class ContentPackSyncRepository(
    private val context: Context,
    private val db: VijetaDatabase,
    private val httpClient: OkHttpClient = ApiClient.okHttpClient
) {
    private val downloadedPackDao = db.downloadedPackDao()
    private val noteDao = db.noteDao()
    private val flashcardDao = db.flashcardDao()
    private val mcqDao = db.mcqDao()
    private val gson = Gson()

    fun observeDownloadedPacks(): Flow<List<DownloadedPackEntity>> = downloadedPackDao.observeAll()

    suspend fun getDownloadedPacks(): List<DownloadedPackEntity> = withContext(Dispatchers.IO) {
        downloadedPackDao.getAll()
    }

    suspend fun syncAllUpdatedPacks(targetSubjects: Set<String>? = null): Result<PackSyncSummary> =
        withContext(Dispatchers.IO) {
            runCatching {
                val manifest = fetchManifest().getOrElse { err ->
                    return@runCatching PackSyncSummary(
                        message = err.localizedMessage ?: "मैनिफ़ेस्ट उपलब्ध नहीं है।"
                    )
                }
                val localPacks: List<DownloadedPackEntity> = downloadedPackDao.getAll()
                val localBySubject: Map<String, DownloadedPackEntity> = localPacks.associateBy { it.subjectId }
                val updated = mutableListOf<String>()
                val skipped = mutableListOf<String>()
                val failed = mutableListOf<String>()

                for ((rawSubject, entry) in manifest.packs) {
                    val subjectId = Taxonomy.normalizeSubjectId(rawSubject) ?: continue
                    if (targetSubjects != null && subjectId !in targetSubjects) continue
                    val local: DownloadedPackEntity? = localBySubject[subjectId]
                    val sameVersionAndHash = local != null &&
                        local.packVersion >= entry.version &&
                        (entry.sha256.isBlank() || local.sha256.equals(entry.sha256, ignoreCase = true))
                    if (sameVersionAndHash) {
                        skipped.add(subjectId)
                        continue
                    }
                    if (entry.url.isBlank()) {
                        skipped.add(subjectId)
                        continue
                    }
                    val res = downloadAndApplyPack(subjectId, entry)
                    if (res.isSuccess) updated.add(subjectId) else failed.add(subjectId)
                }

                PackSyncSummary(
                    updatedSubjects = updated,
                    skippedSubjects = skipped,
                    failedSubjects = failed,
                    manifestVersion = manifest.manifestVersion,
                    message = if (updated.isNotEmpty()) {
                        "${updated.size} विषय पैक अपडेट हुए"
                    } else {
                        "सभी पैक अद्यतन हैं"
                    }
                )
            }
        }

    suspend fun syncSubjectPack(subjectId: String): Result<DownloadedPackEntity> =
        withContext(Dispatchers.IO) {
            runCatching {
                val norm = Taxonomy.normalizeSubjectId(subjectId)
                    ?: error("अमान्य विषय: $subjectId")
                val manifest = fetchManifest().getOrThrow()
                val entry = manifest.packs[norm]
                    ?: error("मैनिफ़ेस्ट में विषय '$norm' का पैक नहीं मिला।")
                if (entry.url.isBlank()) error("पैक URL रिक्त है।")
                downloadAndApplyPack(norm, entry).getOrThrow()
            }
        }

    suspend fun fetchManifest(): Result<PackManifestDto> = withContext(Dispatchers.IO) {
        val cdnUrl = BuildConfig.CDN_MANIFEST_URL.trim()
        if (cdnUrl.startsWith("https://") && !cdnUrl.contains(".invalid")) {
            val cdnRes = runCatching {
                val req = Request.Builder().url(cdnUrl).get().build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("CDN manifest HTTP ${resp.code}")
                    val body = resp.body?.string().orEmpty()
                    gson.fromJson(body, PackManifestDto::class.java)
                }
            }
            if (cdnRes.isSuccess) return@withContext cdnRes
        }
        if (ApiClient.isConfigured) {
            return@withContext runCatching { ApiClient.service.getManifest() }
        }
        Result.failure(IllegalStateException("ऑफ़लाइन मोड या CDN कॉन्फ़िगर नहीं है।"))
    }

    private suspend fun downloadAndApplyPack(
        subjectId: String,
        entry: PackEntryDto
    ): Result<DownloadedPackEntity> = runCatching {
        val req = Request.Builder().url(entry.url).get().build()
        val gzipBytes = httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Pack download HTTP ${resp.code}")
            resp.body?.bytes() ?: error("Empty pack payload")
        }
        ingestGzipPackBytes(
            subjectId = subjectId,
            gzipBytes = gzipBytes,
            packVersion = entry.version,
            expectedSha256 = entry.sha256
        ).getOrThrow()
    }

    suspend fun ingestGzipPackBytes(
        subjectId: String,
        gzipBytes: ByteArray,
        packVersion: Long = 1L,
        expectedSha256: String = ""
    ): Result<DownloadedPackEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val normSubject = Taxonomy.normalizeSubjectId(subjectId)
                ?: error("अमान्य विषय: $subjectId")
            val actualSha = sha256Bytes(gzipBytes)
            if (expectedSha256.isNotBlank() && !actualSha.equals(expectedSha256, ignoreCase = true)) {
                error("पैक SHA-256 सत्यापन विफल (expected=$expectedSha256, actual=$actualSha)")
            }
            val jsonText = GZIPInputStream(ByteArrayInputStream(gzipBytes)).bufferedReader(Charsets.UTF_8).use {
                it.readText()
            }
            ingestPackJson(
                defaultSubjectId = normSubject,
                jsonText = jsonText,
                packVersion = packVersion,
                sha256 = actualSha
            ).getOrThrow()
        }
    }

    suspend fun ingestPackJson(
        defaultSubjectId: String,
        jsonText: String,
        packVersion: Long = 1L,
        sha256: String = Taxonomy.sha256Hex(jsonText)
    ): Result<DownloadedPackEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val normSubject = Taxonomy.normalizeSubjectId(defaultSubjectId)
                ?: error("अमान्य विषय: $defaultSubjectId")
            val root = JSONObject(jsonText)
            val resolvedVersion = root.optLong("version", packVersion)

            val notes = mutableListOf<NoteEntity>()
            val flashcards = mutableListOf<FlashcardEntity>()
            val mcqs = mutableListOf<McqEntity>()

            fun parseNoteObj(obj: JSONObject, idx: Int) {
                val sid = Taxonomy.normalizeSubjectId(obj.optString("subjectId")) ?: normSubject
                val isCa = obj.optBoolean("isCurrentAffairs", false)
                if (isCa && !FeatureFlags.ENABLE_CURRENT_AFFAIRS) return
                val titleHi = obj.optString("titleHi").ifBlank { obj.optString("title_hi") }.trim()
                val titleEn = obj.optString("titleEn").ifBlank { obj.optString("title_en") }.trim()
                val contentHi = obj.optString("contentHi").ifBlank { obj.optString("content_hi") }.trim()
                val contentEn = obj.optString("contentEn").ifBlank { obj.optString("content_en") }.trim()
                val resolvedTitle = Taxonomy.resolveHindiText(titleHi, titleEn)
                val resolvedContent = Taxonomy.resolveHindiText(contentHi, contentEn)
                if (resolvedTitle.isBlank() && resolvedContent.isBlank()) return
                val id = obj.optString("id").ifBlank { "${sid}_note_$idx" }
                notes.add(
                    NoteEntity(
                        id = id,
                        titleHi = resolvedTitle,
                        contentHi = resolvedContent,
                        titleEn = titleEn,
                        contentEn = contentEn,
                        subjectId = sid,
                        topicHi = obj.optString("topicHi").ifBlank { obj.optString("topic_hi") }.trim()
                            .ifBlank { resolvedTitle.take(40) },
                        isCurrentAffairs = isCa,
                        isAutoAddedFromExam = obj.optBoolean("isAutoAddedFromExam", false),
                        examSource = obj.optString("examSource"),
                        source = obj.optString("source").ifBlank { "r2_pack" },
                        createdAt = obj.optLong("createdAtMs", System.currentTimeMillis())
                    )
                )
            }

            fun parseFlashcardObj(obj: JSONObject, idx: Int) {
                val sid = Taxonomy.normalizeSubjectId(obj.optString("subjectId")) ?: normSubject
                val frontHi = obj.optString("frontHi")
                    .ifBlank { obj.optString("front_hi") }
                    .ifBlank { obj.optString("front") }.trim()
                val backHi = obj.optString("backHi")
                    .ifBlank { obj.optString("back_hi") }
                    .ifBlank { obj.optString("back") }.trim()
                val frontEn = obj.optString("frontEn").ifBlank { obj.optString("front_en") }.trim()
                val backEn = obj.optString("backEn").ifBlank { obj.optString("back_en") }.trim()
                val f = Taxonomy.resolveHindiText(frontHi, frontEn)
                val b = Taxonomy.resolveHindiText(backHi, backEn)
                if (f.isBlank() || b.isBlank()) return
                val id = obj.optString("id").ifBlank { "${sid}_fc_$idx" }
                flashcards.add(
                    FlashcardEntity(
                        id = id,
                        frontHi = f,
                        backHi = b,
                        frontEn = frontEn,
                        backEn = backEn,
                        subjectId = sid,
                        topicHi = obj.optString("topicHi").ifBlank { obj.optString("topic_hi") }.trim()
                            .ifBlank { Taxonomy.getSubjectTitleHi(sid) },
                        createdAt = obj.optLong("createdAtMs", System.currentTimeMillis())
                    )
                )
            }

            fun parseMcqObj(obj: JSONObject, idx: Int) {
                val sid = Taxonomy.normalizeSubjectId(obj.optString("subjectId")) ?: normSubject
                val isCa = obj.optBoolean("isCurrentAffairs", false)
                if (isCa && !FeatureFlags.ENABLE_CURRENT_AFFAIRS) return
                val qHi = obj.optString("questionHi").ifBlank { obj.optString("question_hi") }.trim()
                val qEn = obj.optString("questionEn").ifBlank { obj.optString("question_en") }.trim()
                val optsHiArr = obj.optJSONArray("optionsHi") ?: obj.optJSONArray("options_hi")
                val optsEnArr = obj.optJSONArray("optionsEn") ?: obj.optJSONArray("options_en")
                val correctIndex = obj.optInt("correctIndex", -1)
                if (correctIndex !in 0..3) return
                val resolvedOpts = (0 until 4).map { i ->
                    Taxonomy.resolveHindiText(optsHiArr?.optString(i), optsEnArr?.optString(i))
                }
                val resolvedQ = Taxonomy.resolveHindiText(qHi, qEn)
                if (resolvedQ.isBlank() || resolvedOpts.any { it.isBlank() }) return
                val id = obj.optString("id").ifBlank { "${sid}_mcq_$idx" }
                val expHi = Taxonomy.resolveHindiText(
                    obj.optString("explanationHi").ifBlank { obj.optString("explanation_hi") },
                    obj.optString("explanationEn").ifBlank { obj.optString("explanation_en") }
                )
                mcqs.add(
                    McqEntity(
                        id = id,
                        questionHi = resolvedQ,
                        option0Hi = resolvedOpts[0],
                        option1Hi = resolvedOpts[1],
                        option2Hi = resolvedOpts[2],
                        option3Hi = resolvedOpts[3],
                        correctIndex = correctIndex,
                        explanationHi = expHi,
                        subjectId = sid,
                        topicHi = obj.optString("topicHi").ifBlank { obj.optString("topic_hi") }.trim()
                            .ifBlank { "विविध" },
                        questionEn = qEn,
                        explanationEn = obj.optString("explanationEn")
                            .ifBlank { obj.optString("explanation_en") }.trim(),
                        source = obj.optString("source").ifBlank { "r2_pack" },
                        isAiGenerated = obj.optBoolean("isAiGenerated", obj.optBoolean("isAIgenerated", false)),
                        isCurrentAffairs = isCa,
                        examSource = obj.optString("examSource"),
                        difficulty = obj.optString("difficulty").ifBlank { "मध्यम" },
                        blueprintId = obj.optString("blueprintId"),
                        stemHash = obj.optString("stemHash")
                            .ifBlank { Taxonomy.sha256Hex(Taxonomy.normalizeStemForDedup(resolvedQ)) },
                        createdAt = obj.optLong("createdAtMs", System.currentTimeMillis()),
                        option0En = optsEnArr?.optString(0)?.trim().orEmpty(),
                        option1En = optsEnArr?.optString(1)?.trim().orEmpty(),
                        option2En = optsEnArr?.optString(2)?.trim().orEmpty(),
                        option3En = optsEnArr?.optString(3)?.trim().orEmpty()
                    )
                )
            }

            fun parseArray(arr: JSONArray?, typeHint: String?) {
                if (arr == null) return
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val ct = typeHint ?: obj.optString("contentType").uppercase()
                    when {
                        ct == "NOTE" || obj.has("titleHi") || obj.has("title_hi") || obj.has("contentHi") -> parseNoteObj(obj, i)
                        ct == "FLASHCARD" || obj.has("frontHi") || obj.has("front_hi") || obj.has("front") -> parseFlashcardObj(obj, i)
                        ct == "MCQ" || obj.has("questionHi") || obj.has("question_hi") -> parseMcqObj(obj, i)
                    }
                }
            }

            parseArray(root.optJSONArray("notes"), "NOTE")
            parseArray(root.optJSONArray("flashcards"), "FLASHCARD")
            parseArray(root.optJSONArray("mcqs"), "MCQ")
            parseArray(root.optJSONArray("items"), null)

            val packEntity = DownloadedPackEntity(
                subjectId = normSubject,
                packVersion = resolvedVersion,
                sha256 = sha256,
                mcqsCount = mcqs.size,
                notesCount = notes.size,
                flashcardsCount = flashcards.size,
                downloadedAtMs = System.currentTimeMillis()
            )

            db.withTransaction {
                notes.chunked(400).forEach { noteDao.upsertAll(it) }
                flashcards.chunked(400).forEach { flashcardDao.upsertAll(it) }
                mcqs.chunked(400).forEach { mcqDao.upsertAll(it) }
                downloadedPackDao.upsert(packEntity)
            }
            Log.i("PackSync", "Synced pack $normSubject v$resolvedVersion: notes=${notes.size}, cards=${flashcards.size}, mcqs=${mcqs.size}")
            packEntity
        }
    }

    private fun sha256Bytes(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }
}
