// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.ColorSpace
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Shader
import android.graphics.drawable.Drawable
import androidx.compose.animation.core.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.core.graphics.withSave
import com.kakao.taxi.service.BriefArt
import kotlin.math.PI
import kotlin.math.cos

internal fun Resources.flowPalette(art: BriefArt) = getIntArray(when (art) {
    BriefArt.MORNING -> R.array.flow_morning
    BriefArt.AFTERNOON -> R.array.flow_afternoon
    BriefArt.EVENING -> R.array.flow_evening
    BriefArt.NIGHT -> R.array.flow_night
})

// Sample both sides of the moving midpoint independently. Half-float color stops
// retain the fractional sRGB values until the final dithered draw at display size.
internal class ClassicFlow(resources: Resources, art: BriefArt) : Drawable() {
    companion object { const val DURATION_MS = 6000 }

    private val palette = resources.flowPalette(art)
    private val space = ColorSpace.get(ColorSpace.Named.EXTENDED_SRGB)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val colors = LongArray(33)
    private val stops = FloatArray(colors.size)

    fun drawFrame(canvas: Canvas, progress: Float, opacity: Int) {
        val phase = progress * (2 * PI)
        val midpoint = .52f - .17f * cos(phase).toFloat()
        for (i in stops.indices) {
            val side = if (i < 16) 0 else 1
            val t = (i - side * 16) / 16f
            val x = if (side == 0) t * midpoint else midpoint + t * (1f - midpoint)
            val wave = (1f - cos(phase - 1.6 * x).toFloat()) * .5f
            stops[i] = x
            fun channel(shift: Int): Float {
                fun sample(k: Int) = (palette[k] ushr shift and 255).toFloat()
                val base = sample(side) * (1 - t) + sample(side + 1) * t
                val cool = sample(side + 3) * (1 - t) + sample(side + 4) * t
                return (base + (cool - base) * wave) / 255f
            }
            colors[i] = Color.pack(channel(16), channel(8), channel(0), 1f, space)
        }
        paint.shader = LinearGradient(0f, 0f, 384f, 0f, colors, stops, Shader.TileMode.CLAMP)
        paint.alpha = opacity
        canvas.drawRoundRect(0f, 0f, 384f, 104f, 52f, 52f, paint)
    }

    // The overlay's LayerDrawable gets its intrinsic size from the text and icon.
    override fun draw(canvas: Canvas) {
        canvas.withSave {
            translate(bounds.left.toFloat(), bounds.top.toFloat())
            scale(bounds.width() / 384f, bounds.height() / 104f)
            drawFrame(this, level / 10000f, paint.alpha)
        }
    }

    override fun onLevelChange(level: Int): Boolean {
        invalidateSelf()
        return true
    }

    override fun setAlpha(alpha: Int) { paint.alpha = alpha }
    override fun setColorFilter(colorFilter: ColorFilter?) { paint.colorFilter = colorFilter }
    @Deprecated("Required by Drawable")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

@Composable
internal fun ClassicFlowPreview(art: BriefArt, opacity: Int, modifier: Modifier) {
    val resources = LocalResources.current
    val flow = remember(resources, art) { ClassicFlow(resources, art) }
    val phase by rememberInfiniteTransition(label = "Classic pill").animateFloat(
        0f, 1f, infiniteRepeatable(tween(ClassicFlow.DURATION_MS, easing = LinearEasing)),
        label = "Gradient wave"
    )
    WidgetCanvas(modifier) { flow.drawFrame(it, phase, opacity * 255 / 100) }
}
