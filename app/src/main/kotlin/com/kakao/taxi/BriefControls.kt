package com.kakao.taxi

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.*
import androidx.core.content.edit
import com.kakao.taxi.service.BriefArt
import java.time.*

internal data class BriefSchedule(val starts: List<Int> = listOf(240,720,1020,1320)) {
    init { require(starts.size == 4 && starts.all { it in 0..1439 } && starts.zipWithNext().all { it.first < it.second }) }
    fun at(minute: Int) = BriefArt.entries[starts.indexOfLast { it <= minute }.let { if (it < 0) 3 else it }]
    fun next(now: ZonedDateTime): Long = (0L..1L).flatMap { day ->
        starts.map { now.toLocalDate().plusDays(day).atTime(it / 60, it % 60).atZone(now.zone) }
    }.filter { it.isAfter(now) }.minOf { it.toInstant().toEpochMilli() }
    fun update(index: Int, minute: Int): BriefSchedule? = runCatching {
        BriefSchedule(starts.toMutableList().apply { set(index, minute) })
    }.getOrNull()
    fun fromSleep(wake: Int, bed: Int): BriefSchedule {
        val morning = if (wake in 180 until starts[1]) wake else starts[0]
        if (bed !in (starts[2]+61)..1439) return copy(starts = listOf(morning) + starts.drop(1))
        val night = bed
        val evening = (night - 300).coerceIn(starts[1]+1, night-1)
        return BriefSchedule(listOf(morning,starts[1],evening,night))
    }
    companion object {
        fun parse(raw: String?): BriefSchedule {
            if (raw == null) return BriefSchedule()
            return runCatching { BriefSchedule(raw.split(",").map(String::toInt)) }.getOrDefault(BriefSchedule())
        }
    }
}

internal fun Int.clockTime() = "%02d:%02d".format(this / 60, this % 60)

internal object BriefControls {
    var values by mutableStateOf<Map<String, *>>(emptyMap<String,Any>())
        private set
    private val observer = SharedPreferences.OnSharedPreferenceChangeListener { prefs, _ -> values = prefs.all }
    fun init(context: Context) {
        values = context.controls.all
        context.controls.registerOnSharedPreferenceChangeListener(observer)
    }
    fun flag(key: String, default: Boolean = false) = values[key] as? Boolean ?: default
    fun number(key: String, default: Int) = values[key] as? Int ?: default
    val base get() = BriefSchedule.parse(values["schedule"] as? String)
    val schedule get() = if (flag("sleepTiming") && values["sleepDay"] == LocalDate.now().toString())
        base.fromSleep(number("wake",-1),number("bed",-1)) else base
    val saver get() = flag("saver")
    val offline get() = flag("offline")
    fun checkNetwork() { if (offline) throw java.io.IOException("Offline-only mode") }
    fun duration(ms: Int) = ms * 100 / number("speed",100).coerceIn(50,200)
    fun refreshMs(key: String) = number(key,30).coerceIn(5,360) * 60000L * if (saver) 2 else 1
}

internal val Context.controls get() = getSharedPreferences("brief_controls",0)
internal fun Context.updateBriefWidgets() {
    BriefHomeWidget.refresh(this)
    BriefWidget.refresh(this, false)
}

internal fun Context.learnSchedule(start: Instant?, end: Instant?) {
    if (!BriefControls.flag("sleepTiming") || start == null || end == null) return
    val zone = ZoneId.systemDefault()
    val day = end.atZone(zone).toLocalDate()
    if (day != LocalDate.now() || controls.getString("sleepDay",null) == day.toString()) return
    controls.edit {
        putString("sleepDay",day.toString())
        putInt("wake",end.atZone(zone).toLocalTime().toSecondOfDay()/60)
        putInt("bed",start.atZone(zone).toLocalTime().toSecondOfDay()/60)
    }
    updateBriefWidgets()
}

internal fun android.view.View.briefTick() {
    if (BriefControls.flag("haptics",true)) performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
}
