// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed

private const val END = 1400

// The title and background start immediately, even while data is loading.
internal class BriefOpening(private val elapsed: State<Float>?) {
    companion object { val Still = BriefOpening(null) }

    val header get() = elapsed?.let { (it.value / 1800f).coerceIn(0f, 1f) } ?: 1f
    val sweep get() = elapsed?.let { (it.value / 2600f).coerceIn(0f, 1f) } ?: 1f
    val showCards by derivedStateOf { elapsed == null || elapsed.value >= 1680f }
    val cards = if (elapsed == null) BriefEntrance.Still
        else BriefEntrance(derivedStateOf { elapsed.value - 1500f })
}

@Composable
internal fun rememberBriefOpening(edition: Edition, launchId: Int): BriefOpening {
    if (!LocalBriefMotion.current) return BriefOpening.Still
    val clock = remember(edition, launchId) { Animatable(0f) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var finished by remember(clock) { mutableStateOf(false) }
    LaunchedEffect(clock) {
        lifecycle.withResumed { }
        clock.animateTo(3000f, tween(BriefControls.duration(3000), easing = LinearEasing))
        finished = true
    }
    return if (finished) BriefOpening.Still else remember(clock) { BriefOpening(clock.asState()) }
}

// One clock per visible opening. A refresh can change readiness without starting another entrance.
@Composable
internal fun rememberBriefEntrance(edition: Edition, ready: Boolean): BriefEntrance {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var opening by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { opening++ }
    if (!LocalBriefMotion.current) return BriefEntrance.Still
    var started by remember(edition, opening) { mutableStateOf(false) }
    if (!ready && !started) return BriefEntrance.Still
    val clock = remember(edition, opening) { Animatable(0f) }
    var finished by remember(clock) { mutableStateOf(false) }
    LaunchedEffect(clock) {
        lifecycle.withResumed { started = true }
        withFrameNanos { }
        clock.animateTo(END.toFloat(), tween(BriefControls.duration(END), easing = LinearEasing))
        finished = true
    }
    return if (finished) BriefEntrance.Still else remember(clock) { BriefEntrance(clock.asState()) }
}

internal fun cardOpacity(elapsed: Float, start: Int) = ((elapsed - start) / 280f).coerceIn(0f, 1f)

internal const val INSIGHT_DURATION_MS = 200

internal fun insightDelay(position: Int) = when (position) {
    0 -> 0
    1 -> 50
    else -> 90
}

// Start on arrival, even when the feed's opening animation has already finished.
// Read progress at draw time so a new suggestion never remeasures the feed on each frame.
@Composable
internal fun Modifier.insightEntrance(text: String, position: Int = 0): Modifier {
    val motion = LocalBriefMotion.current
    val progress = remember(text) { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(progress, motion) {
        if (motion) progress.animateTo(1f, tween(INSIGHT_DURATION_MS, insightDelay(position), LinearOutSlowInEasing))
        else progress.snapTo(1f)
    }
    if (!motion) return this
    return graphicsLayer {
        alpha = progress.value
        translationY = 8.dp.toPx() * (1f - progress.value)
    }
}

// A single draw-time clock keeps layout, scrolling and hit targets stable across the stagger.
internal class BriefEntrance(private val time: State<Float>?) {
    companion object { val Still = BriefEntrance(null) }

    fun ringProgress(): Float = time?.let { ((it.value - 800) / 600f).coerceIn(0f, 1f) } ?: 1f
    fun card(start: Int): Modifier = layer(start, true)
    fun detail(start: Int): Modifier = layer(start, false)

    // Generated cards can arrive after the shared stagger has already passed their slot.
    @Composable
    fun arrivingCard(start: Int): Modifier {
        if (!LocalBriefMotion.current) return Modifier
        val late = remember { time == null || time.value > start + 140 }
        if (!late) return card(start)
        val clock = remember { Animatable(0f) }
        LaunchedEffect(clock) { clock.animateTo(500f, tween(500, easing = LinearEasing)) }
        return remember(clock) { BriefEntrance(clock.asState()).card(0) }
    }

    private fun layer(start: Int, card: Boolean): Modifier {
        val clock = time ?: return Modifier
        return Modifier.graphicsLayer {
            val t = clock.value - start
            alpha = cardOpacity(clock.value, start)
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
