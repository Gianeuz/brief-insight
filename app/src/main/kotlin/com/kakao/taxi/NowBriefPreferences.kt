// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/**
 * Samsung One UI 7 "Content to include" categories shown in Now brief settings.
 * Each category carries its official One UI circular badge color and description.
 */
internal enum class BriefContentCategory(
    val title: String,
    val subtitle: String,
    val badgeColor: Color,
    val defaultEnabled: Boolean = true
) {
    HealthAndWellness(
        "Health and wellness",
        "Energy score, daily activity targets, and sleep recovery",
        Color(0xFF28C35D)
    ),
    Finance(
        "Finance",
        "Expiring coupons, offers, and daily reminders",
        Color(0xFF22B89A)
    ),
    Travel(
        "Travel",
        "Departure times, commute alerts, and weather outlook",
        Color(0xFF39A2F2)
    ),
    EventsAndTasks(
        "Events and tasks",
        "Calendar schedule and today's checklists",
        Color(0xFF3B7EF6)
    ),
    Routine(
        "Routine",
        "Suggested routines like Driving and Wind down",
        Color(0xFF5D6BF2)
    ),
    DigitalWellbeing(
        "Digital Wellbeing",
        "Screen time summary and usage balance",
        Color(0xFF2DC36F)
    ),
    Communication(
        "Communication",
        "Smart highlights, notifications, and daily summary",
        Color(0xFF1EB8A2)
    ),
    Moments(
        "Moments",
        "Memorable photo moments captured today",
        Color(0xFF2DA8E9)
    ),
    GalleryStories(
        "Gallery stories",
        "News stories, weather briefing, and music suggestions",
        Color(0xFFF35B78)
    );

    val prefKey get() = "include_$name"
}

/**
 * Saved coupon / wallet item surfaced in the Midday & Afternoon brief
 * just like Samsung Wallet's "This coupon expires in X days" card.
 */
internal data class BriefCoupon(
    val id: String,
    val merchant: String,
    val title: String,
    val expiresOn: LocalDate,
    val used: Boolean = false
) {
    fun daysUntil(today: LocalDate): Long = ChronoUnit.DAYS.between(today, expiresOn)

    fun formattedExpiry(): String = expiresOn.format(DateTimeFormatter.ofPattern("yyyy.MM.dd"))

    fun encode(): String = listOf(
        id.replace("|", ""),
        merchant.replace("|", ""),
        title.replace("|", ""),
        expiresOn.toString(),
        if (used) "1" else "0"
    ).joinToString("|")

    companion object {
        fun decode(line: String): BriefCoupon? = runCatching {
            val parts = line.split('|', limit = 5)
            if (parts.size < 4) return null
            BriefCoupon(
                id = parts[0].ifBlank { "coupon" },
                merchant = parts[1].ifBlank { "Cafe" },
                title = parts[2].ifBlank { return null },
                expiresOn = LocalDate.parse(parts[3]),
                used = parts.getOrNull(4) == "1"
            )
        }.getOrNull()

        fun defaultSample(today: LocalDate = LocalDate.now()): BriefCoupon = BriefCoupon(
            id = "sample_latte",
            merchant = "Blue Book Cafe",
            title = "Special Latte Coupon 50%",
            expiresOn = today.plusDays(3),
            used = false
        )
    }
}

internal object NowBriefPrefs {
    private const val PREFS_NAME = "now_brief_ui"
    private const val KEY_WELCOME_DONE = "welcome_done"
    private const val KEY_EDITION_OVERRIDE = "edition_override"
    private const val KEY_DRIVING_SAVED = "driving_routine_saved"
    private const val KEY_COUPONS = "coupons_v1"
    private const val KEY_COUPONS_INITIALIZED = "coupons_initialized"

    fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isWelcomeDone(context: Context): Boolean =
        prefs(context).getBoolean(KEY_WELCOME_DONE, false)

    fun setWelcomeDone(context: Context, done: Boolean) {
        prefs(context).edit { putBoolean(KEY_WELCOME_DONE, done) }
    }

    /** Null means automatic time-of-day edition. */
    fun editionOverride(context: Context): Edition? {
        val raw = prefs(context).getString(KEY_EDITION_OVERRIDE, null) ?: return null
        return Edition.entries.firstOrNull { it.name == raw }
    }

    fun setEditionOverride(context: Context, edition: Edition?) {
        prefs(context).edit {
            if (edition == null) remove(KEY_EDITION_OVERRIDE)
            else putString(KEY_EDITION_OVERRIDE, edition.name)
        }
    }

    fun isCategoryEnabled(context: Context, category: BriefContentCategory): Boolean =
        prefs(context).getBoolean(category.prefKey, category.defaultEnabled)

    fun setCategoryEnabled(context: Context, category: BriefContentCategory, enabled: Boolean) {
        prefs(context).edit { putBoolean(category.prefKey, enabled) }
    }

    fun enabledCategories(context: Context): Set<BriefContentCategory> =
        BriefContentCategory.entries.filter { isCategoryEnabled(context, it) }.toSet()

    fun isDrivingRoutineSaved(context: Context): Boolean =
        prefs(context).getBoolean(KEY_DRIVING_SAVED, false)

    fun setDrivingRoutineSaved(context: Context, saved: Boolean) {
        prefs(context).edit { putBoolean(KEY_DRIVING_SAVED, saved) }
    }

    fun coupons(context: Context, today: LocalDate = LocalDate.now()): List<BriefCoupon> {
        val p = prefs(context)
        if (!p.getBoolean(KEY_COUPONS_INITIALIZED, false)) {
            val starter = listOf(BriefCoupon.defaultSample(today))
            saveCoupons(context, starter)
            return starter
        }
        val raw = p.getString(KEY_COUPONS, "").orEmpty()
        return raw.lines().mapNotNull(BriefCoupon::decode)
    }

    fun saveCoupons(context: Context, items: List<BriefCoupon>) {
        prefs(context).edit {
            putBoolean(KEY_COUPONS_INITIALIZED, true)
            putString(KEY_COUPONS, items.joinToString("\n") { it.encode() })
        }
    }
}

@Composable
internal fun rememberEnabledCategories(): Set<BriefContentCategory> {
    val context = LocalContext.current
    val prefs = remember(context) { NowBriefPrefs.prefs(context) }
    var categories by remember(prefs) { mutableStateOf(NowBriefPrefs.enabledCategories(context)) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            categories = NowBriefPrefs.enabledCategories(context)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return categories
}

@Composable
internal fun rememberEditionOverride(): Edition? {
    val context = LocalContext.current
    val prefs = remember(context) { NowBriefPrefs.prefs(context) }
    var override by remember(prefs) { mutableStateOf(NowBriefPrefs.editionOverride(context)) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            override = NowBriefPrefs.editionOverride(context)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return override
}

@Composable
internal fun rememberCoupons(today: LocalDate): List<BriefCoupon> {
    val context = LocalContext.current
    val prefs = remember(context) { NowBriefPrefs.prefs(context) }
    var items by remember(prefs, today) { mutableStateOf(NowBriefPrefs.coupons(context, today)) }
    DisposableEffect(prefs, today) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            items = NowBriefPrefs.coupons(context, today)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return items
}
