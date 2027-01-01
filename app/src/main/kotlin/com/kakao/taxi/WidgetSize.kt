// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.util.SizeF
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal data class WidgetSize(val width: Int, val height: Int) {
    val wide get() = width >= 210 && height < 105
    val roomy get() = height >= 130

    fun renderScale(density: Float, pixelBudget: Int): Float {
        val scale = minOf(density, sqrt(pixelBudget.toFloat() / (width * height)))
        if (pixelCount(scale) <= pixelBudget) return scale
        // Rounding the two axes independently can push a capped layer over budget.
        return minOf((width * scale).toInt() / width.toFloat(), (height * scale).toInt() / height.toFloat())
    }

    fun slideScale(density: Float, pixelBudget: Int): Float =
        slideViewport.renderScale(density * minOf(width / 384f, height / 104f), pixelBudget)

    // Match Android's dp rounding. The shared budget must count the allocated pixels.
    fun rasterSize(scale: Float) = WidgetSize(
        (width * scale).roundToInt().coerceAtLeast(1),
        (height * scale).roundToInt().coerceAtLeast(1)
    )

    fun pixelCount(scale: Float) = rasterSize(scale).let { it.width * it.height }

    fun expanded(mode: String) = when (mode) {
        "Compact" -> false
        "Expanded" -> true
        else -> width >= 210 || roomy
    }
}

internal val slideViewport = WidgetSize(384, 104)

// Map the complete design viewport to the actual pixel edges, including fractional densities.
internal fun WidgetSize.rasterCanvas(scale: Float): Pair<Bitmap, Canvas> {
    val px = rasterSize(scale)
    val bitmap = Bitmap.createBitmap(px.width, px.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.scale(px.width.toFloat() / width, px.height.toFloat() / height)
    return bitmap to canvas
}

// Reserve headroom for the widget host and cap allocations on tablets.
internal fun android.util.DisplayMetrics.widgetPixels() =
    (widthPixels * heightPixels).coerceIn(1, 2_000_000)

@Suppress("DEPRECATION")
internal fun Bundle.widgetSize(): WidgetSize {
    val sizes = getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
    val exact = sizes?.singleOrNull()
    val w = exact?.width?.roundToInt() ?: getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 164)
    val h = exact?.height?.roundToInt() ?: getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 74)
    return WidgetSize(w.coerceIn(100, 900), h.coerceIn(44, 700))
}

internal const val NOW_BAR_HEIGHT = 61
internal val lockHeights = 26..90

internal fun lockPillHeight(requested: Int, hostHeight: Int): Int =
    minOf(requested.coerceIn(lockHeights), hostHeight.takeIf { it > 0 } ?: lockHeights.last)

// LockStar can report HOME_SCREEN and lose its Samsung size hint on reboot.
// Only explicit launcher options should override a remembered lock screen placement.
internal fun resolveLockWidget(
    category: Int,
    hasSamsungSize: Boolean,
    hasHomeMode: Boolean,
    samsungHostType: Int,
    remembered: Boolean
): Boolean = when {
    category and AppWidgetProviderInfo.WIDGET_CATEGORY_KEYGUARD != 0 -> true
    hasHomeMode || samsungHostType == 1 -> false
    hasSamsungSize -> true
    else -> remembered
}
