// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import com.kakao.taxi.data.model.WeatherData
import java.time.LocalDate

internal data class ForecastAlert(val label: String, val expires: Long = Long.MAX_VALUE)

internal fun WeatherData.outlook(now: Long = System.currentTimeMillis()) = forecastAlert(now).label

internal fun WeatherData.forecastAlert(now: Long): ForecastAlert {
    val remaining = forecast.filter { it.startsAt == 0L || it.startsAt > now - 3_600_000L }
    val storm = remaining.firstOrNull { it.code in 95..99 }
    val rain = remaining.firstOrNull { it.code in 51..67 || it.code in 80..82 }
    val hour = storm ?: rain
    if (hour == null) return ForecastAlert(if (rainChance >= 60) "$rainChance% chance of rain" else "")
    val label = if (storm != null) "Storms near ${hour.time}" else "Rain near ${hour.time}"
    return ForecastAlert(label, if (hour.startsAt > 0) hour.startsAt + 3_600_000L else Long.MAX_VALUE)
}

internal fun WeatherData.preview(today: LocalDate) =
    tomorrow?.takeIf { !defaultCity && it.date == today.plusDays(1).toString() }

internal data class Highlight(val source: SlideKind, val slide: Slide, val priority: Int)

internal data class Signals(
    val outlook: String = "",
    val battery: Int? = null,
    val charging: Boolean = false,
    val eventTime: String? = null,
    val soon: Boolean = false,
    val remainingEvents: Int = 0,
    val steps: Long? = null,
    val earlyAlarm: String? = null,
    val sun: String = ""
) {
    fun highlights() = buildList {
        if (outlook.isNotBlank()) {
            val storm = outlook.startsWith("Storm")
            add(Highlight(SlideKind.Alert, Slide(if (storm) "Storm outlook" else "Pack an umbrella", outlook),
                if (storm) 100 else 70))
        }
        if (battery != null && battery in 0..20 && !charging)
            add(Highlight(SlideKind.Battery, Slide("Charge soon", "$battery% battery left"), if (battery <= 10) 95 else 75))
        if (eventTime != null) {
            val heading = when {
                soon -> "Starting soon"
                remainingEvents >= 3 -> "$remainingEvents events ahead"
                else -> "Up next"
            }
            add(Highlight(SlideKind.Events, Slide(heading, "Event at $eventTime"), if (soon) 90 else 35))
        }
        if (earlyAlarm != null) add(Highlight(SlideKind.Alarm, Slide("Early start tomorrow", "Alarm at $earlyAlarm"), 50))
        if (steps != null && steps >= 7000) {
            val slide = if (steps >= 8000) Slide("Goal reached", "%,d steps".format(steps))
                else Slide("Almost there", "${8000 - steps} steps to go")
            add(Highlight(SlideKind.Steps, slide, 40))
        }
        if (sun.isNotBlank()) add(Highlight(SlideKind.Weather, Slide("Daylight", sun), 0))
    }.sortedByDescending { it.priority }
}

internal fun widgetHighlight(highlights: List<Highlight>): Slide =
    highlights.firstOrNull()?.slide ?: Slide("Now Brief", "Get today’s highlight")

internal fun rotateCards(
    slides: List<Pair<SlideKind, Slide>>, highlights: List<Highlight>, smart: Boolean,
    useRust: Boolean = smart && RustCore.available
): List<Pair<SlideKind, Slide>> {
    if (!smart) return slides
    val featured = highlights.firstOrNull()?.takeIf { slides.any { (kind, _) -> kind == SlideKind.Highlight } }
    val priority = highlights.associate { it.source to it.priority }
    // Keep configured order for ties. Keep event titles even when the highlight only gives the time.
    val candidates = slides.filterNot { (kind, _) ->
        kind == featured?.source && kind in setOf(SlideKind.Battery, SlideKind.Alert, SlideKind.Steps, SlideKind.Alarm)
    }
    fun score(kind: SlideKind) =
        if (kind == SlideKind.Highlight) featured?.priority ?: 0 else priority[kind] ?: 0

    val order = if (useRust && candidates.size > 1)
        RustCore.rank(IntArray(candidates.size) { score(candidates[it].first) })
    else null
    val ranked = order?.map { candidates[it] } ?: candidates.sortedByDescending { score(it.first) }
    return ranked.distinctBy { it.second }
}

internal data class SunPosition(val night: Boolean, val progress: Float, val label: String)

internal fun WeatherData.sunPosition(now: Long): SunPosition? {
    if (sunriseAt <= 0 || sunsetAt <= sunriseAt) return null
    if (now < sunriseAt) return SunPosition(true, 0f, "Sunrise at $sunrise")
    if (now >= sunsetAt) return SunPosition(true, 1f, "After sunset")
    val minutes = (sunsetAt - now + 59_999L) / 60_000L
    val hours = if (minutes >= 60) "${minutes / 60}h " else ""
    return SunPosition(false, (now - sunriseAt).toFloat() / (sunsetAt - sunriseAt),
        "$hours${minutes % 60}m until sunset")
}
