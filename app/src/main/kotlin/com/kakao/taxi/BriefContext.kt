// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import android.app.AlarmManager
import android.content.Context
import android.os.BatteryManager
import android.text.format.DateFormat
import java.time.Instant
import java.time.ZoneId

internal fun Context.signals(
    now: Long, events: List<TodayEvent>, steps: Long?, outlook: String, sun: String,
    enabled: Set<SlideKind> = SlideKind.entries.toSet()
): Signals {
    val bm = getSystemService(BatteryManager::class.java)
    val battery = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    val upcoming = events.filter { it.time != null && it.begin > now }
    val next = upcoming.firstOrNull()
    val zone = ZoneId.systemDefault()
    val today = Instant.ofEpochMilli(now).atZone(zone)
    val alarm = if (SlideKind.Alarm in enabled && today.hour >= 17)
        getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime?.takeIf {
            val target = Instant.ofEpochMilli(it).atZone(zone)
            target.toLocalDate() == today.toLocalDate().plusDays(1) && target.hour < 7
        } else null
    return Signals(
        outlook = if (SlideKind.Alert in enabled) outlook else "",
        battery = battery.takeIf { SlideKind.Battery in enabled && it in 0..100 },
        charging = bm.isCharging,
        eventTime = next?.time,
        soon = next != null && next.begin - now <= 30 * 60_000L,
        remainingEvents = upcoming.size,
        steps = steps,
        earlyAlarm = alarm?.let { DateFormat.getTimeFormat(this).format(java.util.Date(it)) },
        sun = if (SlideKind.Weather in enabled) sun else ""
    )
}
