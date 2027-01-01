// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import android.graphics.ImageDecoder
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toSize
import kotlin.math.roundToInt
import kotlin.math.sqrt

// Bound decoded pixels separately from compressed file size. A portrait source
// can need much more height than a landscape card to preserve the visible crop.
internal enum class PhotoUse(val contentScale: ContentScale, private val maxPixels: Int) {
    Medallion(ContentScale.Crop, 1_572_864),
    News(ContentScale.Crop, 4_194_304),
    Viewer(ContentScale.Inside, 8_388_608);

    fun decodeSize(source: IntSize, viewport: IntSize): IntSize {
        val demand = contentScale.computeScaleFactor(source.toSize(), viewport.toSize()).scaleX
        val area = source.width.toDouble() * source.height
        val scale = minOf(1.0, demand.toDouble(), sqrt(maxPixels / area),
            4096.0 / maxOf(source.width, source.height))
        return IntSize(
            (source.width * scale).roundToInt().coerceAtLeast(1),
            (source.height * scale).roundToInt().coerceAtLeast(1)
        )
    }

    fun decode(source: ImageDecoder.Source, viewport: IntSize): ImageBitmap =
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val original = IntSize(info.size.width, info.size.height)
            val target = decodeSize(original, viewport)
            if (target != original) decoder.setTargetSize(target.width, target.height)
        }.asImageBitmap().also { it.prepareToDraw() }
}
