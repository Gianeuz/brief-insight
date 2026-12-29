// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun GlassNavigationTrack(position: Float, count: Int, dragging: Boolean, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() < .5f
    val backdrop = rememberLayerBackdrop()
    val lift by animateFloatAsState(if (dragging) 1f else 0f,
        spring(dampingRatio = .78f, stiffness = 520f), label = "Tab lens lift")
    val rim = Brush.linearGradient(listOf(
        Color.White.copy(if (dark) .46f else .97f),
        colors.primary.copy(.16f),
        Color.White.copy(if (dark) .23f else .86f)
    ))
    // Capture just the track. The tab icons and labels stay sharp above the moving lens.
    Box(modifier.shadow(3.dp, CircleShape).border(1.dp, rim, CircleShape)) {
        Box(Modifier.matchParentSize().layerBackdrop(backdrop)
            .background(colors.surfaceContainerHighest)
            .background(Brush.linearGradient(listOf(
                Color.White.copy(if (dark) .08f else .45f),
                colors.primary.copy(.055f),
                Color.White.copy(if (dark) .02f else .28f)
            ))))
        BoxWithConstraints(Modifier.fillMaxSize().padding(5.dp)) {
            val tabWidth = constraints.maxWidth.toFloat() / count
            Box(Modifier.fillMaxHeight().fillMaxWidth(1f / count)
                .offset { IntOffset((position * tabWidth).roundToInt(), 0) }
                .graphicsLayer {
                    val travel = 2f * abs(position - position.roundToInt())
                    scaleX = 1f + .08f * travel + .035f * lift
                    scaleY = 1f - .035f * travel + .07f * lift
                }
                .drawBackdrop(backdrop = backdrop, shape = { CircleShape }, effects = {
                    blur(3.dp.toPx())
                    lens(8.dp.toPx(), 12.dp.toPx(), chromaticAberration = true)
                })
                .background(Brush.verticalGradient(listOf(
                    Color.White.copy(if (dark) .18f else .66f),
                    colors.primary.copy(if (dark) .19f else .12f),
                    colors.primary.copy(if (dark) .27f else .22f)
                )), CircleShape)
                .border(1.dp, rim, CircleShape))
        }
    }
}
