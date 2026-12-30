package com.kakao.taxi

import android.app.AlarmManager
import android.app.Notification
import android.app.usage.UsageEvents.Event
import android.app.usage.UsageStatsManager
import android.content.Context
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

// Never inspect notification extras or persist notifications.
class InsightNotifications : NotificationListenerService() {
    override fun onListenerConnected() { connected = this }
    override fun onListenerDisconnected() { disconnect() }
    override fun onDestroy() {
        disconnect()
        super.onDestroy()
    }

    private fun disconnect() {
        if (connected === this) connected = null
    }

    companion object {
        @Volatile private var connected: InsightNotifications? = null

        internal fun count(): Int? = runCatching {
            connected?.activeNotifications?.count {
                it.isClearable && it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0
            }
        }.getOrNull()
    }
}

// Count only playback actually observed during visible brief sessions.
internal object BriefPlayback {
    private var date = LocalDate.now()
    private var elapsed = 0L
    private var start: Long? = null

    @Synchronized fun minutes() = if (date == LocalDate.now()) elapsed / 60_000 else 0L

    @Synchronized fun sample(playing: Boolean): Long {
        val now = SystemClock.elapsedRealtime()
        if (date != LocalDate.now()) {
            date = LocalDate.now()
            elapsed = 0
            start = null
        }
        start?.let { elapsed += now - it }
        start = if (playing) now else null
        return elapsed / 60_000
    }
}

@Composable
internal fun ObservePlayback() {
    val audio = LocalContext.current.getSystemService(AudioManager::class.java)
    LifecycleResumeEffect(audio) {
        val callback = object : AudioManager.AudioPlaybackCallback() {
            override fun onPlaybackConfigChanged(configs: List<AudioPlaybackConfiguration>) {
                BriefPlayback.sample(audio.isMusicActive)
            }
        }
        BriefPlayback.sample(audio.isMusicActive)
        runCatching { audio.registerAudioPlaybackCallback(callback, null) }
        onPauseOrDispose {
            runCatching { audio.unregisterAudioPlaybackCallback(callback) }
            BriefPlayback.sample(false)
        }
    }
}

internal fun Context.alarmFacts(now: Long): Map<String, Any> {
    val next = getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime
        ?.takeIf { it > now } ?: return emptyMap()
    val zone = ZoneId.systemDefault()
    val date = Instant.ofEpochMilli(next).atZone(zone).toLocalDate()
    return mapOf("nextAlarm" to "$date ${clockLabel(next)}",
        "alarmTomorrow" to (date == Instant.ofEpochMilli(now).atZone(zone).toLocalDate().plusDays(1)),
        "minutesUntilAlarm" to ((next - now + 59999) / 60000))
}

internal class ScreenDay(private val from: Long, initiallyOn: Boolean) {
    private var start: Long? = if (initiallyOn) from else null
    private var total = 0L
    var unlocks = 0
        private set
    val on get() = start != null

    fun record(time: Long, type: Int) {
        when (type) {
            Event.SCREEN_INTERACTIVE -> if (!on) start = time
            Event.SCREEN_NON_INTERACTIVE, Event.DEVICE_SHUTDOWN -> {
                start?.let { total += (time - it).coerceAtLeast(0) }
                start = null
            }
            Event.KEYGUARD_HIDDEN -> unlocks++
        }
    }

    fun minutes(end: Long) = (total + (start?.let { end - it } ?: 0L)) / 60_000
}

internal fun Context.screenFacts(day: LocalDate, now: Long): Map<String, Any> {
    if (!hasUsageAccess(this)) return emptyMap()
    val manager = getSystemService(UsageStatsManager::class.java)
    val zone = ZoneId.systemDefault()
    val history = mutableListOf<Long>()
    val event = Event()
    var on = false
    return buildMap {
        // Start one day early to carry a screen-on interval across midnight.
        for (offset in 4L downTo 0L) {
            val date = day.minusDays(offset)
            val from = date.atStartOfDay(zone).toInstant().toEpochMilli()
            val end = minOf(now, date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli())
            val events = manager.queryEvents(from, end) ?: continue
            val stats = ScreenDay(from, on)
            val observed = events.hasNextEvent() || on
            while (events.getNextEvent(event)) stats.record(event.timeStamp, event.eventType)
            on = stats.on
            if (!observed || offset == 4L) continue
            if (offset > 0) history.add(stats.minutes(end))
            else {
                put("screenMinutesToday", stats.minutes(now))
                put("unlocksToday", stats.unlocks)
                if (history.isNotEmpty()) {
                    put("previousDailyScreenMinutes", history.average().roundToInt())
                    put("screenDaysRecorded", history.size)
                }
            }
        }
    }
}
