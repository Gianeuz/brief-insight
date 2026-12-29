// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import com.kakao.taxi.service.BriefArt

private const val MINUTE = 60_000L

/** The forecast location can have a different sunset from the phone's evening theme. */
internal fun skyPeriod(now: Long, rise: Long, set: Long, fallback: BriefArt): BriefArt {
    if (rise <= 0 || set <= rise || now !in rise - 12 * 60 * MINUTE..set + 12 * 60 * MINUTE) return fallback
    return when {
        now < rise - 30 * MINUTE || now >= set + 90 * MINUTE -> BriefArt.NIGHT
        now < rise + (set - rise) / 2 -> BriefArt.MORNING
        now < set - 90 * MINUTE -> BriefArt.AFTERNOON
        else -> BriefArt.EVENING
    }
}

// Extend the daytime arc into twilight so the entire disc passes behind the ridge.
internal fun sceneElevation(period: BriefArt, now: Long, rise: Long, set: Long): Float? {
    if (period == BriefArt.NIGHT || rise <= 0 || set <= rise) return null
    val twilight = when {
        period == BriefArt.MORNING && now < rise -> rise - now
        period == BriefArt.EVENING && now > set -> now - set
        else -> return solarHeight(now, rise, set)
    }
    if (twilight > 90 * MINUTE) return null
    return -.45f * (twilight / 1_800_000f).coerceAtMost(1f)
}

/** In the 400 × 160 landscape the sun disappears behind the distant ridge at y=116. */
internal fun sunPosition(period: BriefArt, elevation: Float?, progress: Float): Float {
    val y = if (elevation != null) 94f - 54f * elevation else when (period) {
        BriefArt.MORNING -> 69f
        BriefArt.EVENING -> 81f
        else -> 49f
    }
    val start = when (period) {
        BriefArt.MORNING -> 119f
        BriefArt.EVENING -> 42f
        else -> y
    }
    return start + (y - start) * progress
}

internal fun rainCount(code: Int?) = when (code) {
    51, 53, 55, 56, 57 -> 24
    65, 67, 82, 95, 96, 99 -> 80
    else -> 48
}
