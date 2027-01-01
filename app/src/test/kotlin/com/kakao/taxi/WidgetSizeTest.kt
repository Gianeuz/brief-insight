// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import android.appwidget.AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN as HOME
import android.appwidget.AppWidgetProviderInfo.WIDGET_CATEGORY_KEYGUARD as LOCK
import org.junit.Assert.*
import org.junit.Test

class WidgetSizeTest {
    @Test fun compactArtworkUsesDeviceDensity() {
        val size = WidgetSize(164, 74)
        for (density in listOf(1f, 2.625f, 4f)) {
            assertEquals(density, size.renderScale(density, 2_000_000), 0f)
        }
    }

    @Test fun fractionalDensityMatchesHostPixelRounding() {
        val size = WidgetSize(164, 74)
        val scale = size.renderScale(2.625f, 2_000_000)
        assertEquals(WidgetSize(431, 194), size.rasterSize(scale))
        assertEquals(431 * 194, size.pixelCount(scale))
    }

    @Test fun roundedLayersStayWithinTheirAllocation() {
        for (size in listOf(slideViewport, WidgetSize(900, 44), WidgetSize(164, 74))) {
            for (budget in listOf(40_000, 83_500, 115_200, 230_400, 2_000_000)) {
                val scale = size.renderScale(4f, budget)
                assertTrue(size.pixelCount(scale) in 1..budget)
            }
        }
    }

    @Test fun slideResolutionFitsBothAxesWithoutStretching() {
        assertEquals(4f, slideViewport.slideScale(4f, 2_000_000), 0f)
        assertEquals(2f, WidgetSize(192, 180).slideScale(4f, 2_000_000), 0f)
        assertEquals(2f, WidgetSize(384, 52).slideScale(4f, 2_000_000), 0f)
    }

    @Test fun rotatingLayersStayWithinSharedBudget() {
        for (size in listOf(WidgetSize(900, 700), WidgetSize(384, 104), WidgetSize(100, 44))) {
            for (count in 1..8) {
                val budget = 720 * 1280
                val scale = size.slideScale(4f, budget / (count + 1))
                val text = slideViewport.pixelCount(scale) * count
                val background = size.pixelCount(size.renderScale(4f, budget - text))
                assertTrue(text > 0 && background > 0)
                assertTrue(text + background <= budget)
            }
        }
    }

    @Test fun lockPillFitsShortFramesAndHandlesMissingBounds() {
        assertEquals(61, lockPillHeight(NOW_BAR_HEIGHT, 99))
        assertEquals(36, lockPillHeight(NOW_BAR_HEIGHT, 36))
        assertEquals(45, lockPillHeight(45, 0))
        assertEquals(26, lockPillHeight(1, 99))
        assertEquals(90, lockPillHeight(120, 200))
    }

    @Test fun lockStarPlacementSurvivesMissingOptionsAfterBoot() {
        val saved = resolveLockWidget(HOME, true, false, 0, false)
        assertTrue(saved)
        assertTrue(resolveLockWidget(HOME, false, false, 0, saved))
        assertTrue(resolveLockWidget(0, false, false, 0, saved))
        assertFalse(resolveLockWidget(HOME, false, false, 0, false))
    }

    @Test fun explicitHostSignalsOverrideRememberedPlacement() {
        assertFalse(resolveLockWidget(HOME, true, true, 0, true))
        assertFalse(resolveLockWidget(HOME, true, false, 1, true))
        assertTrue(resolveLockWidget(LOCK, false, false, 0, false))
        assertTrue(resolveLockWidget(LOCK or HOME, true, true, 1, false))
    }

    @Test fun autoRespondsToEitherAxis() {
        assertFalse(WidgetSize(156, 78).expanded("Auto"))
        assertTrue(WidgetSize(244, 78).expanded("Auto"))
        assertTrue(WidgetSize(156, 177).expanded("Auto"))
        assertTrue(WidgetSize(334, 177).expanded("Auto"))
    }
    @Test fun explicitChoiceOverridesAuto() {
        assertFalse(WidgetSize(334, 177).expanded("Compact"))
        assertTrue(WidgetSize(156, 78).expanded("Expanded"))
    }
}
