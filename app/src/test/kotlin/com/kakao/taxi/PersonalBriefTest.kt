// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class PersonalBriefTest {
    @Test fun scheduledWindowsRespectWeekendsAndDisabledRules() {
        val rule = Routine(1, Trigger.Weekdays)
        val monday = LocalDateTime.parse("2026-12-28T07:00")
        assertTrue(rule.due(monday.plusMinutes(4)))
        assertFalse(rule.due(monday.minusDays(1)))
        assertFalse(rule.due(monday.plusMinutes(5)))
        assertFalse(rule.copy(enabled = false).due(monday))
        assertFalse(rule.copy(trigger = Trigger.Battery).due(monday))
    }

    @Test fun onlyUpcomingPhysicalAppointmentsTrigger() {
        val start = 2_000_000L
        val trip = TodayEvent(1, "Visit", start, start + 60000, "3 PM", "Makati")
        val items = listOf(trip, trip, trip.copy(id = 2, place = "Zoom"),
            trip.copy(id = 3, place = "https://example.org"), trip.copy(id = 4, time = null))
        assertTrue(departures(items, start - 1800001, 30).isEmpty())
        assertEquals(listOf(trip), departures(items, start - 1800000, 30))
        assertTrue(departures(items, start, 30).isEmpty())
    }

    @Test fun missingDaysAreNotZeros() {
        val day = LocalDate.of(2026, 12, 28)
        val lines = weeklyLines(listOf(DayStats(day, 8000, 420, 6), DayStats(day.plusDays(1), null, null, null)))
        assertTrue(lines.any { "1 of 1" in it })
        assertTrue(lines.any { "7h 0m" in it })
        assertTrue(weeklyLines(emptyList()).isEmpty())
    }

    @Test fun updatesFailClosedWhenMarkupChanges() {
        assertNull(bulletinLabel("Unavailable"))
        assertNull(oilLabel("<h2>Oil Monitor</h2>"))
        assertEquals("Oil Monitor 14 December", oilLabel("<span>Oil Monitor 14 December</span>"))
        assertEquals("Tropical Cyclone Bulletin No. 2", bulletinLabel("article-content<h3>Tropical Cyclone Bulletin No. 2</h3>"))
    }

    @Test fun breaksSpanYearAndWeekend() {
        assertEquals(5, holidayBreak(LocalDate.parse("2026-12-30")))
        assertEquals(3, holidayBreak(LocalDate.parse("2027-08-30")))
        assertEquals(0, holidayBreak(LocalDate.parse("2027-01-05")))
    }
}
