// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import android.content.Context
import android.graphics.*
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.core.graphics.ColorUtils
import com.kakao.taxi.service.BriefArt
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.*

internal enum class Sky { Clear, Clouds, Rain, Storm, Snow, Fog }

internal fun skyFor(code: Int?) = when (code) {
    2, 3 -> Sky.Clouds
    45, 48 -> Sky.Fog
    in 51..67, in 80..82 -> Sky.Rain
    in 71..77, 85, 86 -> Sky.Snow
    95, 96, 99 -> Sky.Storm
    else -> Sky.Clear
}

internal data class Horizon(val zenith: Int, val glow: Int, val ridge: Int)

internal fun Context.horizon(period: BriefArt, sky: Sky, adaptive: Boolean): Horizon {
    val base = when (period) {
        BriefArt.MORNING -> Horizon(0xff2773ae.toInt(), 0xffffce8b.toInt(), 0xff115268.toInt())
        BriefArt.AFTERNOON -> Horizon(0xff176ba5.toInt(), 0xff93e2db.toInt(), 0xff104461.toInt())
        BriefArt.EVENING -> Horizon(0xff544995.toInt(), 0xffff9b70.toInt(), 0xff382e65.toInt())
        BriefArt.NIGHT -> Horizon(0xff111b4a.toInt(), 0xff6865b6.toInt(), 0xff101834.toInt())
    }
    val muted = when (sky) {
        Sky.Rain, Sky.Storm -> .75f
        Sky.Clouds -> .24f
        Sky.Fog, Sky.Snow -> .55f
        else -> 0f
    }
    fun tint(color: Int, gray: Int, accent: Int): Int {
        val toned = ColorUtils.blendARGB(color, gray, muted)
        return if (adaptive) ColorUtils.blendARGB(toned, getColor(accent), .55f) else toned
    }
    return Horizon(tint(base.zenith, 0xff304767.toInt(), android.R.color.system_accent1_700),
        tint(base.glow, 0xff9db4c5.toInt(), android.R.color.system_accent3_200),
        tint(base.ridge, 0xff142a42.toInt(), android.R.color.system_accent1_900))
}

/** A local-day arc. Ignore old snapshots outside their sunrise/sunset window. */
internal fun solarHeight(now: Long, rise: Long, set: Long): Float? {
    if (rise <= 0 || set <= rise || now !in (rise - 1800000L)..(set + 1800000L)) return null
    return sin(PI * (now - rise).toDouble() / (set - rise)).toFloat().coerceIn(-.2f, 1f)
}

/** Shared vector landscape in a 400 x 160 viewport. Only the sky layers move. */
internal class Landscape(private val period: BriefArt, private val sky: Sky, val colors: Horizon, val rise: Long = 0L, val set: Long = 0L) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val clamp = Shader.TileMode.CLAMP
    private val gradient = LinearGradient(0f, 0f, 0f, 137f, colors.zenith, colors.glow, clamp)
    private val shade = LinearGradient(0f, 0f, 306f, 0f,
        ColorUtils.blendARGB(colors.ridge, Color.BLACK, .2f), Color.TRANSPARENT, clamp)
    private val haze = RadialGradient(312f, 70f, 78f, 0x66fff7c0, 0x00fff7c0, clamp)
    private val far = Path().apply {
        moveTo(0f, 118f); cubicTo(142f, 56f, 168f, 134f, 257f, 98f)
        cubicTo(345f, 64f, 314f, 123f, 400f, 70f)
        lineTo(400f, 160f); lineTo(0f, 160f); close()
    }
    private val near = Path().apply {
        moveTo(0f, 138f); cubicTo(98f, 129f, 142f, 79f, 253f, 117f)
        cubicTo(325f, 144f, 351f, 88f, 400f, 98f)
        lineTo(400f, 160f); lineTo(0f, 160f); close()
    }
    private val front = Path().apply {
        moveTo(0f, 115f); cubicTo(150f, 190f, 236f, 94f, 340f, 130f)
        quadTo(374f, 139f, 400f, 119f); lineTo(400f, 160f); lineTo(0f, 160f); close()
    }
    private val crescent = Path().apply {
        addCircle(0f, 0f, 19f, Path.Direction.CW)
        op(Path().apply { addCircle(8f, -7f, 17f, Path.Direction.CW) }, Path.Op.DIFFERENCE)
    }

    fun draw(c: Canvas, width: Float, height: Float, phase: Float, elevation: Float? = null) {
        val saved = c.save()
        c.scale(width / 400f, height / 160f)
        c.clipRect(0f, 0f, 400f, 160f)
        paint.color = Color.WHITE
        paint.shader = gradient
        c.drawRect(0f, 0f, 400f, 160f, paint)
        paint.shader = null
        val wave = sin(phase * 2f * PI).toFloat()
        val night = period == BriefArt.NIGHT
        if (night && sky == Sky.Clear) {
            repeat(34) { i ->
                paint.color = Color.argb((170 + 75 * sin(phase * 2 * PI + i)).toInt(), 255, 255, 255)
                c.drawCircle(175f + i * 83 % 221, 6f + i * 37 % 90, .6f + i % 3 * .35f, paint)
            }
        }
        if (sky == Sky.Clear || sky == Sky.Clouds) {
            paint.color = Color.WHITE
            paint.shader = haze
            c.drawRect(230f, 0f, 400f, 150f, paint)
            paint.shader = null
            c.save()
            val y = if (!night && elevation != null) 94f - 54f * elevation else when (period) {
                BriefArt.MORNING -> 69f
                BriefArt.EVENING -> 81f
                else -> 49f
            }
            c.translate(312f, y + wave * 1.6f)
            c.scale((height / 160f) / (width / 400f), 1f)
            paint.color = 0x28fff5c0
            c.drawCircle(0f, 0f, 32f, paint)
            paint.color = 0xfffff4c9.toInt()
            if (night) c.drawPath(crescent, paint) else c.drawCircle(0f, 0f, 21f, paint)
            c.restore()
        }
        if (!night || sky != Sky.Clear) {
            repeat(if (sky == Sky.Clear) 2 else 6) { i ->
                val x = 202f + (i * 151 % 187) + wave * (5f + i)
                val y = 37f + (i * 29 % 50)
                paint.color = if (sky == Sky.Clear) 0x42ffffff else 0x50edf5ff
                c.drawRoundRect(x, y, x + 68f, y + 5f, 3f, 3f, paint)
                c.drawRoundRect(x + 15f, y - 5f, x + 49f, y, 3f, 3f, paint)
            }
        }
        paint.color = ColorUtils.blendARGB(colors.glow, colors.ridge, .45f)
        c.drawPath(far, paint)
        paint.color = ColorUtils.blendARGB(colors.glow, colors.ridge, .75f)
        c.drawPath(near, paint)
        paint.color = colors.ridge
        c.drawPath(front, paint)
        if (sky == Sky.Rain || sky == Sky.Storm || sky == Sky.Snow) {
            paint.color = 0x96e5f6ff.toInt()
            paint.strokeWidth = 1.2f
            val snow = sky == Sky.Snow
            repeat(48) { i ->
                val y = (phase * (if (snow) 2 else 6 + i % 3) + i * .619f) % 1f * 174f - 12f
                val x = 165f + i * 71 % 258 + if (snow) wave * 5 else -y * .22f
                if (snow) c.drawCircle(x, y, 1f + i % 2, paint)
                else c.drawLine(x, y, x - 2f, y + 9f, paint)
            }
        }
        paint.shader = shade
        paint.alpha = 255
        c.drawRect(0f, 0f, 400f, 160f, paint)
        paint.shader = null
        c.restoreToCount(saved)
    }
}

@Composable
internal fun SkyView(scene: Landscape, modifier: Modifier) {
    val motion = LocalBriefMotion.current
    var visible by remember { mutableStateOf(false) }
    val altitude by produceState(solarHeight(System.currentTimeMillis(), scene.rise, scene.set), scene, visible) {
        while (visible && isActive) {
            value = solarHeight(System.currentTimeMillis(), scene.rise, scene.set)
            delay(60_000L)
        }
    }
    val elevation = animateFloatAsState(altitude ?: 0f, if (motion) tween(1400) else snap(),
        label = "Sun position")
    val phase = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(motion, visible, scene) {
        if (!motion || !visible) return@LaunchedEffect
        val start = android.os.SystemClock.uptimeMillis()
        while (isActive) {
            phase.floatValue = ((android.os.SystemClock.uptimeMillis() - start) % 8000) / 8000f
            delay(42L)
        }
    }
    ComposeCanvas(modifier.onGloballyPositioned { visible = !it.boundsInWindow().isEmpty }) {
        drawIntoCanvas {
            scene.draw(it.nativeCanvas, size.width, size.height, phase.floatValue,
                if (altitude == null) null else elevation.value)
        }
    }
}
