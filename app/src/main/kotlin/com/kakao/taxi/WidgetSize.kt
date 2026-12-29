// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import android.appwidget.AppWidgetManager
import android.os.Bundle
import android.util.SizeF
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal data class WidgetSize(val width: Int, val height: Int) {
    val wide get() = width >= 210 && height < 105
    val roomy get() = height >= 130

    fun renderScale(density: Float, pixelBudget: Int): Float =
        minOf(density, sqrt(pixelBudget.toFloat() / (width * height)))

    fun slideScale(density: Float, pixelBudget: Int): Float =
        slideViewport.renderScale(density * minOf(width / 384f, height / 104f), pixelBudget)

    // Leave unused text pixels available to the larger, full-bleed background.
    fun pixelCount(scale: Float) = (width * scale).toInt() * (height * scale).toInt()

    fun expanded(mode: String) = when (mode) {
        "Compact" -> false
        "Expanded" -> true
        else -> width >= 210 || roomy
    }
}

internal val slideViewport = WidgetSize(384, 104)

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

internal fun Bundle.isLockWidget(): Boolean {
    // Samsung's lock screen editor reports HOME_SCREEN, but omits One UI Home's
    // launcher and grid options. Regular Samsung home widgets carry hsMode.
    return getInt(AppWidgetManager.OPTION_APPWIDGET_HOST_CATEGORY) ==
        android.appwidget.AppWidgetProviderInfo.WIDGET_CATEGORY_KEYGUARD ||
        (containsKey("semWidgetSize") && !containsKey("hsMode") && getInt("semHostType") != 1)
}
