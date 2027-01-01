// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import android.Manifest
import android.app.*
import android.content.Context
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.text.format.DateFormat
import com.google.gson.Gson
import com.kakao.taxi.data.model.BriefState
import java.time.LocalDateTime
import java.util.Date

internal val Context.routinePrefs get() = getSharedPreferences("routines", Context.MODE_PRIVATE)

internal fun Context.routines(): List<Routine> = decodeRoutines(routinePrefs.getString("items", null))

internal fun decodeRoutines(raw: String?): List<Routine> {
    if (raw.isNullOrBlank()) return emptyList()
    val rows = runCatching { com.google.gson.JsonParser.parseString(raw).asJsonArray }.getOrNull()
        ?: return emptyList()
    val gson = Gson()
    return rows.mapNotNull { row ->
        runCatching {
            val rule = gson.fromJson(row, Routine::class.java)
            require(rule.id > 0 && rule.minute in 0..1439)
            require(rule.action != RoutineAction.Note || rule.note.isNotBlank())
            require(rule.trigger != Trigger.Home || rule.wifi.isNotBlank())
            rule.copy()
        }.getOrNull()
    }.distinctBy { it.id }
}

internal fun Context.clockLabel(time: Long): String = DateFormat.getTimeFormat(this).format(Date(time))

internal fun Context.upcomingTrips(): List<TodayEvent> {
    if (!allowed(Manifest.permission.READ_CALENDAR)) return emptyList()
    val today = java.time.LocalDate.now()
    return (readTodayEvents(today) + readTodayEvents(today.plusDays(1))).filter { it.inPerson() }
}

@Suppress("DEPRECATION")
internal fun Context.wifiName(): String? {
    if (!allowed(Manifest.permission.ACCESS_FINE_LOCATION)) return null
    return runCatching {
        applicationContext.getSystemService(WifiManager::class.java).connectionInfo.ssid
            .removeSurrounding("\"").takeIf { it.isNotBlank() && it != WifiManager.UNKNOWN_SSID }
    }.getOrNull()
}

/** Runs inside the existing foreground service. No wake locks or exact alarms. */
internal class RoutineRunner(private val app: Context) {
    private val prefs = app.routinePrefs
    private var previousAlarm = 0L
    private var headphones: Boolean? = null
    private var wifi: String? = null

    fun check(state: BriefState) {
        val rules = app.routines().filter { it.enabled }
        val lead = prefs.getInt("travel", 0)
        val classMinutes = BriefControls.number("classMinutes",0)
        if (rules.isEmpty() && lead == 0 && classMinutes == 0) return
        val now = System.currentTimeMillis()
        val local = LocalDateTime.now()
        val alarm = app.getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime ?: 0L
        val alarmDue = previousAlarm > 0 && now - previousAlarm in 0..300000L
        // A cancelled alarm disappears before its trigger. Allow a small clock-app handoff window.
        if (alarm != 0L || previousAlarm <= now || previousAlarm - now > 30_000L) previousAlarm = alarm
        val connected = if (rules.any { it.trigger == Trigger.Headphones })
            app.getSystemService(AudioManager::class.java).getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
                it.type in setOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_WIRED_HEADSET,
                    AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_BLE_HEADSET)
            } else null
        val network = if (rules.any { it.trigger == Trigger.Home }) app.wifiName() else null
        val battery = app.getSystemService(BatteryManager::class.java)
        val level = battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val weather = state.weather
        val fresh = !weather.defaultCity && weather.forecast.isNotEmpty() && now - state.weatherAt in 0..5400000L
        for (rule in rules) {
            val date = if (rule.scheduled) (rule.scheduledDate(local) ?: continue).toString()
                else local.toLocalDate().toString()
            if (prefs.getString("sent_${rule.id}", null) == date) continue
            val due = when (rule.trigger) {
                Trigger.Alarm -> alarmDue
                Trigger.Headphones -> headphones == false && connected == true
                Trigger.Home -> wifi != network && network == rule.wifi && local.hour >= 16
                Trigger.Battery -> !battery.isCharging && level in 0..20
                Trigger.Daily, Trigger.Weekdays -> true
            }
            if (!due) continue
            val message = when (rule.action) {
                RoutineAction.Brief -> if (now - state.summaryAt in 0..5400000L)
                    state.summary.daySummary.ifBlank { "Open your daily brief" } else "Open your daily brief"
                RoutineAction.Forecast -> if (fresh)
                    "${weather.cityName} · ${weather.temperature.toInt()}°C · ${weather.condition}  ${weather.outlook()}"
                    else "Open your weather outlook"
                RoutineAction.Music -> state.summary.music?.let { "${it.title} · ${it.artist}" } ?: "Explore today’s music"
                RoutineAction.Bedtime -> weather.preview(local.toLocalDate())?.takeIf { fresh }?.let {
                    "Tomorrow · ${it.condition} · ${it.low}–${it.high}°C"
                } ?: "Check tomorrow’s schedule before bed"
                RoutineAction.Tasks -> prefs.items(Insight.Tasks).dueReminder(local.toLocalDate()) ?: continue
                RoutineAction.Note -> rule.note
            }
            if (post(rule.id, rule.action.title, message))
                prefs.edit().putString("sent_${rule.id}", date).apply()
        }
        headphones = connected
        wifi = network
        if (classMinutes > 0 && app.allowed(Manifest.permission.READ_CALENDAR)) {
            val day = local.toLocalDate()
            val events = app.readTodayEvents(day) + app.readTodayEvents(day.plusDays(1))
            val prior = prefs.getStringSet("classAlerts",emptySet()).orEmpty()
            val sent = prior.filter { (it.substringAfter(':').toLongOrNull() ?: 0L) > now }.toMutableSet()
            for (event in events) {
                if (!event.isClass() || event.time == null || event.begin-now !in 1L..classMinutes*60000L) continue
                val key = "${event.id}:${event.begin}"
                val message = listOf(event.title,event.place).filter { it.isNotBlank() }.joinToString(" · ")
                if (key !in sent && post(1002,"Class at ${event.time}",message,key)) sent.add(key)
            }
            if (prior != sent) prefs.edit().putStringSet("classAlerts",sent).apply()
        }
        if (lead <= 0) return
        val extra = prefs.getInt("rainBuffer", 0)
        val due = departures(app.upcomingTrips(), now, lead + (extra.takeIf { it in rainOptions } ?: 0))
        val sent = prefs.getStringSet("departures", emptySet()).orEmpty()
        val seen = sent.filter { it.substringAfter(':').toLongOrNull()?.let { t -> t > now } == true }.toMutableSet()
        for (event in due) {
            val buffer = state.tripBuffer(now, event.begin, lead, extra)
            if (event.leaveAt(lead + buffer) > now) continue
            val rain = if (buffer > 0) "Rain outlook · ${weather.cityName} · +$buffer min\n" else ""
            val key = "${event.id}:${event.begin}"
            if (key !in seen && post(1001, "Time to leave · ${app.clockLabel(event.begin)}",
                    "$rain${event.title} · ${event.place}", key)) seen.add(key)
        }
        if (seen != sent) prefs.edit().putStringSet("departures", seen).apply()
    }

    private fun post(id: Int, title: String, body: String, tag: String? = null): Boolean {
        val manager = app.getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled()) return false
        val channel = "brief_routines"
        manager.createNotificationChannel(NotificationChannel(channel, "Routines and departures",
            NotificationManager.IMPORTANCE_DEFAULT))
        if (manager.getNotificationChannel(channel).importance == NotificationManager.IMPORTANCE_NONE) return false
        val open = PendingIntent.getActivity(app, 330, Intent(app, NowBriefActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE)
        manager.notify(tag, id, Notification.Builder(app, channel).setContentTitle(title)
            .setContentText(body).setStyle(Notification.BigTextStyle().bigText(body))
            .setSmallIcon(R.drawable.ic_nowbrief).setContentIntent(open).setAutoCancel(true)
            .setTimeoutAfter(3600000L).setVisibility(Notification.VISIBILITY_SECRET).build())
        return true
    }
}
