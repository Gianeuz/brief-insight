// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import android.Manifest
import android.content.Context
import android.provider.CalendarContract
import android.provider.CalendarContract.Instances
import android.text.format.DateFormat
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Date

internal data class TodayEvent(val id: Long, val title: String, val begin: Long, val end: Long, val time: String?, val place: String = "")

internal fun Context.readTodayEvents(today: LocalDate = LocalDate.now()): List<TodayEvent> {
    if (!allowed(Manifest.permission.READ_CALENDAR)) throw SecurityException()
    val zone = ZoneId.systemDefault()
    val tomorrow = today.plusDays(1)
    fun LocalDate.start(inZone: ZoneId) = atStartOfDay(inZone).toInstant().toEpochMilli()
    val start = today.start(zone)
    val end = tomorrow.start(zone)
    // Calendar stores all-day dates at UTC midnight, even for local calendars.
    val utcStart = today.start(ZoneOffset.UTC)
    val utcEnd = tomorrow.start(ZoneOffset.UTC)
    val clock = DateFormat.getTimeFormat(this)
    val columns = arrayOf(Instances.EVENT_ID, Instances.TITLE, Instances.BEGIN, Instances.END,
        Instances.ALL_DAY, Instances.STATUS, Instances.SELF_ATTENDEE_STATUS, Instances.EVENT_LOCATION)
    val events = mutableListOf<TodayEvent>()
    val rows = Instances.query(contentResolver, columns, minOf(start, utcStart), maxOf(end, utcEnd))
        ?: error("Calendar unavailable")
    rows.use {
        while (it.moveToNext()) {
            if (it.getInt(5) == Instances.STATUS_CANCELED ||
                it.getInt(6) == CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED) continue
            val begin = it.getLong(2)
            val finish = it.getLong(3)
            val allDay = it.getInt(4) != 0
            val from = if (allDay) utcStart else start
            val until = if (allDay) utcEnd else end
            if (begin >= until || (begin < from && finish <= from)) continue
            events += TodayEvent(it.getLong(0), it.getString(1).orEmpty().ifBlank { "Untitled event" },
                begin, finish, when {
                    allDay -> null
                    begin < start -> "Ongoing"
                    else -> clock.format(Date(begin))
                }, it.getString(7).orEmpty().trim())
        }
    }
    return events.sortedWith(compareBy({ it.time != null }, { it.begin }))
}
