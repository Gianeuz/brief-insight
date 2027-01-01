// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi.data.repository

import android.Manifest
import android.content.Context
import androidx.core.content.edit
import com.google.gson.JsonParser
import com.kakao.taxi.allowed
import com.kakao.taxi.data.model.BriefState
import com.kakao.taxi.data.model.NowBriefSummary
import com.kakao.taxi.data.model.NewsArticle
import com.kakao.taxi.data.model.WeatherData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

internal const val FIX_LIFETIME = 30 * 60_000L
internal const val SAVED_LIFETIME = 24 * 60 * 60_000L

internal data class WeatherPlace(
    val name: String, val latitude: Double, val longitude: Double,
    val cityId: String? = null, val fixedAt: Long = 0L
) {
    fun valid() = name.isNotBlank() && latitude in -90.0..90.0 && longitude in -180.0..180.0
    fun recent(now: Long, limit: Long) = fixedAt > 0 && now - fixedAt in 0 until limit
}

// A selected city never needs Android location permission. Keep just the active selection.
internal fun Context.manualCity(): WeatherPlace? {
    val saved = getSharedPreferences("brief", 0).getString("citySelection", null) ?: return null
    val fields = saved.split('|', limit = 4)
    if (fields.size != 4 || fields[0].isBlank()) return null
    return WeatherPlace(fields[3], fields[1].toDoubleOrNull() ?: return null,
        fields[2].toDoubleOrNull() ?: return null, fields[0]).takeIf { it.valid() }
}

internal fun Context.chooseWeatherPlace(city: WeatherPlace?) {
    require(city == null || (city.valid() && !city.cityId.isNullOrBlank()))
    getSharedPreferences("brief", 0).edit {
        if (city == null) remove("citySelection")
        else putString("citySelection", "${city.cityId}|${city.latitude}|${city.longitude}|${city.name}")
        // Never show the previous city's widget while the new forecast is loading.
        listOf("weather", "details", "skyCode", "sun", "alert", "alertUntil", "forecastTime", "forecastCity").forEach { remove(it) }
    }
}

internal fun Context.canShowForecast() = manualCity() != null || allowed(Manifest.permission.ACCESS_COARSE_LOCATION)

internal fun Context.widgetForecastAllowed(): Boolean =
    canShowForecast() && getSharedPreferences("brief", 0).getString("forecastCity", null) == manualCity()?.cityId

internal fun BriefState.forLocation(cityId: String?, enabled: Boolean): BriefState {
    if (enabled && !weather.defaultCity && weather.cityId == cityId) return this
    if (weatherAt == 0L && !weather.defaultCity && weather.forecast.isEmpty()) return this
    return copy(weather = WeatherData(), weatherAt = 0L, summary = NowBriefSummary(),
        summaryAt = 0L, lastUpdated = 0L)
}

internal fun cityResults(body: String): List<WeatherPlace> {
    val rows = JsonParser.parseString(body).asJsonObject.getAsJsonArray("results") ?: return emptyList()
    return rows.mapNotNull { row ->
        runCatching {
            val obj = row.asJsonObject
            fun text(key: String) = obj.get(key)?.takeIf { it.isJsonPrimitive }?.asString?.trim().orEmpty()
            val name = text("name")
            val id = text("id").toLongOrNull() ?: return@runCatching null
            if (name.isBlank() || id <= 0) return@runCatching null
            val label = listOf(name, text("admin1"), text("country")).filter { it.isNotBlank() }
                .distinct().joinToString(", ")
            WeatherPlace(label, obj.get("latitude").asDouble, obj.get("longitude").asDouble,
                id.toString()).takeIf { it.valid() }
        }.getOrNull()
    }.distinctBy { it.cityId }
}

// Search runs only after an explicit submit. Never log a search, coordinates or response.
internal suspend fun searchCities(query: String): List<WeatherPlace> = withContext(Dispatchers.IO) {
    val name = URLEncoder.encode(query.trim(), "UTF-8")
    val conn = URL("https://geocoding-api.open-meteo.com/v1/search?name=$name&count=10&language=en")
        .also { com.kakao.taxi.BriefControls.checkNetwork() }.openConnection() as HttpURLConnection
    try {
        conn.connectTimeout = 6000
        conn.readTimeout = 6000
        conn.instanceFollowRedirects = false
        check(conn.responseCode == 200)
        conn.inputStream.bufferedReader().use { cityResults(it.readText()) }
    } finally {
        conn.disconnect()
    }
}

internal fun localSummary(weather: WeatherData, news: List<NewsArticle>,
                          language: String?): NowBriefSummary {
    val conditions = if (weather.defaultCity || weather.forecast.isEmpty()) "" else
        "${weather.cityName} · ${kotlin.math.round(weather.temperature).toInt()}°C · ${weather.condition}"
    val headline = news.firstOrNull()?.let {
        val label = when (language) {
            "Filipino" -> "Pangunahing balita"
            "Taglish" -> "Top story ngayon"
            else -> "Top story"
        }
        "$label · ${it.title}"
    }.orEmpty()
    return NowBriefSummary(weatherSummary = conditions, newsSummary = headline,
        daySummary = listOf(conditions, headline).filter(String::isNotBlank).joinToString("\n"))
}
