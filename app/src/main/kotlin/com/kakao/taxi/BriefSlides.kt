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
    val style: String = "Classic",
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
        edit.putString("nickname", name.trim()).putString("style", style)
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
                p.getString("style", "Classic")!!, p.getInt("opacity", 100),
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
    if (!motion || !motionAllowed || style != "Classic" || adaptive || opacity == 0) return 0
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
    val bitmap = Bitmap.createBitmap((slideViewport.width * scale).toInt(),
        (slideViewport.height * scale).toInt(), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.scale(scale, scale)
    draw(canvas)
    return bitmap
}

internal fun slideBackground(context: Context, art: BriefArt, o: SlideOptions, animated: Boolean,
                             scale: Float) = slideBitmap(scale) { canvas ->
    drawSlideBackground(canvas, context, art, o, animated)
}

private fun drawSlideBackground(canvas: Canvas, context: Context, art: BriefArt, o: SlideOptions, animated: Boolean) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val minimal = o.style == "Minimal"
    val glass = o.style == "Glass"
    val (start, mid, end) = if (o.adaptive) {
        val a = context.getColor(android.R.color.system_accent1_600)
        val b = context.getColor(android.R.color.system_accent3_500)
        Triple(a, a, b)
    } else when (art) {
        BriefArt.MORNING -> Triple(0xff5b8ff7.toInt(), 0xff68bae8.toInt(), 0xff88d6c6.toInt())
        BriefArt.AFTERNOON -> Triple(0xff6cb87d.toInt(), 0xff9ac27a.toInt(), 0xffc9be77.toInt())
        BriefArt.EVENING -> Triple(0xff7d82e6.toInt(), 0xff9c78c4.toInt(), 0xff9e638d.toInt())
        BriefArt.NIGHT -> Triple(0xff3754ba.toInt(), 0xff5950b8.toInt(), 0xff7a57b8.toInt())
    }
    val alpha = o.opacity * 255 / 100
    if (o.style == "Landscape") {
        val layer = canvas.saveLayerAlpha(0f, 0f, 384f, 104f, alpha)
        canvas.clipPath(Path().apply { addRoundRect(1f, 1f, 383f, 103f, 52f, 52f, Path.Direction.CW) })
        context.widgetScene(art, o, context.widgetSky(o)).draw(canvas, 384f, 104f, 0f)
        canvas.drawColor(0x57071630)
        canvas.restoreToCount(layer)
    } else if (glass) {
        drawGlassCapsule(canvas, start, end, alpha)
    } else {
        paint.shader = if (minimal) LinearGradient(0f, 0f, 384f, 80f, start, start, Shader.TileMode.CLAMP)
        else LinearGradient(0f, 0f, 384f, 52f, intArrayOf(start, mid, end), floatArrayOf(0f, 0.52f, 1f), Shader.TileMode.CLAMP)
        paint.alpha = alpha
        canvas.drawRoundRect(RectF(1f, 1f, 383f, 103f), 52f, 52f, paint)
    }
    if (!animated) context.getDrawable(art.badge)?.apply {
        setBounds(20, 20, 84, 84)
        draw(canvas)
    }
}

// RemoteViews receives a single transparent background. Composite the optical
// layers together before applying opacity so the rim fades with the material.
private fun drawGlassCapsule(canvas: Canvas, start: Int, end: Int, alpha: Int) {
    if (alpha == 0) return
    val layer = canvas.saveLayerAlpha(0f, 0f, 384f, 104f, alpha)
    val bounds = RectF(2f, 2f, 382f, 102f)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val clamp = Shader.TileMode.CLAMP
    fun tint(color: Int, opacity: Int) = Color.argb(opacity, Color.red(color), Color.green(color), Color.blue(color))
    fun capsule(shader: Shader, inset: Float = 0f, width: Float = 0f) {
        paint.shader = shader
        paint.style = if (width > 0f) Paint.Style.STROKE else Paint.Style.FILL
        paint.strokeWidth = width
        val edge = RectF(bounds).apply { inset(inset, inset) }
        canvas.drawRoundRect(edge, edge.height() / 2, edge.height() / 2, paint)
    }
    // A cool, translucent core keeps white type legible across wallpapers.
    capsule(LinearGradient(0f, 0f, 0f, 104f, intArrayOf(
        0x54142640, 0x78102139, 0x8D0C1A34.toInt(), 0x660D203B, 0x422C415E
    ), floatArrayOf(0f, .26f, .61f, .91f, 1f), clamp))
    capsule(LinearGradient(0f, 15f, 384f, 92f, tint(start, 66), tint(end, 62), clamp))
    // Diffuse reflections along opposing edges and a soft inner shadow.
    capsule(LinearGradient(0f, 0f, 9f, 104f, intArrayOf(
        0x86FFFFFF.toInt(), 0x30FFFFFF, 0x04FFFFFF, 0x00152139, 0x2213223E, 0x65DBF2FF
    ), floatArrayOf(0f, .12f, .38f, .68f, .84f, 1f), clamp))
    val edgeLight = LinearGradient(0f, 0f, 0f, 104f,
        intArrayOf(0x80FFFFFF.toInt(), 0x20C3F2FF, 0x2C101D38, 0x83F1FDFF.toInt()),
        floatArrayOf(0f, .32f, .68f, 1f), clamp)
    for (i in 0..7) {
        paint.alpha = 15 + i * 6
        val band = 9f - i
        capsule(edgeLight, band / 2f, band)
    }
    paint.alpha = 255
    // Mirror the brightest highlights across the diagonal of the curved lip.
    capsule(LinearGradient(24f, 0f, 360f, 104f, intArrayOf(
        0xFAFFFFFF.toInt(), 0xB8F2FFFF.toInt(), 0x39FFFFFF, 0x18CDDCFF,
        0x65C3EDFF, 0xF4FFFFFF.toInt(), 0xA6F4FCFF.toInt()
    ), floatArrayOf(0f, .12f, .35f, .53f, .72f, .91f, 1f), clamp), width = 1.7f)
    capsule(LinearGradient(0f, 0f, 0f, 104f, 0x46FFFFFF, 0x47243C59, clamp), 2.4f, .7f)
    canvas.restoreToCount(layer)
}

internal fun slideText(o: SlideOptions, slide: Slide, scale: Float) = slideBitmap(scale) { canvas ->
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG)
    val alpha = o.opacity * 255 / 100
    val glass = o.style == "Glass"
    paint.color = Color.WHITE
    paint.setShadowLayer(if (alpha < 180) 4f else if (glass) 2.8f else 1.6f, 0f, 1f,
        if (alpha < 180 || glass) 0xaa12233e.toInt() else 0x3012233e)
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
    val image = Bitmap.createBitmap((w * scale).toInt(), (h * scale).toInt(), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(image)
    canvas.scale(scale, scale)
    val radius = minOf(w * .5f, h * .5f, if (size.roomy) 30f else 52f)
    val layer = canvas.save()
    canvas.clipPath(Path().apply { addRoundRect(0f, 0f, w, h, radius, radius, Path.Direction.CW) })
    // Crop the capsule ends in design coordinates and draw directly at host resolution.
    canvas.scale(w / (384f - 104f), h / 104f)
    canvas.translate(-52f, 0f)
    drawSlideBackground(canvas, context, art, options, animated = true)
    canvas.restoreToCount(layer)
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
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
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
