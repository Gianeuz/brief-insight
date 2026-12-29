// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import java.time.LocalDate

// The 21:00–04:00 recap belongs to the date on which it started.
internal fun editionDay(date: LocalDate, hour: Int, edition: Edition): Long =
    date.toEpochDay() - if (edition == Edition.Night && hour < 4) 1 else 0

private const val END = 1400

@Composable
internal fun rememberBriefEntrance(edition: Edition, date: LocalDate, hour: Int, ready: Boolean): BriefEntrance {
    val prefs = LocalContext.current.getSharedPreferences("brief_entrances", 0)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val motion = LocalBriefMotion.current
    val day = editionDay(date, hour, edition)
    val name = edition.name
    return key(name, day) {
        val first = remember { prefs.getLong(name, Long.MIN_VALUE) != day }
        val clock = remember { Animatable(if (first && motion) 0f else END.toFloat()) }
        var started by remember { mutableStateOf(false) }
        var finished by remember { mutableStateOf(!first || !motion) }
        LaunchedEffect(motion, ready || started, lifecycle) {
            if (!first || !ready && !started) return@LaunchedEffect
            if (started) {
                finished = true
                return@LaunchedEffect
            }
            lifecycle.withResumed {
                started = true
                prefs.edit { putLong(name, day) }
            }
            if (motion && !finished) clock.animateTo(END.toFloat(), tween(END, easing = LinearEasing))
            finished = true
        }
        if (!motion || finished || (!ready && !started)) BriefEntrance.Still
        else remember { BriefEntrance(clock.asState()) }
    }
}

// A single draw-time clock keeps layout, scrolling and hit targets stable across the stagger.
internal class BriefEntrance(private val time: State<Float>?) {
    companion object { val Still = BriefEntrance(null) }

    fun ringProgress(): Float = time?.let { ((it.value - 800) / 600f).coerceIn(0f, 1f) } ?: 1f
    fun card(start: Int): Modifier = layer(start, true)
    fun detail(start: Int): Modifier = layer(start, false)

    private fun layer(start: Int, card: Boolean): Modifier {
        val clock = time ?: return Modifier
        return Modifier.graphicsLayer {
            val t = clock.value - start
            alpha = (t / 280f).coerceIn(0f, 1f)
            val eased = LinearOutSlowInEasing.transform((t / 500f).coerceIn(0f, 1f))
            translationY = (if (card) 18.dp else 8.dp).toPx() * (1f - eased)
            if (card) {
                // A slight overshoot settles without bouncing the text.
                val settle = LinearOutSlowInEasing.transform(((t - 280f) / 220f).coerceIn(0f, 1f))
                val scale = .96f + .05f * LinearOutSlowInEasing.transform(alpha) - .01f * settle
                scaleX = scale
                scaleY = scale
            }
        }
    }
}
