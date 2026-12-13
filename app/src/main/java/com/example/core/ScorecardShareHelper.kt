package com.example.core

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

object ScorecardShareHelper {
    fun generateAndShareScorecard(
        context: Context,
        subjectTitle: String,
        topicHi: String,
        netScore: Double,
        maxScore: Double,
        correct: Int,
        incorrect: Int,
        skipped: Int,
        accuracyPct: Int
    ) {
        try {
            val bitmap = Bitmap.createBitmap(1080, 1350, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)

            val bgPaint = Paint().apply { color = android.graphics.Color.parseColor("#111418") }
            canvas.drawRect(0f, 0f, 1080f, 1350f, bgPaint)

            val headerPaint = Paint().apply { color = android.graphics.Color.parseColor("#1C1F24") }
            canvas.drawRoundRect(60f, 60f, 1020f, 260f, 24f, 24f, headerPaint)

            val textPaint = Paint().apply {
                color = android.graphics.Color.WHITE
                textSize = 44f
                isAntiAlias = true
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            canvas.drawText("VIJETA • राजस्थान GK स्कोरकार्ड", 100f, 140f, textPaint)

            val subPaint = Paint().apply {
                color = android.graphics.Color.parseColor("#94A3B8")
                textSize = 30f
                isAntiAlias = true
            }
            canvas.drawText("$subjectTitle — $topicHi", 100f, 200f, subPaint)

            val cardPaint = Paint().apply {
                color = android.graphics.Color.parseColor("#1E293B")
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(60f, 320f, 1020f, 760f, 28f, 28f, cardPaint)

            val netScoreLabel = Paint().apply {
                color = android.graphics.Color.parseColor("#94A3B8")
                textSize = 36f
                isAntiAlias = true
            }
            canvas.drawText("कुल प्राप्तांक (RPSC Net Score)", 110f, 400f, netScoreLabel)

            val scoreValPaint = Paint().apply {
                color = android.graphics.Color.parseColor("#38BDF8")
                textSize = 80f
                isAntiAlias = true
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            canvas.drawText(String.format("%.2f / %.2f", netScore, maxScore), 110f, 510f, scoreValPaint)

            val statLabelPaint = Paint().apply {
                color = android.graphics.Color.parseColor("#CBD5E1")
                textSize = 32f
                isAntiAlias = true
            }
            canvas.drawText("सही: $correct", 110f, 630f, statLabelPaint)
            canvas.drawText("गलत: $incorrect", 430f, 630f, statLabelPaint)
            canvas.drawText("छोड़े: $skipped", 750f, 630f, statLabelPaint)

            canvas.drawText("सटीकता: $accuracyPct%", 110f, 700f, statLabelPaint)

            val footerPaint = Paint().apply {
                color = android.graphics.Color.parseColor("#64748B")
                textSize = 26f
                isAntiAlias = true
            }
            canvas.drawText("RPSC RAS & RSSB CET Patwar REET Preparation App", 100f, 1220f, footerPaint)

            val dir = File(context.filesDir, "shared_scorecards")
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, "scorecard_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )

            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, "मेरा VIJETA राजस्थान GK मॉक टेस्ट स्कोरकार्ड: प्राप्तांक %.2f / %.2f (सटीकता $accuracyPct%)".format(netScore, maxScore))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            val chooser = Intent.createChooser(intent, "स्कोरकार्ड शेयर करें").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
