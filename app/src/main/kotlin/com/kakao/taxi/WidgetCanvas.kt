// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import android.graphics.Canvas
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.core.graphics.withSave

// Keep the host's fitCenter geometry, but record at the actual preview size.
// A separate display list lets animated siblings redraw without redoing text layout.
@Composable
internal fun WidgetCanvas(modifier: Modifier, viewport: WidgetSize = slideViewport, draw: (Canvas) -> Unit) {
    ComposeCanvas(modifier.graphicsLayer()) {
        if (size.isEmpty()) return@ComposeCanvas
        val scale = minOf(size.width / viewport.width, size.height / viewport.height)
        drawContext.canvas.nativeCanvas.withSave {
            translate((size.width - viewport.width * scale) / 2, (size.height - viewport.height * scale) / 2)
            scale(scale, scale)
            clipRect(0f, 0f, viewport.width.toFloat(), viewport.height.toFloat())
            draw(this)
        }
    }
}
