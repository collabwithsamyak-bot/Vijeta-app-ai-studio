package com.example.data.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.core.Taxonomy
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.UUID

data class StagedExamPayload(
    val stagingId: String,
    val examName: String,
    val examYear: String,
    val paperShift: String,
    val source: String,
    val inputType: String,
    val rawText: String,
    val answerKeyText: String,
    val pdfFilename: String,
    val pdfBytes: ByteArray?,
    val imageBitmap: Bitmap?,
    val paperHash: String
)

class AiJobStagingStore(private val rootDir: File) {

    fun computePaperHash(
        examName: String,
        examYear: String,
        paperShift: String,
        inputType: String,
        rawText: String,
        answerKeyText: String,
        pdfBytes: ByteArray?,
        imageBytes: ByteArray?
    ): String {
        val contentDigest = when {
            pdfBytes != null -> sha256Bytes(pdfBytes)
            imageBytes != null -> sha256Bytes(imageBytes)
            else -> Taxonomy.sha256Hex(rawText.trim())
        }
        val keyDigest = Taxonomy.sha256Hex(answerKeyText.trim())
        val composite = listOf(
            examName.trim().lowercase(),
            examYear.trim(),
            paperShift.trim().lowercase(),
            inputType,
            contentDigest,
            keyDigest
        ).joinToString("|")
        return Taxonomy.sha256Hex(composite)
    }

    fun stagePayload(
        examName: String,
        examYear: String,
        paperShift: String,
        source: String,
        inputType: String,
        rawText: String,
        answerKeyText: String,
        pdfFilename: String,
        pdfBytes: ByteArray?,
        imageBitmap: Bitmap?
    ): StagedExamPayload {
        val stagingId = "stg_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val dir = File(rootDir, stagingId).apply { mkdirs() }

        val imageBytes: ByteArray? = imageBitmap?.let { bmp ->
            ByteArrayOutputStream().use { out ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 88, out)
                out.toByteArray()
            }
        }

        val paperHash = computePaperHash(
            examName = examName,
            examYear = examYear,
            paperShift = paperShift,
            inputType = inputType,
            rawText = rawText,
            answerKeyText = answerKeyText,
            pdfBytes = pdfBytes,
            imageBytes = imageBytes
        )

        if (pdfBytes != null) {
            File(dir, "paper.pdf").writeBytes(pdfBytes)
        }
        if (imageBytes != null) {
            File(dir, "paper_image.jpg").writeBytes(imageBytes)
        }

        val manifest = JSONObject().apply {
            put("stagingId", stagingId)
            put("examName", examName)
            put("examYear", examYear)
            put("paperShift", paperShift)
            put("source", source)
            put("inputType", inputType)
            put("rawText", rawText)
            put("answerKeyText", answerKeyText)
            put("pdfFilename", pdfFilename)
            put("paperHash", paperHash)
            put("hasPdf", pdfBytes != null)
            put("hasImage", imageBytes != null)
        }
        File(dir, "manifest.json").writeText(manifest.toString(), Charsets.UTF_8)

        return StagedExamPayload(
            stagingId = stagingId,
            examName = examName,
            examYear = examYear,
            paperShift = paperShift,
            source = source,
            inputType = inputType,
            rawText = rawText,
            answerKeyText = answerKeyText,
            pdfFilename = pdfFilename,
            pdfBytes = pdfBytes,
            imageBitmap = imageBitmap,
            paperHash = paperHash
        )
    }

    fun loadStagedPayload(stagingId: String): StagedExamPayload? {
        if (stagingId.isBlank()) return null
        val dir = File(rootDir, stagingId)
        val manifestFile = File(dir, "manifest.json")
        if (!manifestFile.exists()) return null

        return runCatching {
            val obj = JSONObject(manifestFile.readText(Charsets.UTF_8))
            val pdfFile = File(dir, "paper.pdf")
            val imgFile = File(dir, "paper_image.jpg")
            StagedExamPayload(
                stagingId = obj.optString("stagingId", stagingId),
                examName = obj.optString("examName"),
                examYear = obj.optString("examYear"),
                paperShift = obj.optString("paperShift"),
                source = obj.optString("source"),
                inputType = obj.optString("inputType", "TEXT"),
                rawText = obj.optString("rawText"),
                answerKeyText = obj.optString("answerKeyText"),
                pdfFilename = obj.optString("pdfFilename"),
                pdfBytes = if (pdfFile.exists()) pdfFile.readBytes() else null,
                imageBitmap = if (imgFile.exists()) BitmapFactory.decodeFile(imgFile.absolutePath) else null,
                paperHash = obj.optString("paperHash")
            )
        }.getOrNull()
    }

    private fun sha256Bytes(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }
}
