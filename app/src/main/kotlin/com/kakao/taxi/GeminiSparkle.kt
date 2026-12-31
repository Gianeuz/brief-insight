// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
internal fun GeminiSparkle(tint: Color, size: Dp = 19.dp) {
    GalaxyAiSparkleIcon(
        modifier = Modifier.size(size),
        primaryColor = tint,
        secondaryColor = lerp(tint, Color(0xFF67C4FF), 0.45f)
    )
}
