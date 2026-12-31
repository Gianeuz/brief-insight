// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun GeminiSparkle(tint: Color, size: Dp = 19.dp) {
    GalaxyAiSparkleIcon(
        modifier = Modifier.size(size),
        primaryColor = tint,
        secondaryColor = lerp(tint, Color(0xFF67C4FF), 0.45f)
    )
}

@Composable
internal fun GeminiHighlightSparkles() {
    val orbit = if (LocalBriefMotion.current) {
        rememberInfiniteTransition(label = "Highlight sparkles").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing)),
            label = "Sparkle orbit"
        )
    } else null
    val star = remember {
        Path().apply {
            moveTo(0f, -1f)
            quadraticTo(.17f, -.17f, 1f, 0f)
            quadraticTo(.17f, .17f, 0f, 1f)
            quadraticTo(-.17f, .17f, -1f, 0f)
            quadraticTo(-.17f, -.17f, 0f, -1f)
            close()
        }
    }
    val colors = remember { listOf(Color(0xFF20E9C2), Color(0xFF50D9FA), Color(0xFF126FFF)) }
    Canvas(Modifier.size(19.dp)) {
        // Keep the points upright as the three stars trade places and take turns growing.
        val phase = (orbit?.value ?: 0f) * 2 * PI
        val distance = size.minDimension * .265f
        colors.forEachIndexed { index, color ->
            val angle = phase + index * 2 * PI / 3
            val radius = size.minDimension * (.17f + .06f * cos(angle).toFloat())
            withTransform({
                translate(center.x - distance * cos(angle).toFloat(), center.y - distance * sin(angle).toFloat())
                scale(radius, radius, Offset.Zero)
            }) { drawPath(star, color) }
        }
    }
}
