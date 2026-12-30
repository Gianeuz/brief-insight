package com.kakao.taxi

import android.Manifest
import android.content.Context
import android.media.AudioManager
import com.kakao.taxi.data.model.WeatherData
import com.kakao.taxi.data.repository.HealthConnectRepository
import kotlinx.coroutines.*
import org.koin.core.context.GlobalContext
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.roundToLong

internal data class InsightSnapshot(val general: Map<String, Any>, val personal: Map<String, Any>) {
    fun prompt(options: AiOptions) = insightPrompt(options.style, general, personal, options.guidance)
}

// A slow or unavailable provider should not serialize or cancel the other selected reads.
private fun <T> CoroutineScope.readIfSelected(selected: Boolean, read: suspend () -> T) =
    if (!selected) null else async {
        try {
            read()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

internal suspend fun Context.insightSnapshot(
    options: AiOptions, weather: WeatherData, daily: DailyActivity, signals: Signals,
    today: List<TodayEvent>?, tomorrow: List<TodayEvent>?
): InsightSnapshot = withContext(Dispatchers.IO) {
    val sharing = options.sharing
    val selected = sharing.extra
    val time = LocalDateTime.now()
    val date = time.toLocalDate()
    val now = time.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val health = GlobalContext.get().get<HealthConnectRepository>()
    val sleep = readIfSelected(Insight.Sleep in selected) { health.overnightSleep() }
    val heart = readIfSelected(Insight.Health in selected) { health.heartFacts() }
    val screen = readIfSelected(Insight.Screen in selected) { screenFacts(date, now) }
    val week = readIfSelected(Insight.Trends in selected || sharing.activity && daily.steps != null) {
        health.weekEnding(date)
    }?.await().orEmpty()
    val allowed = sharing.copy(calendar = sharing.calendar && allowed(Manifest.permission.READ_CALENDAR))
    val facts = personalFacts(allowed, daily, week[date.minusDays(1)]?.first, signals, today, tomorrow, now)
        .toMutableMap()
    val prefs = routinePrefs
    for (source in selected) {
        ensureActive()
        try {
            when (source) {
                Insight.Sleep -> sleep?.await()?.let {
                    facts["sleepMinutes"] = it.actualMinutes
                    it.sessionStart?.let { start -> facts["sleepStart"] = clockLabel(start.toEpochMilli()) }
                    it.sessionEnd?.let { end -> facts["sleepEnd"] = clockLabel(end.toEpochMilli()) }
                }
                Insight.Health -> facts.putAll(heart?.await().orEmpty())
                Insight.Trends -> {
                    val previous = week.filterKeys { it < date }.values.mapNotNull { it.first }
                    if (previous.isNotEmpty()) {
                        facts["previousDailySteps"] = previous.average().roundToLong()
                        facts["stepDaysRecorded"] = previous.size
                        (daily.steps?.toLong() ?: week[date]?.first)?.let { facts["stepsToday"] = it }
                    }
                }
                Insight.Screen -> facts.putAll(screen?.await().orEmpty())
                Insight.Alarm -> facts.putAll(alarmFacts(now))
                Insight.Media -> {
                    facts["mediaPlaying"] = getSystemService(AudioManager::class.java).isMusicActive
                    facts["playbackMinutesObservedInBrief"] = BriefPlayback.minutes()
                }
                Insight.Notifications -> InsightNotifications.count()?.let { facts["dismissibleNotifications"] = it }
                Insight.Tasks, Insight.Goals -> facts.putAll(checklistFacts(source, prefs.items(source), date))
                Insight.Commute, Insight.Profile -> Detail.entries.filter { it.owner == source }.forEach { field ->
                    prefs.getString("detail.$field", null)?.takeIf { it.isNotBlank() }?.let {
                        facts[field.name] = it.take(field.limit)
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // A revoked permission or unavailable provider only removes its own readings.
        }
    }
    InsightSnapshot(weatherFacts(weather, time), facts)
}
