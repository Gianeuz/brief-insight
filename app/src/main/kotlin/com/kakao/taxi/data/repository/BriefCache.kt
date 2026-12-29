// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi.data.repository

import com.google.gson.Gson
import com.kakao.taxi.data.model.BriefState
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** One private, versioned snapshot. Calendar, alarm and sensor values stay out of it. */
internal class BriefCache(directory: File) {
    private val file = File(directory, "brief-v1.json")
    private val gson = Gson()

    fun read(): BriefState? = runCatching {
        if (file.length() !in 1..MAX_BYTES) return null
        gson.fromJson(file.readText(), BriefState::class.java)?.takeIf {
            it.weatherAt > 0 && it.weather.forecast.isNotEmpty() || it.newsAt > 0 && it.news.isNotEmpty()
        }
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
