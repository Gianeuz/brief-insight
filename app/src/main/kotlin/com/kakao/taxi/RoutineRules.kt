// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import java.time.LocalDateTime

internal enum class Trigger(val title: String) {
    Daily("Daily"), Weekdays("Weekdays"), Alarm("After alarm"), Battery("Low battery"),
    Headphones("Headphones"), Home("Home Wi-Fi")
}

internal enum class RoutineAction(val title: String) {
    Brief("Daily brief"), Forecast("Weather"), Music("Music pick"), Bedtime("Wind down"), Note("Custom reminder"), Tasks("Tasks due")
}

internal data class Routine(
    val id: Int,
    val trigger: Trigger = Trigger.Daily,
    val minute: Int = 7 * 60,
    val action: RoutineAction = RoutineAction.Brief,
    val note: String = "",
    val enabled: Boolean = true,
    val wifi: String = ""
) {
    val scheduled get() = trigger == Trigger.Daily || trigger == Trigger.Weekdays
    fun due(time: LocalDateTime) = scheduledDate(time) != null

    // Attribute a delayed check to the original schedule, including its weekday and deduplication key.
    fun scheduledDate(time: LocalDateTime): java.time.LocalDate? {
        if (!enabled || !scheduled || minute !in 0..1439) return null
        val elapsed = time.hour * 60 + time.minute - minute
        if (Math.floorMod(elapsed, 1440) >= 5) return null
        val date = if (elapsed < 0) time.toLocalDate().minusDays(1) else time.toLocalDate()
        return date.takeUnless { trigger == Trigger.Weekdays && it.dayOfWeek.value > 5 }
    }
}

internal fun TodayEvent.inPerson() = time != null && place.isNotBlank() &&
    !Regex("""https?://|\b(online|virtual|zoom|teams|webex|remote)\b|meet\.google""",
        RegexOption.IGNORE_CASE).containsMatchIn(place)

internal fun TodayEvent.leaveAt(minutes: Int) = begin - minutes * 60_000L

internal fun departures(events: List<TodayEvent>, now: Long, minutes: Int) =
    events.filter { it.inPerson() && it.begin > now && it.leaveAt(minutes) <= now }
        .distinctBy { it.id to it.begin }.sortedBy { it.begin }

internal val rainOptions = listOf(0, 5, 10, 15, 30)

// Match absolute forecast hours to the planned journey, even across midnight.
internal fun com.kakao.taxi.data.model.BriefState.tripBuffer(
    now: Long, begin: Long, travel: Int, extra: Int
): Int {
    if (travel <= 0 || extra !in rainOptions || extra == 0 || begin <= now ||
        weatherAt <= 0 || now - weatherAt !in 0L..5_400_000L || weather.defaultCity) return 0
    val start = maxOf(now, begin - travel * 60_000L)
    return if (weather.forecast.any { hour ->
        hour.startsAt > 0 && hour.startsAt < begin && hour.startsAt + 3_600_000L > start &&
            (hour.code in 51..67 || hour.code in 80..82 || hour.code in 95..99)
    }) extra else 0
}

internal fun List<ChecklistItem>.dueReminder(today: java.time.LocalDate): String? {
    val late = count { it.progress == 0 && it.date < today }
    val due = count { it.progress == 0 && it.date == today }
    if (late + due == 0) return null
    return listOfNotNull(if (late > 0) "$late overdue" else null,
        if (due > 0) "$due due today" else null).joinToString(" · ")
}
