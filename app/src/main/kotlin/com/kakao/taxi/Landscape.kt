// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import android.content.Context
import android.graphics.*
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.animation.core.FastOutSlowInEasing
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
    1, 2, 3 -> Sky.Clouds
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

// Phase advances from 0 to 1 every eight seconds. Keep the still frame centered.
internal fun moonLift(phase: Float) = 5f * sin(phase * 2 * PI).toFloat()

internal fun starIntensity(phase: Float, index: Int): Float {
    val turns = 2 + index % 3
    return .5f + .5f * sin(phase * turns * 2 * PI + index).toFloat()
}

/** Shared vector landscape in a 400 x 160 viewport. Only the sky layers move. */
internal class Landscape(
    private val period: BriefArt, private val sky: Sky, val colors: Horizon,
    val rise: Long = 0L, val set: Long = 0L, private val code: Int? = null, wind: Float = 0f
) {
    private val breeze = 1f + wind.coerceIn(0f, 60f) / 30f
    // Stable independent starting positions prevent visible rows or repeats in the precipitation.
    private val drops = if (sky == Sky.Rain || sky == Sky.Storm || sky == Sky.Snow) rainCount(code) else 0
    private val seed = kotlin.random.Random(113)
    private val dropX = FloatArray(drops) { 148f + seed.nextFloat() * 287f }
    private val dropY = FloatArray(drops) { seed.nextFloat() }
    private val overcast = code == 3
    private val cloudCount = when {
        sky == Sky.Clear -> 0
        code == 1 -> 3
        sky == Sky.Clouds && !overcast -> 6
        else -> 10
    }
    private val cloudX = floatArrayOf(234f, 347f, 91f, 172f, 295f, -38f, 31f, 378f, 136f, 277f)
    private val cloudY = floatArrayOf(28f, 56f, 44f, 74f, 81f, 22f, 71f, 20f, 18f, 48f)

    fun elevationAt(now: Long) = sceneElevation(period, now, rise, set)

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val clamp = Shader.TileMode.CLAMP
    private val gradient = LinearGradient(0f, 0f, 0f, 137f, colors.zenith, colors.glow, clamp)
    private val shade = LinearGradient(0f, 0f, 306f, 0f,
        ColorUtils.blendARGB(colors.ridge, Color.BLACK, .2f), Color.TRANSPARENT, clamp)
    private val haze = RadialGradient(0f, 0f, 100f, 0xa0fff1b6.toInt(), 0x00ffcc87, clamp)
    private val twilight = LinearGradient(0f, 0f, 0f, 130f, 0xff101a44.toInt(), 0x00292760, clamp)
    private val mist = LinearGradient(0f, 63f, 0f, 142f, 0x00ecf5ff, 0x99ecf5ff.toInt(), clamp)
    private val farColor = ColorUtils.blendARGB(colors.glow, colors.ridge, .45f)
    private val nearColor = ColorUtils.blendARGB(colors.glow, colors.ridge, .75f)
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

    private fun drawSky(c: Canvas, phase: Float, progress: Float, elevation: Float?, aspect: Float) {
        val night = period == BriefArt.NIGHT
        val y = sunPosition(period, elevation, progress)
        val dark = when (period) {
            BriefArt.NIGHT -> 1f
            BriefArt.MORNING, BriefArt.EVENING -> ((y - 69f) / 49f).coerceIn(0f, 1f)
            else -> 0f
        }
        paint.color = Color.WHITE
        paint.shader = gradient
        c.drawRect(0f, 0f, 400f, 160f, paint)
        if (dark > 0f && !night) {
            paint.shader = twilight
            paint.alpha = (dark * 235).toInt()
            c.drawRect(0f, 0f, 400f, 160f, paint)
        }
        paint.shader = null
        val fair = sky == Sky.Clear || (sky == Sky.Clouds && !overcast)
        if (fair && dark > 0f) {
            repeat(if (sky == Sky.Clear) 34 else 14) { i ->
                val intensity = starIntensity(phase, i)
                val brightness = 45f + 210f * intensity
                val radius = .5f + i % 3 * .35f + .7f * intensity
                paint.color = Color.argb((brightness * dark).toInt(), 255, 255, 255)
                c.drawCircle(175f + i * 83 % 221, 6f + i * 37 % 90, radius, paint)
            }
        }
        if (!night) {
            c.save()
            val x = when (period) {
                BriefArt.MORNING -> 277f + (119f - y) * .42f
                BriefArt.EVENING -> 290f + (y - 42f) * .5f
                else -> 312f
            }
            c.translate(x, y)
            c.scale(aspect, 1f)
            paint.shader = haze
            val shimmer = if (sky == Sky.Clear) sin(phase * 2 * PI).toFloat() else 0f
            paint.alpha = when {
                sky == Sky.Clear -> (213 + 42 * shimmer).toInt()
                fair -> 255
                else -> 62
            }
            c.drawRect(-100f, -100f, 100f, 100f, paint)
            paint.shader = null
            if (fair || overcast || sky == Sky.Fog) {
                paint.color = if (fair) 0x30fff5c0 else 0x10fff5c0
                c.drawCircle(0f, 0f, 32f + shimmer * 2f, paint)
                paint.color = if (fair) 0xfffff4c9.toInt() else 0x40fff4c9
                c.drawCircle(0f, 0f, 21f, paint)
            }
            c.restore()
        }
        if (fair && dark > .62f) {
            val opacity = ((dark - .62f) / .38f).coerceIn(0f, 1f)
            c.save()
            val lift = if (night) moonLift(phase) else 0f
            c.translate(if (night) 312f else 268f, 72f - 26f * opacity - lift)
            c.scale(aspect, 1f)
            paint.shader = haze
            paint.alpha = ((70f + 6f * lift) * opacity).toInt()
            c.drawRect(-100f, -100f, 100f, 100f, paint)
            paint.shader = null
            paint.color = Color.argb((255 * opacity).toInt(), 244, 247, 255)
            c.drawPath(crescent, paint)
            c.restore()
        }
        if (sky == Sky.Storm) {
            // Soft illumination inside the cloud bank, without a full-screen flash.
            val light = (.5 + .5 * cos(phase * 2 * PI)).pow(12)
            c.save()
            c.translate(310f, 44f)
            paint.shader = haze
            paint.alpha = (light * 135).toInt()
            c.drawRect(-100f, -100f, 100f, 100f, paint)
            paint.shader = null
            c.restore()
        }
    }

    private fun drawClouds(c: Canvas, cycles: Float) {
        repeat(cloudCount) { i ->
            val fog = sky == Sky.Fog
            val length = if (fog) 134f else 50f + i % 3 * 13f
            val speed = (24f + 11f * (i % 3)) * breeze
            val x = (cloudX[i] + length + cycles * speed) % (400f + length) - length
            val y = if (fog) 45f + i * 17 % 81 else cloudY[i]
            paint.color = when {
                fog -> 0x36ecf5ff
                sky == Sky.Storm -> 0x55242d49
                else -> if (i % 2 == 0) 0x50edf5ff else 0x32ffffff
            }
            c.drawRoundRect(x, y, x + length, y + 5f, 3f, 3f, paint)
            if (!fog) c.drawRoundRect(x + 15f, y - 5f, x + length - 14f, y, 3f, 3f, paint)
        }
    }

    fun draw(c: Canvas, width: Float, height: Float, cycles: Float, elevation: Float? = null, progress: Float = 1f) {
        if (width <= 0 || height <= 0) return
        val saved = c.save()
        c.scale(width / 400f, height / 160f)
        c.clipRect(0f, 0f, 400f, 160f)
        val phase = cycles % 1f
        drawSky(c, phase, progress, elevation, height * 2.5f / width)
        drawClouds(c, cycles)
        paint.color = farColor
        c.drawPath(far, paint)
        if (sky == Sky.Fog) {
            paint.shader = mist
            paint.alpha = 255
            c.drawRect(0f, 0f, 400f, 160f, paint)
            paint.shader = null
        }
        paint.color = nearColor
        c.drawPath(near, paint)
        paint.color = colors.ridge
        c.drawPath(front, paint)
        if (sky == Sky.Rain || sky == Sky.Storm || sky == Sky.Snow) {
            val snow = sky == Sky.Snow
            val slant = .12f * breeze
            val length = if (drops == 24) 5f else 10f
            paint.strokeWidth = if (drops == 24) .9f else 1.2f
            repeat(drops) { i ->
                val speed = if (snow) 1 + i % 2 else 6 + i % 3
                val y = (phase * speed + dropY[i]) % 1f * 174f - 12f
                val drift = if (snow) sin(phase * 2 * PI + i).toFloat() * 5f else -y * slant
                val x = dropX[i] + drift
                paint.color = if (i % 3 == 0) 0xa6e5f6ff.toInt() else 0x68e5f6ff
                if (snow) c.drawCircle(x, y, 1f + i % 2, paint)
                else c.drawLine(x, y, x - slant * length, y + length, paint)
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
    val altitude by produceState(scene.elevationAt(System.currentTimeMillis()), scene, visible) {
        while (visible && isActive) {
            value = scene.elevationAt(System.currentTimeMillis())
            delay(60_000L)
        }
    }
    val elevation = animateFloatAsState(altitude ?: 0f, if (motion) tween(1400) else snap(),
        label = "Sun position")
    // Read the clock only during drawing. Scrolling off screen pauses the scene in place.
    val elapsed = remember(scene) { mutableLongStateOf(0L) }
    LaunchedEffect(motion, visible, scene) {
        if (!motion || !visible) return@LaunchedEffect
        // Use the display clock, preserving the phase across visibility changes.
        val resumedAt = elapsed.longValue
        val firstFrame = withFrameNanos { it }
        while (isActive) {
            withFrameNanos { now -> elapsed.longValue = resumedAt + (now - firstFrame) }
        }
    }
    ComposeCanvas(modifier.onGloballyPositioned { visible = !it.boundsInWindow().isEmpty }) {
        val ms = elapsed.longValue / 1_000_000f
        val progress = if (motion) FastOutSlowInEasing.transform((ms / 4000f).coerceAtMost(1f)) else 1f
        drawIntoCanvas {
            scene.draw(it.nativeCanvas, size.width, size.height, ms / 8000f,
                if (altitude == null) null else elevation.value, progress)
        }
    }
}
