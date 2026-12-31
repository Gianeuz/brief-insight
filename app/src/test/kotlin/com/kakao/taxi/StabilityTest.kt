// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import com.kakao.taxi.data.repository.BriefCache
import com.kakao.taxi.data.repository.stepBaseline
import com.kakao.taxi.data.model.WeatherData
import com.kakao.taxi.data.model.ForecastHour
import java.nio.file.Files
import java.time.LocalDateTime
import org.junit.Assert.*
import org.junit.Test

class StabilityTest {
    private fun snapshot(raw: String) = Files.createTempDirectory("snapshot").toFile().let { dir ->
        try {
            dir.resolve("brief-v1.json").writeText(raw)
            BriefCache(dir).read()
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun invalidArticleCannotReachTheFeed() {
        assertNull(snapshot("""{"newsAt":12,"news":[null,{"title":"Missing URL"}]}"""))
    }

    @Test fun brokenForecastDoesNotDiscardGoodNews() {
        val restored = snapshot("""{"weatherAt":123,"weather":{"forecast":[null]},"newsAt":124,
            "news":[{"title":"Title","url":"https://example.org","source":"Source","publishedAt":"Today","description":""}]}""")!!
        assertEquals(0L, restored.weatherAt)
        assertEquals("Title", restored.news.single().title)
    }

    @Test fun weekdayGracePeriodCanFinishOnSaturday() {
        val friday = Routine(8, Trigger.Weekdays, minute = 23 * 60 + 59)
        assertTrue(friday.due(LocalDateTime.parse("2027-01-02T00:02")))
        assertFalse(friday.due(LocalDateTime.parse("2027-01-02T00:04")))
        assertFalse(friday.due(LocalDateTime.parse("2027-01-04T00:01")))
    }

    @Test fun unrelatedSuspensionsAndFloodControlAreNotAlerts() {
        assertFalse(matchesCoverage("Suspension of roadwork contracts", "", 1))
        assertFalse(matchesCoverage("Lawmakers question flood control budget", "", 2))
        assertTrue(matchesCoverage("Suspension of classes in Manila", "Manila", 1))
        assertTrue(matchesCoverage("Flood warning in Manila", "Manila", 2))
    }

    @Test fun midnightDoesNotCountStepsFromPreviousDays() {
        val start = stepBaseline("2026-12-31", "2027-01-01", 8000, 28000)
        assertEquals(28000L, start)
        assertEquals(35L, 28035L - stepBaseline("today", "today", start, 28035))
        assertEquals(0L, stepBaseline("today", "today", start, 12))
        assertEquals(220L, stepBaseline("today", "today", null, 220))
    }

    @Test fun delayedRoutineUsesScheduledDateToAvoidDuplicateNotifications() {
        val rule = Routine(1, minute = 1439)
        val whenDue = LocalDateTime.parse("2026-12-31T23:59")
        assertEquals(whenDue.toLocalDate(), rule.scheduledDate(whenDue.plusMinutes(3)))
        assertNull(rule.scheduledDate(whenDue.plusMinutes(5)))
        assertNull(rule.copy(enabled = false).scheduledDate(whenDue))
    }

    @Test fun malformedRoutineDoesNotBreakOtherReminders() {
        val valid = com.google.gson.Gson().toJson(Routine(42))
        val rows = """[null,{"id":1,"minute":1440},{"id":2,"trigger":"Unknown"},$valid,$valid]"""
        assertEquals(listOf(Routine(42)), decodeRoutines(rows))
        assertTrue(decodeRoutines("{bad").isEmpty())
    }

    @Test fun expiredStormNoLongerHidesLaterRain() {
        val hour = 3_600_000L
        val data = WeatherData(forecast = listOf(ForecastHour("3 PM", 27, 95, true, hour),
            ForecastHour("4 PM", 26, 61, true, hour * 2)))
        assertEquals(ForecastAlert("Storms near 3 PM", 2 * hour), data.forecastAlert(hour))
        assertEquals("Rain near 4 PM", data.outlook(hour * 2))
        assertEquals("", data.outlook(hour * 3))
    }

    @Test fun sunPositionUsesLocationTimesAndRejectsInvalidIntervals() {
        val data = WeatherData(sunriseAt = 1000L, sunsetAt = 7_201_000L)
        assertTrue(data.sunPosition(999)!!.night)
        assertEquals(0.5f, data.sunPosition(3_601_000L)!!.progress)
        assertEquals("1m until sunset", data.sunPosition(7_200_001L)!!.label)
        assertTrue(data.sunPosition(7_201_000L)!!.night)
        assertNull(data.copy(sunsetAt = 1000).sunPosition(1000))
    }

    @Test fun damagedArticlesDoNotPoisonRemainingNewsOrRestoreLoading() {
        val restored = snapshot("""{"isLoading":true,"newsAt":12,"news":[null,
            {"title":"Good","url":"https://example.org","source":"Source","publishedAt":"","description":""},
            {"title":"Bad","url":"file:///invalid"}]}""")!!
        assertFalse(restored.isLoading)
        assertEquals("Good", restored.news.single().title)
        assertEquals("General", restored.news.single().category)
    }
}
