// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import android.Manifest
import android.content.Context
import android.graphics.*
import android.text.TextPaint
import android.text.TextUtils
import com.kakao.taxi.service.BriefArt
import com.kakao.taxi.data.repository.widgetForecastAllowed

internal data class WidgetSky(val code: Int? = null, val report: String = "", val sun: String = "", val event: List<String>? = null)

// On a software bitmap, clipPath can leave stair-stepped edges. Clear the outside
// once after compositing so all layers share a single antialiased silhouette.
internal fun Canvas.clearOutsideWidget(w: Float, h: Float, radius: Float, inset: Float = 0f) {
    val outside = Path().apply {
        addRoundRect(inset, inset, w - inset, h - inset, radius, radius, Path.Direction.CW)
        fillType = Path.FillType.INVERSE_WINDING
    }
    drawPath(outside, Paint(Paint.ANTI_ALIAS_FLAG).apply { blendMode = BlendMode.CLEAR })
}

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

internal fun BriefArt.greetingLabel() = when (this) {
    BriefArt.MORNING -> "Good morning"
    BriefArt.AFTERNOON -> "Good afternoon"
    BriefArt.EVENING -> "Good evening"
    BriefArt.NIGHT -> "Good night"
}

internal fun BriefArt.sampleClock() = when (this) {
    BriefArt.MORNING -> "8:45 AM"
    BriefArt.AFTERNOON -> "1:15 PM"
    BriefArt.EVENING -> "7:30 PM"
    BriefArt.NIGHT -> "10:45 PM"
}

@androidx.annotation.DrawableRes
internal fun BriefArt.greetingPillBackground() = when (this) {
    BriefArt.MORNING -> R.drawable.brief_pill_morning
    BriefArt.AFTERNOON -> R.drawable.brief_pill_afternoon
    BriefArt.EVENING -> R.drawable.brief_pill_evening
    BriefArt.NIGHT -> R.drawable.brief_pill_night
}

internal fun Context.widgetArtwork(
    art: BriefArt,
    options: SlideOptions,
    data: WidgetSky,
    size: WidgetSize,
    mode: String,
    clockOverride: String? = null
): Pair<Bitmap, String> {
    val metrics = resources.displayMetrics
    val scale = size.renderScale(metrics.density, metrics.widgetPixels())
    val (bitmap, canvas) = size.rasterCanvas(scale)
    return bitmap to drawWidgetArtwork(canvas, art, options, data, size, mode, clockOverride)
}

internal fun Context.drawWidgetArtwork(
    c: Canvas, art: BriefArt, options: SlideOptions, data: WidgetSky, size: WidgetSize,
    mode: String, clockOverride: String? = null
): String {
    val w = size.width.toFloat()
    val h = size.height.toFloat()
    val original = mode == HomeChoice.ORIGINAL
    val classic = mode == HomeChoice.CLASSIC
    val date = java.time.LocalDate.now()
    val day = date.format(java.time.format.DateTimeFormatter.ofPattern("EEE, MMM d"))
    val prefs = getSharedPreferences("brief", 0)
    val weather = data.report
    val extra = if (weather.isNotBlank()) prefs.getString("details", "").orEmpty() else ""
    val lines = when {
        mode == "Next event" -> data.event ?: listOf("Next event","Calendar",day)
        mode == "Tasks" -> {
            val tasks = routinePrefs.items(Insight.Tasks)
            listOf("My tasks", tasks.dueReminder(date) ?: "Nothing due today",
                "${tasks.count { it.progress == 0 }} open · ${tasks.count { it.progress > 0 }} done", day)
        }
        mode == "Weather" -> listOf(weather.ifBlank { "Weather" }.let { if (data.code == null) it else "${weatherSymbol(data.code)} $it" },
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
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        color = Color.WHITE
        setShadowLayer(2f, 0f, 1f, 0xaa0b1c32.toInt())
    }
    if (classic) {
        // Classic Now Brief pill with time-synced circular icon & gradient artwork
        val ratio = 232f / 105f
        val height = minOf(h, w / ratio)
        val width = height * ratio
        val stacked = h - height >= 36
        if (stacked || w - width > 65) {
            c.drawRoundRect(0f, 0f, w, h, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = art.color; alpha = backgroundAlpha })
            paint.textSize = minOf(18f, w * .085f)
            val space = if (stacked) w - 16 else w - width - 14
            val text = TextUtils.ellipsize(day, paint, space, TextUtils.TruncateAt.END).toString()
            c.drawText(text, (if (stacked) w else w + width) / 2 - paint.measureText(text) / 2,
                (if (stacked) h + height else h) / 2 + paint.textSize / 3, paint)
        }
        val left = if (w - width > 65) 0f else (w - width) / 2
        val top = if (stacked) 0f else (h - height) / 2
        if (BriefControls.number("gradient",0) != 0 || backgroundAlpha < 255) {
            c.translate(left,top)
            c.scale(width/232f,height/105f)
            art.paintPill(c,232f,105f)
            getDrawable(art.badge)?.apply { setBounds(14,21,77,84); draw(c) }
            paint.color = Color.BLACK
            paint.textSize = 22f
            paint.typeface = Typeface.DEFAULT_BOLD
            c.drawText("Now brief",90f,60f,paint)
            return art.title
        }
        getDrawable(art.homeArtwork())?.apply {
            // Keep the vector's original viewport and preserve sub-dp placement.
            c.translate(left, top)
            c.scale(width / 232f, height / 105f)
            setBounds(0, 0, 232, 105)
            draw(c)
        }
        return art.title
    }
    if (original) {
        // Exact Samsung One UI 7 Home screen Now Brief pill (00:31):
        // Full pastel horizontal capsule with centered clock time over greeting ("08:45 AM / Good morning")
        art.paintPill(c,w,h)
        val clockText = clockOverride
            ?: java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault()).format(java.util.Date())
        val greetingLabel = art.greetingLabel()
        val timePaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            color = 0xFF28313D.toInt()
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, 500, false)
            textSize = minOf(h * 0.165f, w * 0.085f, 16f)
        }
        val greetPaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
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
        return "$clockText, $greetingLabel"
    }
    if (c.isHardwareAccelerated) {
        c.clipPath(Path().apply { addRoundRect(0f, 0f, w, h, radius, radius, Path.Direction.CW) })
    }
    val layer = c.saveLayerAlpha(0f,0f,w,h,backgroundAlpha)
    if (BriefControls.number("gradient",0) == 0) widgetScene(art, options, data).draw(c, w, h, 0f)
    else {
        art.paintPill(c,w,h,radius,255)
        c.drawColor(0x70000000)
    }
    c.restoreToCount(layer)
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
    if (!c.isHardwareAccelerated) c.clearOutsideWidget(w, h, radius)
    return rows.joinToString(", ")
}

private val backgroundAlpha get() = BriefControls.number("widgetOpacity",100)*255/100

internal fun BriefArt.backgroundBitmap(size: WidgetSize): Bitmap {
    val (bitmap,canvas) = size.rasterCanvas(1f)
    paintPill(canvas,size.width.toFloat(),size.height.toFloat())
    return bitmap
}

private fun BriefArt.paintPill(c: Canvas,w: Float,h: Float,radius: Float = minOf(w,h)/2,opacity: Int = backgroundAlpha) {
        val gradientColors = when (BriefControls.number("gradient",0)) {
            1 -> intArrayOf(0xff95cfff.toInt(),0xff99e4fa.toInt(),0xffa6fae1.toInt())
            2 -> intArrayOf(0xffc4b6ff.toInt(),0xffe1caff.toInt(),0xffffcbe2.toInt())
            3 -> intArrayOf(0xffffc1ad.toInt(),0xffffddbb.toInt(),0xffffedab.toInt())
            else -> when (this) {
            BriefArt.MORNING -> intArrayOf(0xFFA2CEFF.toInt(), 0xFFC0E5FF.toInt(), 0xFFD4FBF2.toInt())
            BriefArt.AFTERNOON -> intArrayOf(0xFFC8F3DA.toInt(), 0xFFE6F3CE.toInt(), 0xFFFCE6BC.toInt())
            BriefArt.EVENING -> intArrayOf(0xFFC8BFFF.toInt(), 0xFFE5C5F6.toInt(), 0xFFFBD6D0.toInt())
            BriefArt.NIGHT -> intArrayOf(0xFFA7BEFF.toInt(), 0xFFC1BFFF.toInt(), 0xFFDFD0FF.toInt())
        }
    }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
        shader = LinearGradient(0f,0f,w,h*.25f,gradientColors,null,Shader.TileMode.CLAMP)
        alpha = opacity
    }
    c.drawRoundRect(0f,0f,w,h,radius,radius,paint)
}

internal fun weatherSymbol(code: Int) = when(code) {
    0 -> "☀️"
    1,2 -> "🌤️"
    45,48 -> "🌫️"
    in 51..67, in 80..82 -> "🌧️"
    in 71..77,85,86 -> "❄️"
    in 95..99 -> "⛈️"
    else -> "☁️"
}

internal fun Context.nextEventLines(): List<String> {
    if (!allowed(Manifest.permission.READ_CALENDAR)) return listOf("Next event","Allow calendar access")
    val now = System.currentTimeMillis()
    val today = java.time.LocalDate.now()
    return runCatching {
        for (date in listOf(today,today.plusDays(1))) {
            val event = readTodayEvents(date).firstOrNull { it.time != null && it.begin > now } ?: continue
            val prefix = if (date == today) "Today" else "Tomorrow"
            return listOf("$prefix · ${event.time}",event.title,event.place)
        }
        listOf("Next event","Nothing scheduled today or tomorrow")
    }.getOrDefault(listOf("Next event","Calendar unavailable"))
}

internal fun Context.pauseHomeRotation(): Boolean {
    if (BriefControls.saver) return true
    if (!BriefControls.flag("batteryRotation",true)) return false
    val battery = getSystemService(android.os.BatteryManager::class.java)
    return getSystemService(android.os.PowerManager::class.java).isPowerSaveMode ||
        (!battery.isCharging && battery.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY) in 0..20)
}
