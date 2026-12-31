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
        val ratio = 232f / 105f
        val height = minOf(h, w / ratio)
        val width = height * ratio
        val stacked = h - height >= 36
        if (stacked || w - width > 65) {
            c.drawRoundRect(0f, 0f, w, h, radius, radius, Paint().apply { color = art.color })
            paint.textSize = minOf(18f, w * .085f)
            val space = if (stacked) w - 16 else w - width - 14
            val text = TextUtils.ellipsize(day, paint, space, TextUtils.TruncateAt.END).toString()
            c.drawText(text, (if (stacked) w else w + width) / 2 - paint.measureText(text) / 2,
                (if (stacked) h + height else h) / 2 + paint.textSize / 3, paint)
        }
        val left = if (w - width > 65) 0 else ((w - width) / 2).toInt()
        val top = if (stacked) 0 else ((h - height) / 2).toInt()
        getDrawable(art.homeArtwork())?.apply {
            setBounds(left, top, left + width.toInt(), top + height.toInt())
            draw(c)
        }
        return bitmap to art.title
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
