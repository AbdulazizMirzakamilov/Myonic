package com.myonic.app.core.share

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
import androidx.core.content.FileProvider
import com.myonic.app.R
import com.myonic.app.core.format.Formatters
import com.myonic.app.core.format.RussianPlural
import com.myonic.app.core.i18n.ExerciseLocalization
import com.myonic.app.core.i18n.LocaleHelper
import com.myonic.app.core.time.DateTimeUtils
import com.myonic.app.domain.model.PlanFactReport
import com.myonic.app.domain.model.WorkoutSessionFull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object WorkoutShareHelper {

    fun buildTextSummary(session: WorkoutSessionFull, report: PlanFactReport): String =
        buildTextSummaryInternal(null, session, report)

    fun buildTextSummary(context: Context, session: WorkoutSessionFull, report: PlanFactReport): String =
        buildTextSummaryInternal(LocaleHelper.localizedContext(context), session, report)

    private fun buildTextSummaryInternal(
        locCtx: Context?,
        session: WorkoutSessionFull,
        report: PlanFactReport,
    ): String = buildString {
        val locale = if (locCtx != null) LocaleHelper.currentLocale(locCtx) else LocaleHelper.currentLocale(null)
        val ru = LocaleHelper.isRussian(locale)
        val finished = session.finishedAtEpochMillis ?: System.currentTimeMillis()
        val durationMin = ((finished - session.startedAtEpochMillis) / 60_000L).coerceAtLeast(0L)
        val dateStr = DateTimeUtils.formatFullDateWeekday(
            DateTimeUtils.instantToLocalDate(session.startedAtEpochMillis),
            locale,
        )
        val prCount = report.exercises.sumOf { ex -> ex.sets.count { it.isPr } }
        val volumeStr = Formatters.volume(report.totalActualVolumeKg, locale)

        appendLine(session.title)
        appendLine("$dateStr • ${Formatters.durationHuman(durationMin, locale)}")
        append(
            locCtx?.getString(R.string.dom_share_text_volume, volumeStr)
                ?: if (ru) "Тоннаж: $volumeStr" else "Volume: $volumeStr"
        )
        append(" • ")
        append(
            locCtx?.getString(R.string.dom_share_text_sets, report.totalActualSets)
                ?: if (ru) "Подходы: ${report.totalActualSets}" else "Sets: ${report.totalActualSets}"
        )
        if (report.hasPlan) {
            append(" ")
            append(
                locCtx?.getString(R.string.dom_share_text_plan_pct, report.overallPercent)
                    ?: if (ru) "(${report.overallPercent}% по плану)" else "(${report.overallPercent}% of plan)"
            )
        }
        if (prCount > 0) {
            append(" • ")
            append(
                locCtx?.getString(R.string.dom_share_text_records, prCount)
                    ?: if (ru) "Рекорды: $prCount" else "Records: $prCount"
            )
        }
        appendLine()

        if (report.exercises.isNotEmpty()) {
            appendLine()
            report.exercises.forEach { ex ->
                val displayName = if (locCtx != null) {
                    ExerciseLocalization.displayName(locCtx, ex.exerciseName)
                } else {
                    ex.exerciseName
                }
                append("• $displayName")
                if (ex.sets.isNotEmpty()) {
                    val setsStr = ex.sets.joinToString(", ") { s ->
                        "${Formatters.numberCompact(s.weight, locale)}×${s.reps}" + if (s.isPr) " PR" else ""
                    }
                    append(": $setsStr")
                }
                appendLine()
            }
        }
        if (session.comment.isNotBlank()) {
            appendLine()
            appendLine(session.comment.trim())
        }
        appendLine()
        append(
            locCtx?.getString(R.string.dom_share_text_footer)
                ?: if (ru) "Записано в Myonic" else "Logged in Myonic"
        )
    }

    fun shareText(context: Context, session: WorkoutSessionFull, report: PlanFactReport) {
        val locCtx = LocaleHelper.localizedContext(context)
        val text = buildTextSummary(locCtx, session, report)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, session.title)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, locCtx.getString(R.string.dom_share_chooser_text)))
    }

    suspend fun shareImage(context: Context, session: WorkoutSessionFull, report: PlanFactReport) {
        val locCtx = LocaleHelper.localizedContext(context)
        val locale = LocaleHelper.currentLocale(locCtx)
        val pngFile = withContext(Dispatchers.IO) {
            renderCardPng(locCtx, session, report)
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            pngFile,
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "${session.title} • ${Formatters.volume(report.totalActualVolumeKg, locale)}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, locCtx.getString(R.string.dom_share_chooser_card)))
    }

    private fun renderCardPng(
        context: Context,
        session: WorkoutSessionFull,
        report: PlanFactReport,
    ): File {
        val w = 1080
        val h = 1350
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        try {
        val canvas = Canvas(bitmap)

        // Background gradient (Myonic brand petrol teal)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                Color.parseColor("#085458"),
                Color.parseColor("#011F24"),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

        // Soft decorative aqua glow top-right
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                w * 0.45f, 0f, w.toFloat(), h * 0.45f,
                Color.argb(42, 22, 199, 199),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawCircle(w * 0.88f, h * 0.14f, 440f, glowPaint)

        // Brand header (logo squircle + wordmark)
        val pad = 76f
        val logoRect = RectF(pad, 72f, pad + 88f, 160f)
        val logoBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0D6266")
        }
        canvas.drawRoundRect(logoRect, 22f, 22f, logoBg)
        drawMyonicMark(canvas, logoRect.left + 8f, logoRect.top + 8f, 72f)

        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 44f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("Myonic", logoRect.right + 24f, 128f, brandPaint)

        val locCtx = LocaleHelper.localizedContext(context)
        val locale = LocaleHelper.currentLocale(locCtx)
        val finished = session.finishedAtEpochMillis ?: System.currentTimeMillis()
        val durationMin = ((finished - session.startedAtEpochMillis) / 60_000L).coerceAtLeast(0L)
        val dateStr = DateTimeUtils.formatFullDateWeekday(
            DateTimeUtils.instantToLocalDate(session.startedAtEpochMillis),
            locale,
        )
        val prCount = report.exercises.sumOf { ex -> ex.sets.count { it.isPr } }

        // Title & meta
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 68f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val titleText = ellipsize(session.title, titlePaint, w - pad * 2)
        canvas.drawText(titleText, pad, 278f, titlePaint)

        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#B0D2D0")
            textSize = 32f
        }
        canvas.drawText(
            "$dateStr  •  ${Formatters.durationHuman(durationMin, locale)}" +
                if (report.hasPlan) "  •  ${locCtx.getString(R.string.dom_share_plan_pct, report.overallPercent)}" else "",
            pad,
            334f,
            subPaint,
        )

        // 3 Stat Tiles
        val tileTop = 386f
        val tileH = 170f
        val gap = 22f
        val tileW = (w - pad * 2 - gap * 2) / 3f
        val stats = listOf(
            Triple(locCtx.getString(R.string.dom_share_stat_volume), Formatters.volume(report.totalActualVolumeKg, locale), "#16C7C7"),
            Triple(locCtx.getString(R.string.dom_share_stat_sets), if (report.hasPlan) "${report.totalActualSets}/${report.totalPlannedSets}" else "${report.totalActualSets}", "#FFFFFF"),
            Triple(locCtx.getString(R.string.dom_share_stat_pr), "$prCount", if (prCount > 0) "#FFC24D" else "#FFFFFF"),
        )
        val tileBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(38, 255, 255, 255) }
        val tileBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = Color.argb(45, 123, 232, 232)
        }
        val kPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#9AC0BE")
            textSize = 23f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.08f
        }
        val vPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 48f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        stats.forEachIndexed { idx, (label, value, colorHex) ->
            val left = pad + idx * (tileW + gap)
            val rect = RectF(left, tileTop, left + tileW, tileTop + tileH)
            canvas.drawRoundRect(rect, 32f, 32f, tileBg)
            canvas.drawRoundRect(rect, 32f, 32f, tileBorder)
            canvas.drawText(label, left + 28f, tileTop + 58f, kPaint)
            vPaint.color = Color.parseColor(colorHex)
            canvas.drawText(ellipsize(value, vPaint, tileW - 44f), left + 28f, tileTop + 126f, vPaint)
        }

        // Exercises section
        val sectionTop = tileTop + tileH + 54f
        canvas.drawText(locCtx.getString(R.string.dom_share_exercises_header, report.exercises.size), pad, sectionTop, kPaint)

        val rowBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(26, 255, 255, 255) }
        val exNamePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 31f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val exMetaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#B5D2D0")
            textSize = 25f
        }
        val exRightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#7BE8E8")
            textSize = 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }

        val maxRows = 6
        var y = sectionTop + 28f
        val rowH = 92f
        val rowGap = 14f
        report.exercises.take(maxRows).forEach { ex ->
            val r = RectF(pad, y, w - pad, y + rowH)
            canvas.drawRoundRect(r, 24f, 24f, rowBg)
            val rightText = ex.sets.maxByOrNull { it.weight }?.let { best ->
                "${Formatters.numberCompact(best.weight, locale)}×${best.reps}" + if (ex.sets.any { it.isPr }) " ★" else ""
            } ?: "—"
            val rightW = exRightPaint.measureText(rightText) + 48f
            val displayName = ExerciseLocalization.displayName(locCtx, ex.exerciseName)
            canvas.drawText(
                ellipsize(displayName, exNamePaint, (w - pad * 2) - rightW - 36f),
                pad + 26f,
                y + 42f,
                exNamePaint,
            )
            val setsCountText = RussianPlural.sets(ex.actualSets, locale)
            val exVol = ex.sets.sumOf { it.weight * it.reps }
            val meta = if (exVol > 0) "$setsCountText  •  ${Formatters.volume(exVol, locale)}" else setsCountText
            canvas.drawText(meta, pad + 26f, y + 74f, exMetaPaint)
            canvas.drawText(rightText, w - pad - 26f, y + 56f, exRightPaint)
            y += rowH + rowGap
        }
        val hiddenCount = (report.exercises.size - maxRows).coerceAtLeast(0)
        if (hiddenCount > 0) {
            canvas.drawText(
                locCtx.getString(R.string.dom_share_more_exercises, RussianPlural.exercises(hiddenCount, locale)),
                pad + 8f,
                y + 28f,
                subPaint,
            )
        }

        // Footer
        val footerLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(40, 255, 255, 255)
            strokeWidth = 2f
        }
        canvas.drawLine(pad, h - 108f, w - pad, h - 108f, footerLine)
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#8DB2B0")
            textSize = 26f
        }
        canvas.drawText(locCtx.getString(R.string.dom_share_footer), pad, h - 56f, footerPaint)

        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        // Keep cache tidy by removing older workout share images
        exportsDir.listFiles()?.filter { it.name.startsWith("myonic_workout_") }?.forEach { it.delete() }
        val target = File(exportsDir, "myonic_workout_${session.id}.png")
        FileOutputStream(target).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        return target
        } finally {
            bitmap.recycle()
        }
    }

    private fun drawMyonicMark(canvas: Canvas, left: Float, top: Float, size: Float) {
        val scale = size / 450f
        val pWhite = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL }
        val pAqua = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0AFDFE"); style = Paint.Style.FILL }

        fun pt(x: Float, y: Float): Pair<Float, Float> = (left + x * scale) to (top + y * scale)

        fun buildPoly(vararg pts: Pair<Float, Float>): Path = Path().apply {
            moveTo(pts[0].first, pts[0].second)
            for (i in 1 until pts.size) lineTo(pts[i].first, pts[i].second)
            close()
        }

        canvas.drawPath(
            buildPoly(
                pt(105.09f, 123.27f), pt(165.82f, 123.27f), pt(232.36f, 197.82f),
                pt(300.73f, 123.27f), pt(350.55f, 123.27f), pt(350.55f, 166.18f),
                pt(232.36f, 278.18f), pt(157.45f, 197.82f), pt(156.73f, 238.91f),
                pt(105.09f, 288.00f),
            ),
            pWhite,
        )
        canvas.drawPath(
            buildPoly(
                pt(179.64f, 242.18f), pt(179.64f, 330.91f),
                pt(105.09f, 330.91f), pt(105.09f, 313.45f),
            ),
            pAqua,
        )
        canvas.drawPath(
            buildPoly(
                pt(350.55f, 191.27f), pt(350.55f, 330.91f), pt(300.00f, 330.91f),
                pt(300.00f, 267.27f), pt(232.36f, 330.91f), pt(201.45f, 330.91f),
            ),
            pAqua,
        )
    }

    private fun ellipsize(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
            end--
        }
        return text.substring(0, end).trimEnd() + "…"
    }
}
