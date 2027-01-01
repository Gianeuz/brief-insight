// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import android.content.Context
import android.graphics.*
import android.text.TextPaint
import android.text.TextUtils
import com.kakao.taxi.service.BriefArt

internal enum class SlideKind(val label: String, val enabled: Boolean = false) {
    Greeting("Time of day greeting", true), Highlight("Smart highlight", true),
    Weather("Local weather", true),
    Battery("Battery and charging", true), Alert("Rain and storm outlook", true),
    Events("Calendar titles"),
    Steps("Daily step progress"), Alarm("Next alarm")
}

internal data class SlideOptions(
    val name: String = "",
    val opacity: Int = 100,
    val adaptive: Boolean = false,
    val order: List<SlideKind> = SlideKind.entries,
    val seconds: Map<SlideKind, Int> = emptyMap(),
    val motion: Boolean = true,
    val smart: Boolean = true,
    val lockHeight: Int = NOW_BAR_HEIGHT,
    val cards: Set<SlideKind> = SlideKind.entries.filter { it.enabled }.toSet()
) {
    fun duration(kind: SlideKind) = seconds[kind] ?: 5

    fun move(kind: SlideKind, by: Int): SlideOptions {
        val active = order.filter { it in cards }
        val other = active.getOrNull(active.indexOf(kind) + by) ?: return this
        return copy(order = order.map { when (it) { kind -> other; other -> kind; else -> it } })
    }

    fun save(context: Context) {
        val edit = context.getSharedPreferences("brief", 0).edit()
        edit.putInt("lockHeight", lockHeight)
        edit.putBoolean("smartRotation", smart)
        edit.putString("nickname", name.trim()).remove("style")
            .putInt("opacity", opacity).putBoolean("adaptive", adaptive)
            .putString("slideOrder", order.joinToString(",") { it.name })
            .putBoolean("animate_icon", motion)
        SlideKind.entries.forEach { edit.putInt("duration_${it.name}", duration(it)) }
        SlideKind.entries.forEach { edit.putBoolean("card_${it.name}", it in cards) }
        edit.apply()
        BriefWidget.refresh(context)
        BriefHomeWidget.refresh(context)
    }

    companion object {
        val durations = listOf(5, 10, 15, 30, 60)
        fun load(context: Context): SlideOptions {
            val p = context.getSharedPreferences("brief", 0)
            val saved = p.getString("slideOrder", "").orEmpty().split(",")
                .mapNotNull { key -> SlideKind.entries.find { it.name == key } }
            val times = SlideKind.entries.associateWith {
                p.getInt("duration_${it.name}", 5).takeIf { it in durations } ?: 5
            }
            return SlideOptions(p.getString("nickname", "").orEmpty(),
                p.getInt("opacity", 100),
                p.getBoolean("adaptive", false), (saved + SlideKind.entries).distinct(), times,
                p.getBoolean("animate_icon", true), p.getBoolean("smartRotation", true),
                p.getInt("lockHeight", NOW_BAR_HEIGHT).coerceIn(lockHeights),
                SlideKind.entries.filter { p.getBoolean("card_${it.name}", it.enabled) }.toSet())
        }
    }
}

internal data class Slide(val title: String, val subtitle: String = "")

internal fun greeting(art: BriefArt, name: String): Slide {
    if (name.isBlank()) return Slide(art.title)
    val welcome = when (art) {
        BriefArt.MORNING -> "Good morning"
        BriefArt.AFTERNOON -> "Good afternoon"
        BriefArt.EVENING -> "Good evening"
        BriefArt.NIGHT -> "Good night"
    }
    return Slide("$welcome, ${name.trim()}")
}

// The animated palettes contain the Classic colors. Keep the user's wallpaper palette intact.
@androidx.annotation.DrawableRes
internal fun SlideOptions.gradientResource(art: BriefArt, motionAllowed: Boolean): Int {
    if (!motion || !motionAllowed || adaptive || opacity == 0) return 0
    return when (art) {
        BriefArt.MORNING -> R.drawable.brief_gradient_morning
        BriefArt.AFTERNOON -> R.drawable.brief_gradient_afternoon
        BriefArt.EVENING -> R.drawable.brief_gradient_evening
        BriefArt.NIGHT -> R.drawable.brief_gradient_night
    }
}

internal fun BriefArt.lockMotionLayer() = when (this) {
    BriefArt.MORNING -> R.drawable.brief_lock_morning
    BriefArt.AFTERNOON -> R.drawable.brief_lock_afternoon
    BriefArt.EVENING -> R.drawable.brief_lock_evening
    BriefArt.NIGHT -> R.drawable.brief_lock_night
}

internal fun BriefArt.motionLayer() = when (this) {
    BriefArt.MORNING -> R.drawable.brief_layer_morning
    BriefArt.AFTERNOON -> R.drawable.brief_layer_afternoon
    BriefArt.EVENING -> R.drawable.brief_layer_evening
    BriefArt.NIGHT -> R.drawable.brief_layer_stars
}

// Match the icon viewport so the host can fit all three layers identically.
private fun slideBitmap(scale: Float, draw: (Canvas) -> Unit): Bitmap {
    val (bitmap, canvas) = slideViewport.rasterCanvas(scale)
    draw(canvas)
    return bitmap
}

internal fun slideBackground(context: Context, art: BriefArt, o: SlideOptions, animated: Boolean,
                             scale: Float) = slideBitmap(scale) { canvas ->
    drawSlideBackground(canvas, context, art, o, animated)
}

internal fun drawSlideBackground(canvas: Canvas, context: Context, art: BriefArt, o: SlideOptions, animated: Boolean) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    val (start, mid, end) = if (o.adaptive) {
        val a = context.getColor(android.R.color.system_accent1_600)
        val b = context.getColor(android.R.color.system_accent3_500)
        Triple(a, a, b)
    } else {
        val palette = context.resources.flowPalette(art)
        Triple(palette[0] or Color.BLACK, palette[1] or Color.BLACK, palette[2] or Color.BLACK)
    }
    val alpha = o.opacity * 255 / 100
    paint.shader = LinearGradient(0f, 0f, 384f, 52f, intArrayOf(start, mid, end),
        floatArrayOf(0f, 0.52f, 1f), Shader.TileMode.CLAMP)
    paint.alpha = alpha
    canvas.drawRoundRect(RectF(1f, 1f, 383f, 103f), 52f, 52f, paint)
    if (!animated) {
        val badge = if (art == BriefArt.NIGHT) R.drawable.brief_badge_stars else art.badge
        context.getDrawable(badge)?.apply {
            setBounds(20, 20, 84, 84)
            draw(canvas)
        }
    }
}

internal fun slideText(o: SlideOptions, slide: Slide, scale: Float) = slideBitmap(scale) { canvas ->
    drawSlideText(canvas, o, slide)
}

internal fun drawSlideText(canvas: Canvas, o: SlideOptions, slide: Slide) {
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
    val alpha = o.opacity * 255 / 100
    paint.color = Color.WHITE
    paint.setShadowLayer(if (alpha < 180) 4f else 1.6f, 0f, 1f,
        if (alpha < 180) 0xaa12233e.toInt() else 0x3012233e)
    fun line(value: String, y: Float, size: Float, weight: Int, centered: Boolean) {
        paint.typeface = Typeface.create(Typeface.DEFAULT, weight, false)
        paint.textSize = size
        val clean = value.replace(Regex("\\s+"), " ").trim()
        val available = 252f
        if (paint.measureText(clean) > available)
            paint.textSize = maxOf(19f, size * available / paint.measureText(clean))
        val text = TextUtils.ellipsize(clean, paint, available, TextUtils.TruncateAt.END).toString()
        val x = if (centered) 98f + (available - paint.measureText(text)) / 2 else 103f
        val ink = Rect()
        paint.getTextBounds("H", 0, 1, ink)
        canvas.drawText(text, x, y - ink.exactCenterY(), paint)
    }
    if (slide.subtitle.isBlank()) line(slide.title, 51f, 28f, 550, true)
    else {
        line(slide.title, 36f, 25f, 550, false)
        line(slide.subtitle, 68f, 21f, 450, false)
    }
}

// Host centers the icon and text at their original aspect ratio. Extend the background
// independently so neither glyphs nor the badge stretch when the user changes rows.
internal fun rotatingBackground(context: Context, art: BriefArt, options: SlideOptions,
                                animate: Boolean, size: WidgetSize, pixelBudget: Int): Bitmap {
    val density = context.resources.displayMetrics.density
    if (!size.roomy && size.width.toFloat() / size.height in 3.2f..4.2f)
        return slideBackground(context, art, options, animate, size.slideScale(density, pixelBudget))
    val scale = size.renderScale(density, pixelBudget)
    val w = size.width.toFloat()
    val h = size.height.toFloat()
    val (image, canvas) = size.rasterCanvas(scale)
    val radius = minOf(w * .5f, h * .5f, if (size.roomy) 30f else 52f)
    val layer = canvas.save()
    // Crop the capsule ends in design coordinates and draw directly at host resolution.
    canvas.scale(w / (384f - 104f), h / 104f)
    canvas.translate(-52f, 0f)
    drawSlideBackground(canvas, context, art, options, animated = true)
    canvas.restoreToCount(layer)
    canvas.clearOutsideWidget(w, h, radius)
    val factor = minOf(w / 384f, h / 104f)
    if (!animate) {
        canvas.save()
        canvas.translate((w - 384f * factor) / 2, (h - 104f * factor) / 2)
        canvas.scale(factor, factor)
        context.getDrawable(art.badge)?.apply { setBounds(20, 20, 84, 84); draw(canvas) }
        canvas.restore()
    }
    val margin = (h - 104f * factor) / 2
    if (size.roomy && margin >= 30f) {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            color = Color.WHITE
            textSize = minOf(17f, w / 12, margin * .46f)
            textAlign = Paint.Align.CENTER
            setShadowLayer(2f, 0f, 1f, 0xaa102030.toInt())
        }
        val date = java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("EEE, MMM d"))
        canvas.drawText(date, w / 2, margin / 2 + paint.textSize / 3, paint)
        val footer = context.widgetSky(options).report.ifBlank { "Now Brief" }
        canvas.drawText(TextUtils.ellipsize(footer, paint, w * .85f, TextUtils.TruncateAt.END).toString(),
            w / 2, h - margin / 2 + paint.textSize / 3, paint)
    }
    return image
}
