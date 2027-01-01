// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import com.kakao.taxi.service.BriefArt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class HomeChoiceTest {
    @Test fun removedLayoutsFallBackToOriginalAndKeepTapAction() {
        assertEquals("Original", HomeChoice.fromSaved(null).layout)
        for (layout in listOf("Compact", "Expanded", "Auto", "Landscape")) {
            assertEquals("Original", HomeChoice.fromSaved(layout).layout)
            assertEquals(WidgetChoice("Original", 3), WidgetChoice.read("$layout|3"))
            assertTrue(layout !in widgetModes)
        }
    }

    @Test fun eitherStyleCanStartRotationAndRemainSelectedWhenPaused() {
        for (first in listOf("Original", "Classic")) {
            val single = HomeChoice.fromSaved(first)
            assertEquals(single, single.toggle(first))
            val both = single.toggle(single.other)
            assertEquals("Rotate", both.layout)
            assertEquals(both, HomeChoice.fromSaved(first, true, true))
            val paused = both.copy(rotate = false)
            assertEquals(first, paused.layout)
            assertTrue(paused.both)
            assertEquals(single, paused.toggle(single.other))
            assertEquals(HomeChoice(single.other), both.toggle(first))
        }
    }

    @Test fun intervalSurvivesPausingAndReselectingStyles() {
        val choice = HomeChoice.fromSaved("Classic", true, true, 17)
        assertEquals(17000, choice.intervalMillis)
        assertEquals(17, choice.copy(rotate = false).seconds)
        assertEquals(choice, choice.toggle("Original").toggle("Original"))
        assertEquals(17, choice.toggle("Classic").seconds)
    }

    @Test fun intervalDefaultsAndBounds() {
        assertEquals(10000, HomeChoice.fromSaved(null).intervalMillis)
        assertEquals(1000, HomeChoice.fromSaved(null, seconds = 1).intervalMillis)
        assertEquals(60000, HomeChoice.fromSaved(null, seconds = 60).intervalMillis)
        for (invalid in listOf(-1, 0, 61, Int.MAX_VALUE)) {
            assertEquals(10, HomeChoice.fromSaved(null, seconds = invalid).seconds)
        }
    }

    @Test fun rotationSupportsDefaultsAndIndividualOverrides() {
        assertEquals("Rotate", WidgetChoice.read(null).resolved("Rotate"))
        assertEquals("Original", WidgetChoice.read("Original|0").resolved("Rotate"))
        assertEquals("Rotate", WidgetChoice.read("Rotate|2").resolved("Original"))
        assertEquals("Rotate|2", WidgetChoice.read("Rotate|2").encode())
    }

    @Test fun classicWidgetModeRoundTripsForIndividualWidgets() {
        val choice = WidgetChoice.read("Classic|1")
        assertEquals("Classic", choice.resolved("Original"))
        assertEquals(1, choice.page)
        assertEquals("Classic|1", choice.encode())
    }

    @Test fun periodSyncScheduleTargetsExactNextTimeOfDayBoundary() {
        val zone = ZoneId.of("Asia/Manila")
        fun at(day: Int, hour: Int, min: Int) = ZonedDateTime.of(2026, 12, day, hour, min, 0, 0, zone)
        fun epoch(day: Int, hour: Int) = at(day, hour, 0).toInstant().toEpochMilli()

        assertEquals(epoch(31, 4), nextBriefPeriodMillis(at(31, 1, 30)))
        assertEquals(epoch(31, 12), nextBriefPeriodMillis(at(31, 4, 0)))
        assertEquals(epoch(31, 17), nextBriefPeriodMillis(at(31, 13, 10)))
        assertEquals(epoch(31, 22), nextBriefPeriodMillis(at(31, 21, 59)))
        assertEquals(
            ZonedDateTime.of(2027, 1, 1, 4, 0, 0, 0, zone).toInstant().toEpochMilli(),
            nextBriefPeriodMillis(at(31, 22, 0))
        )

        assertEquals(R.drawable.brief_home_morning, BriefArt.atHour(8).homeArtwork())
        assertEquals(R.drawable.brief_home_afternoon, BriefArt.atHour(13).homeArtwork())
        assertEquals(R.drawable.brief_home_evening, BriefArt.atHour(19).homeArtwork())
        assertEquals(R.drawable.brief_home, BriefArt.atHour(23).homeArtwork())
    }
}
