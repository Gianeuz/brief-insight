// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

const val DATA_STORE_NAME = "pixel_pulse_preferences"
val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = DATA_STORE_NAME)

class DataStoreRepository(private val dataStore: DataStore<Preferences>) {

    companion object {
        val KEY_HIDE_FROM_RECENTS = booleanPreferencesKey("key_hide_from_recents")
        val KEY_OLED_THEME = booleanPreferencesKey("key_oled_theme")
        val KEY_SYSTEM_THEME = booleanPreferencesKey("key_system_theme")
        val KEY_DARK_THEME = booleanPreferencesKey("key_dark_theme")
        val KEY_NEO_THEME  = booleanPreferencesKey("key_neo_theme")

        // Persisted location so app remembers last known position across restarts
        val KEY_LAST_LAT    = stringPreferencesKey("key_last_lat")
        val KEY_LAST_LON    = stringPreferencesKey("key_last_lon")
        val KEY_FIX_TIME = longPreferencesKey("key_fix_time")
        val KEY_LAST_CITY   = stringPreferencesKey("key_last_city")

        // Hydration — resets at midnight via date check
        val KEY_WATER_CUPS  = intPreferencesKey("key_water_cups")
        val KEY_WATER_DATE  = stringPreferencesKey("key_water_date") // "yyyy-MM-dd"

        // Sleep onboarding & history
        val KEY_SLEEP_ONBOARD_DONE   = booleanPreferencesKey("key_sleep_onboard_done")
        val KEY_SLEEP_AVG_TARGET     = floatPreferencesKey("key_sleep_avg_target")    // NIGHT sleep goal hours
        val KEY_SLEEP_NAP_TARGET     = floatPreferencesKey("key_sleep_nap_target")    // NAP goal hours (default 1.5h)
        val KEY_SLEEP_BEHAVIORS      = stringPreferencesKey("key_sleep_behaviors")    // comma-separated list
        val KEY_SLEEP_HISTORY        = stringPreferencesKey("key_sleep_history")      // JSON array of {date,hours}
        val KEY_SLEEP_SESSION_START  = longPreferencesKey("key_sleep_session_start")  // epoch ms when sleep started
        val KEY_SLEEP_SESSION_ACTIVE = booleanPreferencesKey("key_sleep_session_active")

        // Health Connect — persist grant state so UI doesn't reset on refresh
        val KEY_HC_GRANTED = booleanPreferencesKey("key_hc_granted")

        // Step counter — daily baseline (sensor TYPE_STEP_COUNTER is cumulative since boot)
        // Store the cumulative value at midnight so daily steps = current − baseline
        val KEY_STEP_BASELINE       = longPreferencesKey("key_step_baseline")    // cumulative value at midnight
        val KEY_STEP_BASELINE_DATE  = stringPreferencesKey("key_step_baseline_date") // "yyyy-MM-dd" of baseline
        // Last HC snapshot date — used by service to detect day change and force re-fetch
        val KEY_LAST_SNAPSHOT_DATE  = stringPreferencesKey("key_last_snapshot_date") // "yyyy-MM-dd"

        // ── Health aggregator (multi-source fallback) ──────────────────────
        // User-selected source mode: "auto" | "health_connect" | "device_sensors"
        val KEY_HEALTH_SOURCE_MODE  = stringPreferencesKey("key_health_source_mode")
        // Last good snapshot, cached so cards never show blank after reboot — simple "k=v|k=v" string
        val KEY_HEALTH_CACHE        = stringPreferencesKey("key_health_cache")

        // Stealth mode — app icon hidden from launcher, accessed via QS tile
        val KEY_STEALTH_MODE = booleanPreferencesKey("key_stealth_mode")
    }

    val isHideFromRecents: Flow<Boolean> = dataStore.data
        .map { preferences ->
            preferences[KEY_HIDE_FROM_RECENTS] ?: false
        }

    suspend fun setHideFromRecents(hide: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEY_HIDE_FROM_RECENTS] = hide
        }
    }

    val isOledThemeEnabled: Flow<Boolean> = dataStore.data
        .map { preferences ->
            preferences[KEY_OLED_THEME] ?: false
        }

    suspend fun setOledThemeEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEY_OLED_THEME] = enabled
        }
    }

    // A null override uses Android's current day/night configuration.
    val darkOverride: Flow<Boolean?> = dataStore.data.map {
        if (it[KEY_SYSTEM_THEME] == true) null else it[KEY_DARK_THEME] ?: false
    }

    suspend fun setDarkOverride(dark: Boolean?) {
        dataStore.edit {
            it[KEY_SYSTEM_THEME] = dark == null
            if (dark != null) it[KEY_DARK_THEME] = dark
        }
    }

    val isNeoThemeEnabled: kotlinx.coroutines.flow.Flow<Boolean> = dataStore.data
        .map { preferences -> preferences[KEY_NEO_THEME] ?: false }

    suspend fun setNeoThemeEnabled(enabled: Boolean) {
        dataStore.edit { preferences -> preferences[KEY_NEO_THEME] = enabled }
    }

    internal suspend fun saveLocation(place: WeatherPlace) {
        dataStore.edit {
            it[KEY_LAST_LAT] = place.latitude.toString()
            it[KEY_LAST_LON] = place.longitude.toString()
            it[KEY_LAST_CITY] = place.name
            it[KEY_FIX_TIME] = place.fixedAt
        }
    }

    internal suspend fun loadLocation(): WeatherPlace? {
        val prefs = dataStore.data.first()
        return WeatherPlace(prefs[KEY_LAST_CITY] ?: return null,
            prefs[KEY_LAST_LAT]?.toDoubleOrNull() ?: return null,
            prefs[KEY_LAST_LON]?.toDoubleOrNull() ?: return null,
            fixedAt = prefs[KEY_FIX_TIME] ?: return null).takeIf { it.valid() }
    }

    /** Water cups — auto-resets if saved date != today */
    suspend fun loadWaterCups(): Int {
        return try {
            val prefs   = dataStore.data.first()
            val today   = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date())
            val saved   = prefs[KEY_WATER_DATE] ?: ""
            if (saved == today) prefs[KEY_WATER_CUPS] ?: 0 else 0
        } catch (_: Exception) { 0 }
    }

    suspend fun waterHistory(): Map<String, Int> = dataStore.data.first().asMap().entries
        .filter { it.key.name.startsWith("cups_") && it.value is Int }
        .associate { it.key.name.removePrefix("cups_") to it.value as Int }

    suspend fun saveWaterCups(cups: Int) {
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date())
        dataStore.edit { prefs ->
            val date = java.time.LocalDate.now()
            prefs[intPreferencesKey("cups_${date}")] = cups
            prefs.asMap().keys.filter { it.name.startsWith("cups_") && it.name < "cups_${date.minusDays(6)}" }
                .forEach { prefs.remove(intPreferencesKey(it.name)) }
            prefs[KEY_WATER_CUPS] = cups
            prefs[KEY_WATER_DATE] = today
        }
    }

    // ── Sleep onboarding ──────────────────────────────────────────────
    suspend fun isSleepOnboardDone(): Boolean =
        dataStore.data.first()[KEY_SLEEP_ONBOARD_DONE] ?: false

    /**
     * Saves sleep onboarding.
     * @param napTargetHours goal hours for a daytime nap (default 1.5h); null = keep existing
     * @param behaviors list of sleep behaviors; pass listOf("none") to explicitly mean "none selected"
     */
    suspend fun saveSleepOnboarding(
        avgTargetHours: Float,
        behaviors: List<String>,
        napTargetHours: Float? = null
    ) {
        dataStore.edit { prefs ->
            prefs[KEY_SLEEP_ONBOARD_DONE]  = true
            prefs[KEY_SLEEP_AVG_TARGET]    = avgTargetHours
            if (napTargetHours != null) prefs[KEY_SLEEP_NAP_TARGET] = napTargetHours
            // Store "none" explicitly so we know the user chose it vs never onboarded
            prefs[KEY_SLEEP_BEHAVIORS] = if (behaviors.isEmpty()) "none"
                                         else behaviors.joinToString(",")
        }
    }

    /** Returns Triple(nightGoalHours, napGoalHours, behaviors).
     *  behaviors is empty list when user chose "none" or never onboarded. */
    suspend fun loadSleepOnboarding(): Triple<Float, Float, List<String>> {
        val prefs     = dataStore.data.first()
        val nightGoal = prefs[KEY_SLEEP_AVG_TARGET] ?: 7.5f
        val napGoal   = prefs[KEY_SLEEP_NAP_TARGET]  ?: 1.5f
        val raw       = prefs[KEY_SLEEP_BEHAVIORS]   ?: ""
        // "none" = user explicitly selected None; empty = never onboarded
        val behaviors = if (raw == "none" || raw.isBlank()) emptyList()
                        else raw.split(",")
                            // Older versions stored a decorative prefix with each routine.
                            .map { label -> label.dropWhile { !it.isLetter() } }
                            .filter { it.isNotBlank() }
        return Triple(nightGoal, napGoal, behaviors)
    }

    // ── Sleep session tracking ────────────────────────────────────────
    suspend fun startSleepSession(startMs: Long) {
        dataStore.edit { prefs ->
            prefs[KEY_SLEEP_SESSION_START]  = startMs
            prefs[KEY_SLEEP_SESSION_ACTIVE] = true
        }
    }

    suspend fun endSleepSession(endMs: Long) {
        val prefs = dataStore.data.first()
        val startMs = prefs[KEY_SLEEP_SESSION_START] ?: return
        val active  = prefs[KEY_SLEEP_SESSION_ACTIVE] ?: false
        if (!active) return
        val hours = (endMs - startMs) / (1000f * 60 * 60)
        if (hours < 1f) { // ignore micro-sessions
            dataStore.edit { it[KEY_SLEEP_SESSION_ACTIVE] = false }
            return
        }
        val today  = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date(endMs))
        val entry  = """{"date":"$today","hours":${"%.2f".format(hours)},"start":$startMs,"end":$endMs}"""
        val existing = (prefs[KEY_SLEEP_HISTORY] ?: "[]").trimStart('[').trimEnd(']')
        val updated  = if (existing.isBlank()) "[$entry]" else "[$existing,$entry]"
        dataStore.edit { p ->
            p[KEY_SLEEP_HISTORY]       = updated
            p[KEY_SLEEP_SESSION_ACTIVE]= false
        }
    }

    suspend fun loadTodaySleepHours(): Float {
        return try {
            val prefs = dataStore.data.first()
            // If session active right now, return elapsed so far
            val active = prefs[KEY_SLEEP_SESSION_ACTIVE] ?: false
            if (active) {
                val start = prefs[KEY_SLEEP_SESSION_START] ?: return 0f
                return ((System.currentTimeMillis() - start) / (1000f * 60 * 60)).coerceAtMost(16f)
            }
            val history = prefs[KEY_SLEEP_HISTORY] ?: return 0f
            val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date())
            // Parse last entry that matches today
            val regex = Regex(""""date"\s*:\s*"($today)"\s*,\s*"hours"\s*:\s*([\d.]+)""")
            val matches = regex.findAll(history).toList()
            matches.lastOrNull()?.groupValues?.get(2)?.toFloatOrNull() ?: 0f
        } catch (_: Exception) { 0f }
    }

    suspend fun loadSleepHistory(days: Int = 7): List<Pair<String, Float>> {
        return try {
            val history = dataStore.data.first()[KEY_SLEEP_HISTORY] ?: return emptyList()
            val regex = Regex(""""date"\s*:\s*"([^"]+)"\s*,\s*"hours"\s*:\s*([\d.]+)""")
            regex.findAll(history).map {
                Pair(it.groupValues[1], it.groupValues[2].toFloat())
            }.toList().takeLast(days)
        } catch (_: Exception) { emptyList() }
    }

    suspend fun isSleepSessionActive(): Boolean =
        dataStore.data.first()[KEY_SLEEP_SESSION_ACTIVE] ?: false

    suspend fun getSleepSessionStart(): Long =
        dataStore.data.first()[KEY_SLEEP_SESSION_START] ?: 0L

    // ── Health Connect grant persistence ──────────────────────────────
    val isHcGranted: Flow<Boolean> = dataStore.data
        .map { prefs -> prefs[KEY_HC_GRANTED] ?: false }

    suspend fun setHcGranted(granted: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_HC_GRANTED] = granted }
    }

    // ── Step counter daily baseline ───────────────────────────────────
    // TYPE_STEP_COUNTER is cumulative since last boot. We store the baseline
    // at midnight so: today_steps = current_cumulative − baseline.
    // If the device rebooted (cumulative < baseline), treat baseline = 0.

    private fun todayDateStr(): String =
        java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date())

    /**
     * Returns daily step count from sensor: current cumulative minus midnight baseline.
     * Call with the raw TYPE_STEP_COUNTER value.
     * Automatically saves a new baseline when the date changes.
     */
    suspend fun getDailySteps(currentCumulative: Long): Long {
        if (currentCumulative < 0L) return -1L
        val prefs    = dataStore.data.first()
        val today    = todayDateStr()
        val savedDate = prefs[KEY_STEP_BASELINE_DATE] ?: ""
        val baseline  = prefs[KEY_STEP_BASELINE] ?: 0L

        return when {
            savedDate != today -> {
                // New day — set baseline to current reading; steps today = 0 at this moment
                dataStore.edit { p ->
                    p[KEY_STEP_BASELINE]      = currentCumulative
                    p[KEY_STEP_BASELINE_DATE] = today
                }
                0L
            }
            currentCumulative < baseline -> {
                // Device rebooted — counter reset; treat baseline as 0 for this reading
                dataStore.edit { p ->
                    p[KEY_STEP_BASELINE]      = 0L
                    p[KEY_STEP_BASELINE_DATE] = today
                }
                currentCumulative
            }
            else -> currentCumulative - baseline
        }
    }

    /** Force-reset the step baseline to now (call at midnight or first launch of day). */
    suspend fun resetStepBaseline(currentCumulative: Long) {
        dataStore.edit { p ->
            p[KEY_STEP_BASELINE]      = currentCumulative.coerceAtLeast(0L)
            p[KEY_STEP_BASELINE_DATE] = todayDateStr()
        }
    }

    // ── Last HC snapshot date — day-change detection in service ───────

    suspend fun getLastSnapshotDate(): String =
        dataStore.data.first()[KEY_LAST_SNAPSHOT_DATE] ?: ""

    suspend fun setLastSnapshotDate(date: String) {
        dataStore.edit { p -> p[KEY_LAST_SNAPSHOT_DATE] = date }
    }

    /** Returns true if [getLastSnapshotDate] is not today — triggers a fresh HC fetch. */
    suspend fun isNewDay(): Boolean = getLastSnapshotDate() != todayDateStr()

    // ── Health aggregator: source mode, cache, sensor fallback ─────────────

    /** "auto" (default) | "health_connect" | "device_sensors" */
    val healthSourceMode: Flow<String> = dataStore.data.map { it[KEY_HEALTH_SOURCE_MODE] ?: "auto" }

    suspend fun setHealthSourceMode(mode: String) {
        dataStore.edit { p -> p[KEY_HEALTH_SOURCE_MODE] = mode }
    }

    suspend fun getHealthSourceMode(): String =
        dataStore.data.first()[KEY_HEALTH_SOURCE_MODE] ?: "auto"

    /** Cache last-good snapshot fields as a simple "k=v|k=v" string so cards aren't blank after reboot. */
    suspend fun cacheHealthSnapshot(fields: Map<String, String>) {
        dataStore.edit { p ->
            p[KEY_HEALTH_CACHE] = fields.entries.joinToString("|") { "${it.key}=${it.value}" }
        }
    }

    /** Returns cached fields regardless of date — used when truly nothing else is available. */
    suspend fun getCachedHealthSnapshotAnyAge(): Map<String, String> {
        val raw = dataStore.data.first()[KEY_HEALTH_CACHE] ?: return emptyMap()
        return raw.split("|").mapNotNull {
            val idx = it.indexOf('=')
            if (idx <= 0) null else it.substring(0, idx) to it.substring(idx + 1)
        }.toMap()
    }

    // ── Stealth mode ─────────────────────────────────────────────────────

    val isStealthModeEnabled: Flow<Boolean> = dataStore.data.map { it[KEY_STEALTH_MODE] ?: false }

    suspend fun setStealthModeEnabled(enabled: Boolean) {
        dataStore.edit { p -> p[KEY_STEALTH_MODE] = enabled }
    }
}
