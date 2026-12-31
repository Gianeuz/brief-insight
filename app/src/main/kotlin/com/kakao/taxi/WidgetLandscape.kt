// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import android.Manifest
import android.content.Context
import android.graphics.*
import android.text.TextPaint
import android.text.TextUtils
import com.kakao.taxi.service.BriefArt
import com.kakao.taxi.data.repository.widgetForecastAllowed

internal data class WidgetSky(val code: Int? = null, val report: String = "", val sun: String = "")

internal fun Context.widgetSky(options: SlideOptions): WidgetSky {
    val prefs = getSharedPreferences("brief", 0)
    if (SlideKind.Weather !in options.cards || !widgetForecastAllowed() ||
        System.currentTimeMillis() - prefs.getLong("forecastTime", 0L) !in 0L..5_400_000L) return WidgetSky()
    return WidgetSky(prefs.getInt("skyCode", 0), prefs.getString("weather", "").orEmpty(),
        prefs.getString("sun", "").orEmpty())
}

internal fun Context.widgetScene(art: BriefArt, options: SlideOptions, data: WidgetSky): Landscape {
    val sky = skyFor(data.code)
    return Landscape(art, sky, horizon(art, sky, options.adaptive))
}

internal fun Context.homeImage(art: BriefArt, options: SlideOptions, data: WidgetSky, expanded: Boolean) =
    widgetArtwork(art, options, data, if (expanded) WidgetSize(272, 112) else WidgetSize(164, 74), "Auto").first

internal fun Context.widgetArtwork(
    art: BriefArt, options: SlideOptions, data: WidgetSky, size: WidgetSize, mode: String
): Pair<Bitmap, String> {
    val w = size.width.toFloat()
    val h = size.height.toFloat()
    val metrics = resources.displayMetrics
    val scale = size.renderScale(metrics.density, metrics.widgetPixels())
    val bitmap = Bitmap.createBitmap((w * scale).toInt(), (h * scale).toInt(), Bitmap.Config.ARGB_8888)
    val c = Canvas(bitmap)
    c.scale(scale, scale)
    val original = mode == "Original"
    val date = java.time.LocalDate.now()
    val day = date.format(java.time.format.DateTimeFormatter.ofPattern("EEE, MMM d"))
    val prefs = getSharedPreferences("brief", 0)
    val weather = data.report
    val extra = if (weather.isNotBlank()) prefs.getString("details", "").orEmpty() else ""
    val lines = when {
        mode == "Tasks" -> {
            val tasks = routinePrefs.items(Insight.Tasks)
            listOf("My tasks", tasks.dueReminder(date) ?: "Nothing due today",
                "${tasks.count { it.progress == 0 }} open · ${tasks.count { it.progress > 0 }} done", day)
        }
        mode == "Weather" -> listOf(weather.ifBlank { "Weather" },
            if (weather.isBlank()) "Open for forecast" else data.sun, extra, day)
        mode == "Overview" -> buildList {
            add(day)
            val battery = getSystemService(android.os.BatteryManager::class.java)
                .getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)
            if (battery in 0..100 && SlideKind.Battery in options.cards) add("Battery · $battery%")
            if (SlideKind.Steps in options.cards && allowed(Manifest.permission.ACTIVITY_RECOGNITION) &&
                prefs.getString("stepDay", "") == date.toString()) add("%,d steps".format(prefs.getLong("steps", 0)))
            add(weather)
            add(data.sun)
            add(art.title)
        }
        size.expanded(mode) -> listOf(art.title, weather.ifBlank { day }, data.sun.ifBlank { "Open daily brief" }, extra)
        else -> listOf("Now Brief", weather.substringBefore(" · ").ifBlank { art.title })
    }.filter { it.isNotBlank() }.distinct()
    val radius = minOf(30f, h * .31f, w * .22f)
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        setShadowLayer(2f, 0f, 1f, 0xaa0b1c32.toInt())
    }
    if (original) {
        // Exact Samsung One UI 7 Home screen Now Brief pill (00:31):
        // Full pastel horizontal capsule with centered clock time over greeting ("08:45 AM / Good morning")
        val pillRadius = minOf(w, h) / 2f
        val gradientColors = when (art) {
            BriefArt.MORNING -> intArrayOf(0xFFA2CEFF.toInt(), 0xFFC0E5FF.toInt(), 0xFFD4FBF2.toInt())
            BriefArt.AFTERNOON -> intArrayOf(0xFFC8F3DA.toInt(), 0xFFE6F3CE.toInt(), 0xFFFCE6BC.toInt())
            BriefArt.EVENING -> intArrayOf(0xFFC8BFFF.toInt(), 0xFFE5C5F6.toInt(), 0xFFFBD6D0.toInt())
            BriefArt.NIGHT -> intArrayOf(0xFFA7BEFF.toInt(), 0xFFC1BFFF.toInt(), 0xFFDFD0FF.toInt())
        }
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, w, h * 0.25f, gradientColors, floatArrayOf(0f, 0.52f, 1f), Shader.TileMode.CLAMP)
        }
        c.drawRoundRect(RectF(0f, 0f, w, h), pillRadius, pillRadius, bgPaint)
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.2f
            color = 0x88FFFFFF.toInt()
        }
        c.drawRoundRect(RectF(0.6f, 0.6f, w - 0.6f, h - 0.6f), pillRadius, pillRadius, borderPaint)

        val clockText = java.text.SimpleDateFormat("hh:mm a", java.util.Locale.getDefault()).format(java.util.Date())
        val greetingLabel = when (art) {
            BriefArt.MORNING -> "Good morning"
            BriefArt.AFTERNOON -> "Good afternoon"
            BriefArt.EVENING -> "Good evening"
            BriefArt.NIGHT -> "Good night"
        }
        val timePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF28313D.toInt()
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, 500, false)
            textSize = minOf(h * 0.165f, w * 0.085f, 16f)
        }
        val greetPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF0E1218.toInt()
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, 700, false)
            textSize = minOf(h * 0.24f, w * 0.12f, 22f)
        }
        val maxTextW = w * 0.82f
        if (greetPaint.measureText(greetingLabel) > maxTextW) {
            greetPaint.textSize = maxOf(11f, greetPaint.textSize * maxTextW / greetPaint.measureText(greetingLabel))
        }
        val safeGreeting = TextUtils.ellipsize(greetingLabel, greetPaint, maxTextW, TextUtils.TruncateAt.END).toString()
        val timeY = h * 0.37f - (timePaint.ascent() + timePaint.descent()) / 2f
        val greetY = h * 0.64f - (greetPaint.ascent() + greetPaint.descent()) / 2f
        c.drawText(clockText, w / 2f, timeY, timePaint)
        c.drawText(safeGreeting, w / 2f, greetY, greetPaint)
        return bitmap to "$clockText, $greetingLabel"
    }
    c.clipPath(Path().apply { addRoundRect(0f, 0f, w, h, radius, radius, Path.Direction.CW) })
    widgetScene(art, options, data).draw(c, w, h, 0f)
    val rows = lines.take(when {
        h < 50 -> 1
        h < 92 -> 2
        size.roomy -> 5
        else -> 3
    })
    val gap = minOf(h / (rows.size + .65f), w * .157f, 43f)
    val inset = minOf(w * .08f, h * .21f, 24f)
    rows.forEachIndexed { index, line ->
        val main = index == 0
        val limit = if (main && w >= 200) w * .68f else w - inset * 2
        paint.typeface = Typeface.create(Typeface.DEFAULT, if (main) 650 else 500, false)
        paint.textSize = minOf(gap * (if (main) .73f else .57f), if (main) 30f else 22f)
        if (paint.measureText(line) > limit)
            paint.textSize = maxOf(11f, paint.textSize * limit / paint.measureText(line))
        val text = TextUtils.ellipsize(line, paint, limit, TextUtils.TruncateAt.END).toString()
        val y = h / 2 + (index - (rows.size - 1) * .5f) * gap - (paint.ascent() + paint.descent()) / 2
        c.drawText(text, inset, y, paint)
    }
    return bitmap to rows.joinToString(", ")
}
