// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import com.google.gson.JsonParser
import com.kakao.taxi.data.model.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime

class GeminiBriefTest {
    private val event = TodayEvent(456, "Private title", 300, 400, "9 AM", "Secret location")
    private val signals = Signals(battery = 25, earlyAlarm = "5 AM", steps = 777)
    private fun facts(sharing: Sharing, daily: DailyActivity = DailyActivity(1234, 14, 58)) =
        personalFacts(sharing, daily, 2000, signals, listOf(event.copy(begin = 2), event), listOf(event), 100)

    @Test fun noSharingByDefault() {
        assertTrue(facts(AiOptions().sharing).isEmpty())
    }

    @Test fun calendarOnlySharesTimingAndCounts() {
        val calendar = facts(Sharing(calendar = true))
        assertEquals(mapOf("nextStart" to "9 AM", "upcomingCount" to 1,
            "tomorrowStart" to "9 AM", "tomorrowCount" to 1), calendar)
        val prompt = insightPrompt(WritingStyle(), emptyMap(), calendar)
        for (privateText in listOf(event.title, event.place, "5 AM", "1234", "777")) {
            assertFalse(prompt.contains(privateText))
        }
    }

    @Test fun plannerMatchesOnlyCalendarEventsAtTheOriginalStartTime() {
        val json = JsonParser.parseString("""{"plan":"Start at 9 AM."}""").asJsonObject
        val plan = personalCards(json, facts(Sharing(calendar = true)))
        val simultaneous = event.copy(id = 457, title = "Second task")
        val later = event.copy(begin = 500, end = 600, time = "10 AM")
        val events = listOf(event.copy(time = null), event, simultaneous, later)
        assertEquals(listOf(event, simultaneous), plan.plannedEvents(events, 100))
        assertTrue(plan.plannedEvents(events, 400).isEmpty())
        assertTrue(plan.plannedEvents(listOf(later), 100).isEmpty())
        assertTrue(plan.plannedEvents(null, 100).isEmpty())
        assertTrue(personalCards(json, emptyMap()).plannedEvents(events, 100).isEmpty())
    }

    @Test fun activityDoesNotShareEstimatesOrOtherSignals() {
        assertEquals(mapOf<String, Any>("steps" to 9010, "stepsRemaining" to 0, "stepGoal" to 8000, "yesterdaySteps" to 2000L),
            facts(Sharing(activity = true), DailyActivity(9010)))
        assertTrue(facts(Sharing(activity = true), DailyActivity()).isEmpty())
        val activity = facts(Sharing(activity = true))
        assertEquals(6766, activity["stepsRemaining"])
        assertEquals(14, activity["exerciseMinutes"])
        assertEquals(58, activity["activeKcal"])
    }

    @Test fun batteryOnlyAndMissingResponseFields() {
        val battery = facts(Sharing(battery = true))
        assertEquals(mapOf("batteryPercent" to 25, "charging" to false), battery)
        val json = JsonParser.parseString("""{"plan":" Ready ","activity":"made up","battery":"Charge",
            "tomorrow":"made up","highlight":{},"highlightTitle":null}""").asJsonObject
        assertEquals(PersonalCards("", "", "Ready", "", "", "Charge"), personalCards(json, battery))
        assertTrue(personalCards(json, emptyMap()).battery.isBlank())
    }

    @Test fun weatherIncludesOnlyCurrentForecastAndCorrectEdition() {
        val now = LocalDateTime.parse("2026-12-31T08:00")
        val weather = WeatherData(forecast = listOf(ForecastHour("2 PM", 30, 61, true)),
            tomorrow = DayForecast("2027-01-01", "Clear", 32, 20, 0))
        val facts = weatherFacts(weather, now)
        assertEquals("Rain near 2 PM", facts["outlook"])
        assertEquals("Morning planner", facts["edition"])
        assertEquals(weather.tomorrow, facts["tomorrow"])
        assertFalse("tomorrow" in weatherFacts(weather, now.plusDays(1)))
        assertFalse("city" in weatherFacts(weather.copy(defaultCity = true), now))
        assertEquals("Afternoon plan", periodAt(12))
        assertEquals("Evening recap", periodAt(17))
    }

    @Test fun explainerUsesSelectedStyleAndOnlyArticleText() {
        val story = NewsArticle("Headline", "Sample excerpt", "Source", "https://example.com/tracking", "Today")
        val prompt = explanationPrompt(WritingStyle("Taglish", "Casual", "Short"), story)
        for (text in listOf("Taglish", "Casual", "one short sentence", "Headline", "Sample excerpt"))
            assertTrue(prompt.contains(text))
        assertFalse(prompt.contains(story.url))
        assertNotEquals(prompt, explanationPrompt(WritingStyle(), story))
    }

    @Test fun cacheIsBoundedAndExpiresWithoutExtendingOnRead() {
        val cache = AnswerCache<String>(2)
        cache.put("A", "first", 0)
        assertEquals("first", cache.get("A", 1_799_999))
        assertNull(cache.get("A", 1_800_000))
        cache.put("B", "second", 2_000_000)
        cache.put("C", "third", 2_000_000)
        cache.put("D", "fourth", 2_000_000)
        assertNull(cache.get("B", 2_000_001))
        assertEquals("fourth", cache.get("D", 2_000_001))
        cache.clear()
        assertNull(cache.get("D", 2_000_002))
    }
}
