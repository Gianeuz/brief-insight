// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi.data.model

data class ForecastHour(val time: String, val degrees: Int, val code: Int, val daylight: Boolean, val startsAt: Long = 0L)

data class DayForecast(val date: String, val condition: String, val high: Int, val low: Int, val rain: Int?)

data class WeatherData(
    val tomorrow: DayForecast? = null,
    val sunriseAt: Long = 0L,
    val sunsetAt: Long = 0L,
    val forecast: List<ForecastHour> = emptyList(),
    val high: Int? = null,
    val low: Int? = null,
    val defaultCity: Boolean = false, // Identifies the legacy fallback in pre-1.3.10 snapshots.
    val cityId: String? = null,
    val lastKnown: Boolean = false,
    val nextSunEvent: String = "",
    val condition: String = "Clear",
    val temperature: Double = 0.0,
    val feelsLike: Double = 0.0,
    val humidity: Int = 0,
    val windSpeed: Double = 0.0,
    val cityName: String = "Unknown",
    val uvIndex: Int = 0,
    val visibility: Double = 10.0,
    val rainChance: Int = 0,
    val sunrise: String = "6:00 AM",
    val sunset: String = "6:00 PM",
    val airQualityIndex: Int = 0,       // AQI from Open-Meteo European AQI
    val airQualityLabel: String = "",   // "Good" / "Fair" / "Poor" / "Very Poor"
    val currentCode: Int? = null
)

data class NewsArticle(
    val title: String,
    val description: String,
    val source: String,
    val url: String,
    val publishedAt: String,
    val category: String = "General",
    val imageUrl: String? = null
)

data class MusicRecommendation(
    val title: String,
    val artist: String,
    val mood: String,
    val reason: String
)

data class DailyFocus(
    val goal: String = "",              // AI-generated single focus for the day
    val steps: String = "",            // Actionable micro-steps
    val completed: Boolean = false
)

// Only general, non-personal Gemini output is eligible for the brief cache.
data class GeneratedBrief(
    val title: String = "", val highlight: String = "", val plan: String = "",
    val outfit: String = "", val tomorrow: String = "", val edition: String = ""
)

data class NowBriefSummary(
    val greeting: String = "",
    val weatherSummary: String = "",
    val weatherAdvice: String = "",
    val daySummary: String = "",
    val newsSummary: String = "",
    val musicMood: String = "",
    val tip: String = "",
    val quote: String = "",
    val tips: List<String> = emptyList(),
    val music: MusicRecommendation? = null,
    val focus: DailyFocus? = null,
    val generated: GeneratedBrief? = null
)

data class BriefState(
    val summary: NowBriefSummary = NowBriefSummary(),
    val weather: WeatherData = WeatherData(),
    val news: List<NewsArticle> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val weatherAt: Long = 0L,
    val newsAt: Long = 0L,
    val summaryAt: Long = 0L,
    val lastUpdated: Long = 0L
)
