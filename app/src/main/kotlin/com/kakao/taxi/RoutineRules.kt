// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import java.time.LocalDateTime

internal enum class Trigger(val title: String) {
    Daily("Daily"), Weekdays("Weekdays"), Alarm("After alarm"), Battery("Low battery"),
    Headphones("Headphones"), Home("Home Wi-Fi")
}

internal enum class RoutineAction(val title: String) {
    Brief("Daily brief"), Forecast("Weather"), Music("Music pick"), Bedtime("Wind down"), Note("Custom reminder")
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
    fun due(time: LocalDateTime): Boolean = enabled && scheduled &&
        (trigger != Trigger.Weekdays || time.dayOfWeek.value <= 5) &&
        time.hour * 60 + time.minute - minute in 0..4
}

internal fun TodayEvent.inPerson() = time != null && place.isNotBlank() &&
    !Regex("""https?://|\b(online|virtual|zoom|teams|webex|remote)\b|meet\.google""",
        RegexOption.IGNORE_CASE).containsMatchIn(place)

internal fun TodayEvent.leaveAt(minutes: Int) = begin - minutes * 60_000L

internal fun departures(events: List<TodayEvent>, now: Long, minutes: Int) =
    events.filter { it.inPerson() && it.begin > now && it.leaveAt(minutes) <= now }
        .distinctBy { it.id to it.begin }.sortedBy { it.begin }
