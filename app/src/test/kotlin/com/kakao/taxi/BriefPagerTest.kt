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

    @Test fun headerStaysFixedBetweenDetailPagesInBothDirections() {
        for (page in 1..2) {
            val start = BriefPager.middle(page)
            for (fraction in listOf(0f, .25f, .5f)) {
                assertEquals(0f, BriefPager.headerOffset(start, fraction), 0f)
                assertEquals(0f, BriefPager.headerOffset(start + 1, -fraction), 0f)
            }
        }
    }

    @Test fun headerIsOffscreenOnlyOnTodayAfterSwipesSettle() {
        for (position in 0 until BriefPager.size) {
            val expected = if (BriefPager.page(position) == 0) 1f else 0f
            assertEquals(expected, BriefPager.headerOffset(position, 0f), 0f)
        }
    }

    @Test fun headerMovesWithDetailPageAtBothEdgesOfToday() {
        val today = BriefPager.middle(0)
        for (direction in listOf(-1, 1)) {
            assertEquals(direction * .75f, BriefPager.headerOffset(today, direction * .25f), 0f)
            assertEquals(direction * .25f, BriefPager.headerOffset(today + direction, -direction * .25f), 0f)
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
