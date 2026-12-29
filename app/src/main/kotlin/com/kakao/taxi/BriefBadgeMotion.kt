// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.PathParser
import com.kakao.taxi.service.BriefArt
import kotlin.math.PI
import kotlin.math.cos

// Match tools/brief_motion.py's four-second loop. Only the preview owns a frame clock.
// RemoteViews keeps the self-starting animated-image drawable.
@Composable
internal fun BriefBadgeMotion(art: BriefArt, modifier: Modifier) {
    val clock = rememberInfiniteTransition(label = "Brief badge")
    val seconds by clock.animateFloat(0f, 4f,
        infiniteRepeatable(tween(4000, easing = LinearEasing)), label = "Badge phase")
    val badge = remember(art) { BadgeDrawing(art) }
    Canvas(modifier) {
        val factor = minOf(size.width / 384f, size.height / 104f)
        translate((size.width - 384 * factor) / 2, (size.height - 104 * factor) / 2) {
            scale(factor, pivot = Offset.Zero) { badge.draw(this, seconds) }
        }
    }
}

private fun wave(angle: Float) = (1f - cos(angle)) / 2

private fun pulse(t: Float, start: Float, peak: Float, release: Float, end: Float): Float = when {
    t <= start || t >= end -> 0f
    t < peak -> wave(PI.toFloat() * (t - start) / (peak - start))
    t <= release -> 1f
    else -> wave(PI.toFloat() * (end - t) / (end - release))
}

private class BadgeDrawing(val art: BriefArt) {
    private val badgeCenter = Offset(52f, 52f)
    private val disc = Brush.verticalGradient(when (art) {
        BriefArt.MORNING -> listOf(Color(0xff0878fa), Color(0xff18aeff), Color(0xff2bdefa))
        BriefArt.AFTERNOON -> listOf(Color(0xffffd553), Color(0xff20b4cc), Color(0xff00b9c7))
        BriefArt.EVENING -> listOf(Color(0xff8434ff), Color(0xffec71f6), Color(0xffffd698))
        BriefArt.NIGHT -> listOf(Color.Transparent, Color.Transparent)
    }, 20f, 84f)
    private val cloud = PathParser().parsePathString(
        "M54 54a5 5 0 0 1 0-10a8 8 0 0 1 15 1a4.5 4.5 0 0 1 0 9Z").toPath()
    private val star = PathParser().parsePathString(
        "M0 -1C.25 -.31 .4 -.2 1 0C.4 .2 .25 .31 0 1C-.25 .31 -.4 .2 -1 0C-.4 -.2 -.25 -.31 0 -1Z").toPath()
    private val blue = Brush.horizontalGradient(listOf(Color(0xff139dff), Color(0xff1353ea)), -1f, 1f)
    private val cyan = Brush.horizontalGradient(listOf(Color(0xff02d7ff), Color(0xff197aff)), -1f, 1f)
    private val white = SolidColor(Color.White)
    private val glow = Brush.radialGradient(listOf(Color.White, Color.Transparent), badgeCenter, 32f)

    private fun DrawScope.spark(x: Float, y: Float, w: Float, h: Float, brush: Brush,
                                spin: Float, alpha: Float = 1f) {
        translate(x, y) {
            rotate(spin, Offset.Zero) {
                scale(w, h, Offset.Zero) { drawPath(star, brush, alpha) }
            }
        }
    }

    private fun DrawScope.stars(t: Float) {
        fun light(x: Float, y: Float, w: Float, h: Float, delay: Float, grow: Float, spin: Float, brush: Brush) {
            val k = pulse(t - delay, 0f, .5f, .52f, 1.35f)
            val scale = 1 + grow * k
            spark(x, y - k * (if (w == 22f) 1.6f else 1f), w * scale, h * scale, brush, spin * k)
        }
        light(56f, 52f, 22f, 26f, .35f, .13f, 10f, blue)
        light(34f, 60f, 12f, 15f, .08f, .26f, -14f, cyan)
        light(38f, 29f, 6f, 8f, .66f, .38f, 18f, SolidColor(Color(0xff10b9ec)))
        light(71f, 73f, 6f, 8f, .96f, .37f, -15f, SolidColor(Color(0xff1166f7)))
    }

    fun draw(scope: DrawScope, t: Float) = with(scope) {
        if (art == BriefArt.NIGHT) return@with stars(t)
        val morning = art == BriefArt.MORNING
        val afternoon = art == BriefArt.AFTERNOON
        val phase = t * PI.toFloat() / 2
        val lift = wave(phase)
        val shine = if (morning) pulse(t, .05f, .99f, 1.1f, 2.32f) else 0f
        drawCircle(disc, 32f * (1 + .038f * shine), badgeCenter)
        val sunY = when {
            morning -> 50f
            afternoon -> 51.375f - 3.75f * lift
            else -> 50f + 12f * lift
        }
        clipRect(20f, 20f, 84f, 50f) {
            val rise = if (morning) pulse(t, .06f, .98f, 1.27f, 2.32f) else 0f
            scale(1f, 1 + .27f * rise, Offset(52f, 50f)) {
                drawCircle(Color.White, 18f, Offset(52f, sunY))
            }
        }
        drawRoundRect(Color.White, Offset(29.6f, 49.9f), Size(44.8f, 4.9f), CornerRadius(2.45f))
        for (i in 0..1) {
            val k = when {
                morning -> pulse(t - .32f * i, .25f, .92f, 1.06f, 2.27f)
                afternoon -> wave(phase - .175f - .825f * i)
                else -> wave(phase - .45f)
            }
            val shrink = when {
                morning -> .24f + .1f * i
                afternoon -> .15f + .04f * i
                else -> .2f
            }
            val width = (32.2f - 18f * i) * (1 - shrink * k)
            val dy = k * (if (morning) 1.1f else if (afternoon) .5f else .7f)
            val opacity = if (morning) .71f + .29f * k else if (afternoon) .73f + .125f * k else .71f
            drawRoundRect(Color.White, Offset(52f - width / 2, 59f + 8 * i + dy),
                Size(width, 4.2f), CornerRadius(2.1f), alpha = opacity)
        }
        if (afternoon) {
            translate(-4.75f * cos(phase), -.75f * lift) { drawPath(cloud, Color(0xffeff9ff)) }
        } else if (morning) {
            drawCircle(glow, 32f, badgeCenter, alpha = .19f * shine)
            val glint = pulse(t, .52f, 1.04f, 1.15f, 1.82f)
            val size = .9f + .18f * glint
            spark(72f, 34f - 2 * glint, 5 * size, 6 * size, white, 12 * glint, glint)
            spark(31f, 39f - 2 * glint, 3.325f, 3.8f, white, 0f, .94f * pulse(t, .86f, 1.29f, 1.33f, 1.94f))
        }
    }
}
