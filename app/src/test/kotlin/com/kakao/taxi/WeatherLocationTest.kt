// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import com.kakao.taxi.data.model.*
import com.kakao.taxi.data.repository.*
import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files

class WeatherLocationTest {
    private val news = listOf(NewsArticle("City sports day", "", "News", "https://example.org", "Today"))
    private val weather = WeatherData(cityName = "Cebu", temperature = 27.0,
        forecast = listOf(ForecastHour("1 PM", 27, 1, true)))
    private val cached = BriefState(weather = weather, weatherAt = 123L, news = news, newsAt = 122L,
        summary = NowBriefSummary(daySummary = "Cebu"), summaryAt = 124L, lastUpdated = 124L)

    @Test fun freshFixAndLastKnownHaveSeparateDeadlines() {
        val place = WeatherPlace("Cebu", 10.3, 123.9, fixedAt = 100L)
        assertTrue(place.recent(100L, FIX_LIFETIME))
        assertFalse(place.recent(99L, FIX_LIFETIME))
        assertFalse(place.copy(fixedAt = 0L).recent(100L, FIX_LIFETIME))
        assertTrue(place.recent(99L + FIX_LIFETIME, FIX_LIFETIME))
        assertFalse(place.recent(100L + FIX_LIFETIME, FIX_LIFETIME))
        assertTrue(place.recent(100L + FIX_LIFETIME, SAVED_LIFETIME))
        assertFalse(place.recent(100L + SAVED_LIFETIME, SAVED_LIFETIME))
    }

    @Test fun resultsDisambiguateNamesAndRejectInvalidRecords() {
        val cities = cityResults("""{"results":[
            {"id":1,"name":"San Jose","admin1":"Antique","country":"Philippines","latitude":10,"longitude":122},
            {"id":2,"name":"San Jose","admin1":"California","country":"United States","latitude":37,"longitude":-121},
            {"id":1,"name":"Duplicate","latitude":10,"longitude":122},
            {"id":3,"name":"Bad","latitude":91,"longitude":121},
            {"name":"Missing fields"}
        ]}""")
        assertEquals(listOf("1", "2"), cities.map { it.cityId })
        assertEquals("San Jose, Antique, Philippines", cities.first().name)
        assertTrue(cityResults("""{"generationtime_ms":0.2}""").isEmpty())
    }

    @Test fun permissionLossAndLegacyFallbackKeepHeadlinesOnly() {
        for (result in listOf(cached.forLocation(null, false),
            cached.copy(weather = weather.copy(defaultCity = true)).forLocation(null, true),
            cached.forLocation("1", true))) {
            assertTrue(result.weather.forecast.isEmpty())
            assertEquals(0L, result.weatherAt)
            assertEquals(0L, result.lastUpdated)
            assertEquals(NowBriefSummary(), result.summary)
            assertEquals(news, result.news)
            assertEquals(122L, result.newsAt)
        }
        assertEquals(cached, cached.forLocation(null, true))
    }

    @Test fun offlineRestartKeepsOnlySelectedCity() {
        val dir = Files.createTempDirectory("city-cache").toFile()
        try {
            val snapshot = cached.copy(weather = weather.copy(cityId = "1"))
            BriefCache(dir).write(snapshot)
            val restored = BriefCache(dir).read()!!
            assertEquals(snapshot, restored.forLocation("1", true))
            assertEquals(news, restored.forLocation("2", true).news)
            assertEquals(0L, restored.forLocation("2", true).weatherAt)
            assertEquals(0L, restored.forLocation(null, true).weatherAt)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun partialSummaryUsesOnlyAvailableFacts() {
        val headlines = localSummary(WeatherData(), news, "English")
        assertTrue(headlines.daySummary.contains(news.first().title))
        assertTrue(headlines.weatherSummary.isBlank())
        assertFalse(headlines.daySummary.contains("0°C"))
        val forecast = localSummary(weather, emptyList(), null)
        assertTrue(forecast.daySummary.contains("Cebu"))
        assertTrue(forecast.daySummary.contains("27°C"))
        assertTrue(forecast.newsSummary.isBlank())
        assertTrue(localSummary(weather.copy(defaultCity = true), emptyList(), null).daySummary.isBlank())
    }
}
