// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import com.kakao.taxi.data.model.*
import com.kakao.taxi.data.repository.BriefCache
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.nio.file.Files

class SmartBriefTest {
    private val weather = WeatherData(
        forecast = listOf(ForecastHour("3 PM", 30, 61, true), ForecastHour("4 PM", 27, 95, true)),
        tomorrow = DayForecast("2027-01-01", "Overcast", 30, 20, 40)
    )

    @Test fun stormsOutrankRainAndBattery() {
        val highlights = Signals(weather.outlook(), 9, eventTime = "4 PM", soon = true).highlights()
        assertEquals(listOf(SlideKind.Alert, SlideKind.Battery, SlideKind.Events), highlights.map { it.source })
        assertEquals("Storms near 4 PM", highlights.first().slide.subtitle)
    }

    @Test fun chargingAndUnavailableSignalsAreQuiet() {
        assertTrue(Signals(battery = 3, charging = true, steps = 6999).highlights().isEmpty())
        assertTrue(Signals().highlights().isEmpty())
        assertEquals("Goal reached", Signals(steps = 8000).highlights().single().slide.title)
    }

    @Test fun greetingAndHighlightStillRotateWithoutLiveSignals() {
        val highlights = Signals().highlights()
        val cards = listOf(
            SlideKind.Greeting to Slide("Morning brief"),
            SlideKind.Highlight to widgetHighlight(highlights)
        )
        assertEquals(Slide("Now Brief", "Get today’s highlight"), cards.last().second)
        assertEquals(cards, rotateCards(cards, highlights, smart = true))
        assertEquals(cards, rotateCards(cards, highlights, smart = false))
    }

    @Test fun liveHighlightReplacesWidgetPrompt() {
        val highlights = Signals(battery = 10, eventTime = "4 PM").highlights()
        assertEquals(Slide("Charge soon", "10% battery left"), widgetHighlight(highlights))
    }

    @Test fun smartRotationPromotesUrgentCardAndPreservesManualMode() {
        val highlights = Signals(battery = 12).highlights()
        val cards = listOf(SlideKind.Greeting to Slide("Hi"), SlideKind.Weather to Slide("Clear"),
            SlideKind.Battery to Slide("12%"), SlideKind.Highlight to highlights.single().slide)
        assertEquals(cards, rotateCards(cards, highlights, false))
        assertEquals(listOf(cards[3], cards[0], cards[1]), rotateCards(cards, highlights, true))
        assertEquals(cards[2], rotateCards(cards.take(3), highlights, true).first())
    }

    @Test fun previewChecksLocalDateAcrossYearBoundary() {
        val day = LocalDate.of(2026, 12, 31)
        assertEquals(weather.tomorrow, weather.preview(day))
        assertNull(weather.preview(day.plusDays(1)))
        assertNull(weather.copy(defaultCity = true).preview(day))
    }

    @Test fun snapshotSurvivesRestartWithoutTransientState() {
        val directory = Files.createTempDirectory("brief").toFile()
        try {
            val state = BriefState(weather = weather, weatherAt = 123, newsAt = 124,
                news = listOf(NewsArticle("Headline", "Story", "Source", "https://example.org", "Today")),
                summary = NowBriefSummary(daySummary = "Hello", focus = DailyFocus("Walk")),
                summaryAt = 125, lastUpdated = 125)
            val cache = BriefCache(directory)
            assertNull(cache.read())
            cache.write(state.copy(error = "Unavailable", isLoading = true))
            cache.write(BriefState())
            assertEquals(state, BriefCache(directory).read())
            directory.listFiles()!!.single().writeText("{corrupt")
            assertNull(cache.read())
        } finally {
            directory.deleteRecursively()
        }
    }
}
