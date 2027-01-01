package com.kakao.taxi

import android.content.Context
import android.os.BatteryManager
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.kakao.taxi.data.model.WeatherData
import com.kakao.taxi.data.repository.*
import kotlinx.coroutines.*
import org.koin.core.context.GlobalContext
import java.time.*
import kotlin.math.abs

internal fun WeatherData.nextRain(now: Long) = forecast.filter {
    it.startsAt in (now-3599999) until (now+7200000L)
}.firstOrNull { it.code in 51..67 || it.code in 80..82 || it.code in 95..99 }

internal fun WeatherData.rainReport(now: Long): String {
    val rain = nextRain(now)
    return when {
        rain != null -> (if (rain.code >= 95) "Storms" else "Rain") +
            if (rain.startsAt <= now) " forecast this hour" else " expected around ${rain.time}"
        forecast.none { it.startsAt > now } -> "Hourly forecast unavailable"
        else -> "No rain forecast in the next two hours"
    }
}

internal fun BriefContent.greetingLine(): String {
    val title = welcome ?: edition.intro
    if (!BriefControls.flag("greeting")) return title
    val extra = when {
        signals.soon -> "Your next event is at ${signals.eventTime}."
        signals.outlook.isNotBlank() -> signals.outlook
        (daily.steps ?: 0) >= SAMSUNG_STEPS_GOAL -> "You reached your step goal."
        agenda.date.dayOfWeek.value >= 6 -> "Enjoy your weekend."
        else -> ""
    }
    return listOf(title,extra).filter(String::isNotBlank).joinToString(" ")
}

internal fun FeedLayout.prioritized(edition: Edition, urgent: Set<FeedCard>, weekend: Boolean): List<FeedCard> =
    visibleFor(edition).sortedBy {
        when {
            it in pinned -> 0
            it in urgent -> 1
            weekend && it in setOf(FeedCard.Music,FeedCard.Moments,FeedCard.Weather,FeedCard.Weekend) -> 2
            else -> 3
        }
    }

internal data class ExtraData(
    val steps: Long? = null, val sleep: Long? = null, val pastSleep: Long? = null,
    val sleepRange: Long? = null, val screen: Long? = null, val apps: List<String> = emptyList(),
    val dates: List<String> = emptyList(), val charge: String = "", val goalMinutes: Int = 450, val screenToday: Long? = null
)

@Composable
internal fun extraReadings(day: LocalDate, health: Boolean, wellbeing: Boolean, calendar: Boolean, refresh: Int): ExtraData {
    val c = LocalContext.current
    var resume by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { resume++; onPauseOrDispose {} }
    return produceState(ExtraData(),day,health,wellbeing,calendar,resume,refresh) {
        val hc = GlobalContext.get().get<HealthConnectRepository>()
        val store = GlobalContext.get().get<DataStoreRepository>()
        value = withContext(Dispatchers.IO) {
            val week = if (health) hc.weekEnding(day) else emptyMap()
            val yesterday = day.minusDays(1)
            val sleep = if (health) store.loadSleepHistory().toMap() else emptyMap()
            fun duration(date: LocalDate) = week[date]?.second ?: sleep[date.toString()]?.let { (it*60).toLong() }
            val nights = (0L..6).mapNotNull { duration(day.minusDays(it)) }
            val screen = if (wellbeing && hasUsageAccess(c)) runCatching { getScreenTimeToday(c,yesterday).first }.getOrNull() else null
            val today = if (screen != null) runCatching { getScreenTimeToday(c) }.getOrNull() else null
            val apps = today?.second.orEmpty().take(3).map { "${it.appName} · ${vitalDuration(it.minutesUsed)}" }
            val goal = runCatching { (store.loadSleepOnboarding().first * 60).toInt() }.getOrDefault(450)
            val dates = if (calendar) (0L..6).flatMap { delta ->
                val date = day.plusDays(delta)
                runCatching { c.readTodayEvents(date) }.getOrDefault(emptyList())
                    .filter { it.title.contains(Regex("birthday|anniversary|kaarawan|bday", RegexOption.IGNORE_CASE)) }
                    .map { "$date · ${it.title}" }
            } else emptyList()
            ExtraData(week[yesterday]?.first,duration(day),duration(yesterday),
                if (nights.size >= 2) nights.max()-nights.min() else null, screen, apps,dates,c.chargeEstimate(),goal,today?.first)
        }
    }.value
}

private fun Context.chargeEstimate(): String {
    val manager = getSystemService(BatteryManager::class.java)
    if (manager.isCharging) {
        val ms = manager.computeChargeTimeRemaining()
        return if (ms > 0) "About ${vitalDuration(ms/60000)} until full" else "Charging"
    }
    val remaining = manager.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
    val rate = manager.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE)
    if (remaining <= 0 || rate >= 0 || rate == Long.MIN_VALUE || rate == Int.MIN_VALUE.toLong()) return ""
    val minutes = (remaining.toDouble()*60 / -rate).toLong()
    return if (minutes in 1..4320) "About ${vitalDuration(minutes)} left at recent usage" else ""
}

internal fun changeLine(name: String, today: Long?, previous: Long?, unit: String = ""): String? {
    if (today == null || previous == null) return null
    val change = today-previous
    return "$name · " + if (change == 0L) "Same as yesterday" else
        "${abs(change)}$unit ${if (change > 0) "more" else "less"} than yesterday"
}

private val classPattern = Regex("""(?i)\b(class|lecture|exam|assignment|deadline|lab|lec|quiz)\b|\b[A-Z]{2,6}[- ]?[0-9]{2,3}\b""")
internal fun TodayEvent.isClass() = classPattern.containsMatchIn(title)
internal fun classSchedule(events: List<TodayEvent>) = events.filter { it.isClass() }
    .map { listOfNotNull(it.time,it.title,it.place.takeIf(String::isNotBlank)).joinToString(" · ") }

@Composable
internal fun DetailPanel(title: String, lines: List<String>, palette: SamsungBriefPalette, compact: Boolean,
                         actions: @Composable ColumnScope.() -> Unit = {}) {
    var expanded by remember(title) { mutableStateOf(false) }
    val limit = if (compact) 1 else 2
    val canExpand = BriefControls.flag("expandedCards",true) && lines.size > limit
    SamsungBriefCard(palette) {
        Column(Modifier.fillMaxWidth().then(if (LocalBriefMotion.current) Modifier.animateContentSize() else Modifier)
            .clickable(enabled = canExpand) { expanded = !expanded }.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title,Modifier.weight(1f),fontSize=17.sp,fontWeight=FontWeight.SemiBold,color=palette.accent)
                if (canExpand) Icon(if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    if (expanded) "Collapse" else "Expand", tint=palette.inkMuted)
            }
            (if (expanded || !canExpand) lines else lines.take(limit)).forEach {
                Text(it,color=palette.inkSecondary,fontSize=14.sp,lineHeight=20.sp)
            }
            actions()
        }
    }
}

@Composable
internal fun WaterCard(day: LocalDate,palette: SamsungBriefPalette) {
    val context = LocalContext.current
    val store = GlobalContext.get().get<DataStoreRepository>()
    val scope = rememberCoroutineScope()
    var cups by remember(day) { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(true) }
    LifecycleResumeEffect(day) {
        val job = scope.launch { cups = store.loadWaterCups(); busy = false }
        onPauseOrDispose { job.cancel() }
    }
    fun add(n: Int) {
        busy = true
        scope.launch {
            try {
                store.saveWaterCups(cups+n)
                cups += n
            } catch (_: java.io.IOException) {
                android.widget.Toast.makeText(context,"Could not update hydration",android.widget.Toast.LENGTH_SHORT).show()
            } finally { busy = false }
        }
    }
    DetailPanel("Hydration",listOf("$cups ${if (cups == 1) "cup" else "cups"} today"),palette,false) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilledTonalButton({ add(1) },enabled=!busy) { Text("+ 1 cup") }
            TextButton({ add(-1) },enabled=!busy && cups>0) { Text("Undo") }
        }
    }
}

@Composable
internal fun SpotifyPanel(palette: SamsungBriefPalette) {
    val c = LocalContext.current
    val manager = c.getSystemService(android.media.session.MediaSessionManager::class.java)
    val listener = android.content.ComponentName(c, InsightNotifications::class.java)
    var player by remember { mutableStateOf<android.media.session.MediaController?>(null) }
    var tracks by remember { mutableStateOf(emptyList<String>()) }
    var playing by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        fun read() {
            val metadata = player?.metadata?.description
            val title = metadata?.title?.toString()
            if (!title.isNullOrBlank()) tracks = (listOf(listOfNotNull(title,metadata.subtitle).joinToString(" · ")) + tracks).distinct().take(4)
            playing = player?.playbackState?.state == android.media.session.PlaybackState.STATE_PLAYING
        }
        val callback = object : android.media.session.MediaController.Callback() {
            override fun onMetadataChanged(metadata: android.media.MediaMetadata?) = read()
            override fun onPlaybackStateChanged(state: android.media.session.PlaybackState?) = read()
        }
        fun attach(sessions: List<android.media.session.MediaController>) {
            player?.unregisterCallback(callback)
            player = sessions.firstOrNull { it.packageName == "com.spotify.music" }
            player?.registerCallback(callback)
            read()
        }
        val changed = android.media.session.MediaSessionManager.OnActiveSessionsChangedListener { attach(it.orEmpty()) }
        try { manager.addOnActiveSessionsChangedListener(changed,listener); attach(manager.getActiveSessions(listener)) }
        catch (_: SecurityException) { player = null; tracks = emptyList() }
        onPauseOrDispose { manager.removeOnActiveSessionsChangedListener(changed); player?.unregisterCallback(callback) }
    }
    DetailPanel("Spotify", tracks.ifEmpty { listOf("Start playback in Spotify and allow notification access in Smart cards.") },palette,true) {
        player?.transportControls?.let { transport ->
            Row {
                IconButton({ transport.skipToPrevious() }) { Icon(Icons.Rounded.SkipPrevious,"Previous") }
                IconButton({ if (playing) transport.pause() else transport.play() }) {
                    Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,if (playing) "Pause" else "Play")
                }
                IconButton({ transport.skipToNext() }) { Icon(Icons.Rounded.SkipNext,"Next") }
            }
        }
    }
}
