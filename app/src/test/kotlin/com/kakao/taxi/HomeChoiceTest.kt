// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import com.kakao.taxi.service.BriefArt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class HomeChoiceTest {
    @Test fun existingLayoutsArePreserved() {
        for (layout in listOf("Original", "Classic", "Compact", "Expanded", "Auto")) {
            assertEquals(layout, HomeChoice.fromSaved(layout, null).layout)
        }
    }

    @Test fun freshInstallStartsWithOriginalAndOffersAutoForLandscape() {
        val choice = HomeChoice.fromSaved(null, null)
        assertEquals("Original", choice.layout)
        assertEquals("Auto", choice.copy(original = false).layout)
    }

    @Test fun switchingBackRestoresTheLastLandscapeSize() {
        val original = HomeChoice.fromSaved("Original", "Expanded")
        assertEquals("Original", original.layout)
        assertEquals("Expanded", original.copy(original = false).layout)

        val classic = HomeChoice.fromSaved("Classic", "Compact")
        assertTrue(classic.original && classic.classicIcon)
        assertEquals("Classic", classic.layout)
        assertEquals("Compact", classic.copy(original = false).layout)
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
        assertEquals(epoch(31, 21), nextBriefPeriodMillis(at(31, 18, 45)))
        assertEquals(
            ZonedDateTime.of(2027, 1, 1, 4, 0, 0, 0, zone).toInstant().toEpochMilli(),
            nextBriefPeriodMillis(at(31, 22, 15))
        )

        assertEquals(R.drawable.brief_home_morning, BriefArt.atHour(8).homeArtwork())
        assertEquals(R.drawable.brief_home_afternoon, BriefArt.atHour(13).homeArtwork())
        assertEquals(R.drawable.brief_home_evening, BriefArt.atHour(19).homeArtwork())
        assertEquals(R.drawable.brief_home, BriefArt.atHour(23).homeArtwork())
    }
}
