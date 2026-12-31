// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import com.kakao.taxi.data.model.BriefState
import com.kakao.taxi.data.model.ForecastHour
import com.kakao.taxi.data.model.WeatherData
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class ContextUpdatesTest {
    private val now = 1_800_000_000_000L
    private val minute = 60_000L
    private fun forecast(offset: Int, code: Int = 61) = BriefState(weatherAt = now,
        weather = WeatherData(forecast = listOf(ForecastHour("1 AM", 24, code, false, now + offset * minute))))

    @Test fun rainUsesOnlyOverlappingHours() {
        val begin = now + 90 * minute
        fun buffer(offset: Int) = forecast(offset).tripBuffer(now, begin, 30, 10)
        assertEquals(0, buffer(0))
        assertEquals(10, buffer(60))
        assertEquals(0, buffer(90))
        assertEquals(10, forecast(60, 95).tripBuffer(now, begin, 30, 10))
        assertEquals(0, forecast(60, 2).tripBuffer(now, begin, 30, 10))
    }

    @Test fun noAdjustmentForStaleMissingOrDisabledForecast() {
        val begin = now + 30 * minute
        val wet = forecast(0)
        assertEquals(0, wet.tripBuffer(now, begin, 30, 0))
        assertEquals(0, wet.tripBuffer(now, begin, 30, 100))
        assertEquals(0, wet.copy(weatherAt = now - 91 * minute).tripBuffer(now, begin, 30, 10))
        assertEquals(0, wet.copy(weather = wet.weather.copy(defaultCity = true)).tripBuffer(now, begin, 30, 10))
        assertEquals(0, BriefState().tripBuffer(now, begin, 30, 10))
        assertEquals(0, forecast(-70).tripBuffer(now, begin, 30, 10))
    }

    @Test fun extraMinutesMoveDepartureWindowEarlier() {
        val event = TodayEvent(3, "Trip", now + 40 * minute, now + 50 * minute, "1 AM", "Office")
        val buffer = forecast(0).tripBuffer(now, event.begin, 30, 10)
        assertTrue(departures(listOf(event), now, 30).isEmpty())
        assertEquals(listOf(event), departures(listOf(event, event), now, 30 + buffer))
    }

    @Test fun remindersOmitTitlesAndSkipCompletedAndFutureTasks() {
        val day = LocalDate.of(2027, 1, 1)
        val task = ChecklistItem("Private", day, 0, 1)
        val ignored = listOf(task.copy(progress = 1), task.copy(date = day.plusDays(1)))
        assertNull(ignored.dueReminder(day))
        assertEquals("1 overdue · 1 due today", (ignored + task + task.copy(date = day.minusDays(1))).dueReminder(day))
    }

    @Test fun widgetChoicesUseSafeDefaultsAndIndependentTargets() {
        val choice = WidgetChoice("Tasks", 3)
        assertEquals(choice, WidgetChoice.read(choice.encode()))
        assertEquals("Tasks", choice.resolved("Weather"))
        assertEquals("Weather", WidgetChoice.read(null).resolved("Weather"))
        assertEquals(WidgetChoice("Default", 0), WidgetChoice.read("Invalid|5"))
        assertEquals(0, WidgetChoice.read("Overview|-1").page)
    }

    @Test fun coverageIsLocalLiteralAndTopicSpecific() {
        assertTrue(matchesCoverage("#WalangPasok in Quezon City", " quezon ", 1))
        assertFalse(matchesCoverage("Fuel prices in Manila", "Cebu", 3))
        assertFalse(matchesCoverage("Flood updates in Manila", ".*", 2))
        assertFalse(matchesCoverage("Classes suspended in Cebu", "Cebu", 3))
        assertTrue(matchesCoverage("PAGASA rainfall forecast", "", 2))
        assertTrue(matchesCoverage("Oil prices rise", "", 0))
    }

    @Test fun expiredOfficialReportsAreNeverDisplayedAsCurrent() {
        val report = PublicReport("sample", now)
        assertTrue(report.fresh(now + 29 * minute))
        assertFalse(report.fresh(now + 30 * minute))
        assertFalse(report.status(now + 31 * minute).contains("sample"))
        assertTrue(report.copy(failed = true).status(now).contains("Saved"))
        assertFalse(PublicReport(null, now).fresh(now))
    }
}
