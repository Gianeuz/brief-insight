// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class TodayInsightsTest {
    private val today = LocalDate.of(2027, 1, 1)
    private fun task(offset: Long, done: Int = 0) = ChecklistItem("Private", today.plusDays(offset), done, 1)

    @Test fun orderUsesOriginalIndexesForIdenticalTasks() {
        val tasks = listOf(task(0, 1), task(1), task(-1), task(-1), task(0))
        assertEquals(listOf(2, 3, 4, 1, 0), tasks.taskOrder())
        assertTrue(tasks.taskHint(today, null).startsWith("2 overdue"))
        assertTrue(tasks.taskHint(today, 30).contains("30 min"))
        assertFalse(tasks.taskHint(today, 31).contains("event"))
    }

    @Test fun dueDatesRollOverAndTitlesStayOutOfCounts() {
        val tasks = listOf(task(0), task(1), task(-6, 1), task(-7))
        assertEquals("Tasks · 1 of 2 due in the last 7 days are complete", tasks.weeklyTasks(today))
        assertEquals("Tasks · 0 of 2 due in the last 7 days are complete", tasks.weeklyTasks(today.plusDays(1)))
        assertFalse(checklistFacts(Insight.Tasks, tasks, today).toString().contains("Private"))
        assertTrue(listOf(task(0)).taskHint(today.plusDays(1), null).contains("overdue"))
        assertNull(listOf(task(1)).weeklyTasks(today))
    }

    @Test fun trendsExcludePartialDaysAndPairWeekdaysIndependently() {
        val recent = (1L..3L).map { DayStats(today.minusDays(it), 100, 410, null) }
        val previous = recent.map { it.copy(day = it.day.minusDays(7), steps = 0, sleep = 420) }
        val noise = listOf(DayStats(today, 99999, 9999, null), DayStats(today.minusDays(6), 1, null, null))
        val lines = weeklyComparisons(recent + previous + noise, today)
        assertTrue(lines.first().contains("+100 steps"))
        assertTrue(lines.last().contains("-10 min"))
        assertTrue(weeklyComparisons(recent + previous.drop(1) + noise, today).isEmpty())
        assertEquals(1, weeklyComparisons(recent + previous.map { it.copy(steps = null) }, today).size)
    }

    @Test fun dailyHighlightsSkipDaylightButKeepWeatherAlerts() {
        for (sun in listOf("Sunrise at 6:20 am", "Sunset at 5:38 pm")) {
            val signals = Signals(sun = sun)
            assertEquals(0, signals.dailyHighlights("day", "A", null).size)
            val rain = signals.copy(outlook = "Rain near 3 PM")
            assertEquals(SlideKind.Alert, rain.dailyHighlights("day", "A", null).single().fact.source)
        }
    }

    @Test fun dismissalsSurviveMinorChangesButNotEscalations() {
        fun battery(level: Int, scope: String = "morning") =
            Signals(battery = level).dailyHighlights(scope, "", null).single().id
        assertEquals(battery(19), battery(11))
        assertNotEquals(battery(11), battery(10))
        assertNotEquals(battery(11), battery(11, "midday"))
        val rain = Signals(outlook = "Rain near 3 PM")
        fun Signals.key(city: String) = dailyHighlights("morning", city, null).single().id
        assertNotEquals(rain.key("A"), rain.key("B"))
        assertNotEquals(rain.key("A"), rain.copy(outlook = "Storms near 3 PM").key("A"))
    }

    @Test fun newEventsAndUrgentEventsResurface() {
        val event = TodayEvent(5, "Private", 100, 200, "9 AM")
        val signals = Signals(eventTime = event.time)
        val item = signals.dailyHighlights("day", "", event).single()
        assertEquals(event, item.event)
        assertFalse(item.id.contains("Private"))
        assertNotEquals(item.id, signals.copy(soon = true).dailyHighlights("day", "", event).single().id)
        assertNotEquals(item.id, signals.dailyHighlights("day", "", event.copy(id = 8)).single().id)
    }

    @Test fun upgradePreservesSavedOrderAndAddsTasksOnce() {
        val layout = FeedLayout.decode("News,Calendar,Weather|Weather|News|true", Edition.Morning)
        assertEquals(listOf(FeedCard.News, FeedCard.Calendar), layout.visible.take(2))
        assertEquals(1, layout.visible.count { it == FeedCard.Tasks })
        assertTrue(layout.compact)
    }
}
