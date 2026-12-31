// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi.data.repository

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.kakao.taxi.data.model.*
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** One private, versioned snapshot. Calendar, alarm and sensor values stay out of it. */
internal class BriefCache(directory: File) {
    private val file = File(directory, "brief-v1.json")
    private val gson = Gson()

    fun read(): BriefState? = runCatching {
        if (file.length() !in 1..MAX_BYTES) return null
        val raw = gson.fromJson(file.readText(), JsonObject::class.java)
        fun stamp(key: String) = runCatching { raw.get(key).asLong.coerceAtLeast(0L) }.getOrDefault(0L)
        // Gson can restore nulls into Kotlin non-null fields. Validate each section independently.
        val weatherAt = stamp("weatherAt")
        val weather = runCatching {
            val w = gson.fromJson(raw.get("weather"), WeatherData::class.java)
            require(weatherAt > 0 && w.forecast.isNotEmpty() && w.temperature.isFinite())
            w.copy(forecast = w.forecast.map { it.copy() }, tomorrow = w.tomorrow?.copy())
        }.getOrNull()
        val newsAt = stamp("newsAt")
        val rows = raw.get("news")?.takeIf { it.isJsonArray }?.asJsonArray
        val news = if (newsAt == 0L || rows == null) emptyList() else rows.mapNotNull { row ->
            runCatching {
                val fields = row.asJsonObject
                fun text(key: String) = fields.get(key)?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
                val title = text("title")
                val url = text("url")
                require(title.isNotBlank() && (url.startsWith("https://") || url.startsWith("http://")))
                NewsArticle(title, text("description"), text("source"), url, text("publishedAt"),
                    text("category").ifBlank { "General" }, text("imageUrl").ifBlank { null })
            }.getOrNull()
        }
        if (weather == null && news.isEmpty()) return null
        val complete = (weatherAt == 0L || weather != null) && (newsAt == 0L || news.isNotEmpty() && news.size == rows?.size())
        val summary = if (!complete) null else runCatching {
            val s = gson.fromJson(raw.get("summary"), NowBriefSummary::class.java)
            s.copy(tips = s.tips.filterNotNull(), music = s.music?.copy(), focus = s.focus?.copy(),
                generated = s.generated?.copy())
        }.getOrNull()
        BriefState(weather = weather ?: WeatherData(), weatherAt = if (weather == null) 0 else weatherAt,
            news = news, newsAt = if (news.isEmpty()) 0 else newsAt,
            summary = summary ?: NowBriefSummary(), summaryAt = if (summary == null) 0 else stamp("summaryAt"),
            lastUpdated = if (complete && summary != null) stamp("lastUpdated") else 0)
    }.getOrNull()

    fun write(state: BriefState) {
        if (state.weatherAt == 0L && state.newsAt == 0L) return
        val tmp = File(file.parentFile, file.name + ".tmp")
        try {
            val bytes = gson.toJson(state.copy(isLoading = false, error = null)).toByteArray()
            if (bytes.size > MAX_BYTES) return
            tmp.writeBytes(bytes)
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING)
        } catch (_: java.io.IOException) {
            tmp.delete()
        }
    }

    private companion object { const val MAX_BYTES = 2_000_000L }
}
