package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import com.example.domain.AppThemePalette
import com.example.domain.ElapsedStreakTime
import android.app.Activity
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ReportSharePayload(
    val periodTitle: String,
    val currentStreakText: String,
    val bestStreakText: String,
    val totalResets: Int,
    val completedGoals: Int,
    val journalCount: Int,
    val achievementsUnlocked: String,
    val todayScore: Int,
    val averageScore: Int,
    val dailyTrendScores: List<Int>
)

object ShareProgressHelper {

    suspend fun shareProgressImage(
        context: Context,
        elapsed: ElapsedStreakTime,
        levelName: String,
        badgeLabel: String,
        quote: String,
        goalDays: Int,
        theme: AppThemePalette
    ): Result<Unit> = runCatching {
        val chooser = withContext(Dispatchers.IO) {
            val bitmap = renderProgressBitmap(
                elapsed = elapsed,
                levelName = levelName,
                badgeLabel = badgeLabel,
                quote = quote,
                goalDays = goalDays,
                theme = theme
            )

            val sharedDir = File(context.cacheDir, "shared").apply { mkdirs() }
            val file = File(sharedDir, "iron_will_streak.png")
            try {
                FileOutputStream(file).use { out ->
                    check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                        "Failed to encode progress image."
                    }
                }
            } finally {
                bitmap.recycle()
            }

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )

            val shareText = buildString {
                append("Iron Will – No Relapse\n")
                append("Current Streak: ${elapsed.days} days (${elapsed.hours}h ${elapsed.minutes}m)\n")
                append("Discipline Level: $levelName • $badgeLabel\n")
                append("\"$quote\"")
            }

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, shareText)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            Intent.createChooser(shareIntent, "Share Your Iron Will Progress").apply {
                if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        withContext(Dispatchers.Main) {
            context.startActivity(chooser)
        }
    }

    suspend fun shareReportImage(
        context: Context,
        payload: ReportSharePayload,
        theme: AppThemePalette
    ): Result<Unit> = runCatching {
        val chooser = withContext(Dispatchers.IO) {
            val bitmap = renderReportBitmap(payload, theme)
            val sharedDir = File(context.cacheDir, "shared").apply { mkdirs() }
            val file = File(sharedDir, "iron_will_report.png")
            try {
                FileOutputStream(file).use { out ->
                    check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                        "Failed to encode report image."
                    }
                }
            } finally {
                bitmap.recycle()
            }

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )

            val shareText = buildString {
                append("Iron Will – ${payload.periodTitle}\n")
                append("Current Streak: ${payload.currentStreakText} | Best: ${payload.bestStreakText}\n")
                append("Today's Discipline Score: ${payload.todayScore}/100 (Avg: ${payload.averageScore}/100)")
            }

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, shareText)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            Intent.createChooser(shareIntent, "Share ${payload.periodTitle}").apply {
                if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        withContext(Dispatchers.Main) {
            context.startActivity(chooser)
        }
    }

    private fun drawMountainBackdrop(canvas: Canvas, width: Int, height: Int, theme: AppThemePalette) {
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, height.toFloat(),
                intArrayOf(theme.skyTop.toArgb(), theme.skyMid.toArgb(), theme.skyBottom.toArgb()),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(120, 255, 255, 255) }
        val starCoords = listOf(
            140f to 160f, 320f to 110f, 540f to 190f, 780f to 120f, 930f to 220f,
            210f to 310f, 860f to 360f, 110f to 470f, 970f to 490f
        )
        starCoords.forEachIndexed { idx, (sx, sy) ->
            canvas.drawCircle(sx, sy, if (idx % 2 == 0) 3.5f else 2f, starPaint)
        }

        val mountainBack = Path().apply {
            moveTo(0f, height * 0.78f)
            lineTo(width * 0.22f, height * 0.62f)
            lineTo(width * 0.45f, height * 0.72f)
            lineTo(width * 0.72f, height * 0.58f)
            lineTo(width.toFloat(), height * 0.73f)
            lineTo(width.toFloat(), height.toFloat())
            lineTo(0f, height.toFloat())
            close()
        }
        canvas.drawPath(mountainBack, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(90, 8, 10, 28) })

        val mountainFront = Path().apply {
            moveTo(0f, height * 0.85f)
            lineTo(width * 0.30f, height * 0.71f)
            lineTo(width * 0.56f, height * 0.81f)
            lineTo(width * 0.84f, height * 0.68f)
            lineTo(width.toFloat(), height * 0.82f)
            lineTo(width.toFloat(), height.toFloat())
            lineTo(0f, height.toFloat())
            close()
        }
        canvas.drawPath(mountainFront, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(165, 6, 8, 22) })
    }

    private fun renderProgressBitmap(
        elapsed: ElapsedStreakTime,
        levelName: String,
        badgeLabel: String,
        quote: String,
        goalDays: Int,
        theme: AppThemePalette
    ): Bitmap {
        val width = 1080
        val height = 1350
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        drawMountainBackdrop(canvas, width, height, theme)

        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(200, 255, 255, 255)
            textSize = 34f
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.16f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText("IRON WILL • NO RELAPSE", width / 2f, 110f, brandPaint)

        // Wrapped multi-line quote using StaticLayout
        val quotePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 42f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val quoteLayout = StaticLayout.Builder
            .obtain(quote, 0, quote.length, quotePaint, width - 140)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setMaxLines(2)
            .build()
        canvas.save()
        canvas.translate(70f, 148f)
        quoteLayout.draw(canvas)
        canvas.restore()

        val pillRect = RectF(width / 2f - 230f, 270f, width / 2f + 230f, 344f)
        canvas.drawRoundRect(
            pillRect,
            37f,
            37f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(70, 255, 255, 255) }
        )

        val levelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.secondaryAccent.toArgb()
            textSize = 30f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText("$levelName  •  $badgeLabel", width / 2f, 318f, levelPaint)

        val cx = width / 2f
        val cy = 685f
        val radius = 250f
        canvas.drawCircle(
            cx,
            cy,
            radius,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 24f
                color = Color.argb(55, 255, 255, 255)
            }
        )

        val progress = (elapsed.totalMillis.toFloat() / (goalDays.coerceAtLeast(1) * 86_400_000f))
            .coerceIn(0.03f, 1f)
        val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 24f
            strokeCap = Paint.Cap.ROUND
            color = theme.primaryAccent.toArgb()
        }
        canvas.drawArc(
            RectF(cx - radius, cy - radius, cx + radius, cy + radius),
            -90f,
            360f * progress,
            false,
            arcPaint
        )

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(190, 255, 255, 255)
            textSize = 34f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("It has been", cx, cy - 88f, labelPaint)

        val daysPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 112f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val dayWord = if (elapsed.days == 1L) "day" else "days"
        canvas.drawText("${elapsed.days} $dayWord", cx, cy + 25f, daysPaint)

        val subTimePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(230, 255, 255, 255)
            textSize = 38f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.MONOSPACE
        }
        canvas.drawText(
            String.format(Locale.getDefault(), "%02d  |  %02d  |  %02d", elapsed.hours, elapsed.minutes, elapsed.seconds),
            cx,
            cy + 100f,
            subTimePaint
        )

        val unitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(150, 255, 255, 255)
            textSize = 24f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("HRS      MIN      SEC", cx, cy + 138f, unitPaint)

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(220, 255, 255, 255)
            textSize = 32f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val pct = ((elapsed.totalMillis.toDouble() / (goalDays.coerceAtLeast(1) * 86_400_000.0)) * 100.0)
            .coerceIn(0.0, 100.0)
        canvas.drawText(
            String.format(Locale.getDefault(), "Target Goal: %d Days (%.0f%% Complete)", goalDays, pct),
            cx,
            1165f,
            footerPaint
        )

        return bitmap
    }

    private fun renderReportBitmap(
        payload: ReportSharePayload,
        theme: AppThemePalette
    ): Bitmap {
        val width = 1080
        val height = 1440
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        drawMountainBackdrop(canvas, width, height, theme)

        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.secondaryAccent.toArgb()
            textSize = 30f
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.16f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText("IRON WILL • NO RELAPSE", width / 2f, 100f, brandPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 54f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText(payload.periodTitle, width / 2f, 175f, titlePaint)

        // Hero Score Card
        val scoreCard = RectF(72f, 225f, width - 72f, 435f)
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(170, 22, 16, 44) }
        val cardStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = Color.argb(45, 255, 255, 255)
        }
        canvas.drawRoundRect(scoreCard, 34f, 34f, cardPaint)
        canvas.drawRoundRect(scoreCard, 34f, 34f, cardStroke)

        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(190, 255, 255, 255)
            textSize = 28f
            textAlign = Paint.Align.LEFT
        }
        canvas.drawText("Today's Discipline Score", 116f, 295f, subPaint)

        val bigScorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.primaryAccent.toArgb()
            textSize = 86f
            textAlign = Paint.Align.LEFT
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText("${payload.todayScore} / 100", 116f, 392f, bigScorePaint)

        val avgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.secondaryAccent.toArgb()
            textSize = 32f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText("Period Avg: ${payload.averageScore}/100", width - 116f, 368f, avgPaint)

        // Stat Grid (3 rows x 2 cols)
        val stats = listOf(
            "Current Streak" to payload.currentStreakText,
            "Best Streak" to payload.bestStreakText,
            "Completed Goals" to "${payload.completedGoals}",
            "Journal Entries" to "${payload.journalCount}",
            "Achievements" to payload.achievementsUnlocked,
            "Total Resets" to "${payload.totalResets}"
        )
        val colWidth = (width - 144f - 24f) / 2f
        val rowHeight = 148f
        val startY = 470f

        val statLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(180, 220, 218, 240)
            textSize = 26f
        }
        val statValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 44f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

        stats.forEachIndexed { idx, (label, value) ->
            val col = idx % 2
            val row = idx / 2
            val left = 72f + col * (colWidth + 24f)
            val top = startY + row * (rowHeight + 22f)
            val rect = RectF(left, top, left + colWidth, top + rowHeight)
            canvas.drawRoundRect(rect, 28f, 28f, cardPaint)
            canvas.drawRoundRect(rect, 28f, 28f, cardStroke)
            canvas.drawText(label, left + 28f, top + 52f, statLabelPaint)
            canvas.drawText(value, left + 28f, top + 112f, statValuePaint)
        }

        // Trend Bar Chart Card
        val chartTop = 1000f
        val chartRect = RectF(72f, chartTop, width - 72f, 1345f)
        canvas.drawRoundRect(chartRect, 34f, 34f, cardPaint)
        canvas.drawRoundRect(chartRect, 34f, 34f, cardStroke)
        canvas.drawText("Discipline Score Trend", 116f, chartTop + 56f, subPaint)

        val bars = payload.dailyTrendScores.ifEmpty { listOf(payload.todayScore) }
        val chartLeft = 116f
        val chartRight = width - 116f
        val chartBottom = 1300f
        val chartMaxHeight = 185f
        val count = max(1, bars.size)
        val slotWidth = (chartRight - chartLeft) / count.toFloat()
        val barWidth = (slotWidth * 0.58f).coerceIn(10f, 52f)

        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(32, 255, 255, 255) }
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.primaryAccent.toArgb() }

        bars.forEachIndexed { idx, score ->
            val cx = chartLeft + slotWidth * (idx + 0.5f)
            val halfW = barWidth / 2f
            canvas.drawRoundRect(
                RectF(cx - halfW, chartBottom - chartMaxHeight, cx + halfW, chartBottom),
                10f,
                10f,
                trackPaint
            )
            val barH = (score.coerceIn(0, 100) / 100f) * chartMaxHeight
            if (barH > 2f) {
                canvas.drawRoundRect(
                    RectF(cx - halfW, chartBottom - barH, cx + halfW, chartBottom),
                    10f,
                    10f,
                    barPaint
                )
            }
        }

        return bitmap
    }
}
