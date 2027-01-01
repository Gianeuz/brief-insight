package com.kakao.taxi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BriefPagerTest {
    @Test fun onlyBriefPagesAreAvailable() {
        assertEquals(listOf("Today", "Weather", "News", "Vitals"), widgetPages)
        assertEquals(WidgetChoice("Classic", 0), WidgetChoice.read("Classic|4"))
    }

    @Test fun swipesLoopInBothDirections() {
        for (direction in listOf(1, -1)) {
            var position = BriefPager.middle(0)
            repeat(30) { step ->
                val next = position + direction
                assertTrue(next in 0 until BriefPager.size)
                position = BriefPager.recenter(next)
                assertEquals(BriefPager.page(next), BriefPager.page(position))
                assertEquals(Math.floorMod((step + 1) * direction, 4), BriefPager.page(position))
            }
        }
    }

    @Test fun shortcutsAndBackReachTheNearestCopy() {
        for (page in widgetPages.indices) {
            assertEquals(page, BriefPager.page(BriefPager.middle(page)))
            for (position in 1 until BriefPager.size - 1) {
                val target = BriefPager.nearest(position, page)
                assertEquals(page, BriefPager.page(target))
                if (BriefPager.page(position - 1) == page) assertEquals(position - 1, target)
                if (BriefPager.page(position + 1) == page) assertEquals(position + 1, target)
            }
        }
    }
}
