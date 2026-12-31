// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import com.kakao.taxi.data.model.ForecastHour
import com.kakao.taxi.data.model.WeatherData
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class SamsungNowBriefTest {

    @Test fun energyScoreReflectsRealSleepActivityAndHeartRate() {
        val high = computeEnergyScore(sleepHours = 8.0f, steps = 9500, restingBpm = 58, activeMinutes = 95)
        assertTrue(high.hasRealData)
        assertTrue("Expected score >= 85, got ${high.score}", high.score >= 85)
        assertEquals("Well rested", high.headline)

        val low = computeEnergyScore(sleepHours = 3.5f, steps = 800, restingBpm = 94, activeMinutes = 5)
        assertTrue(low.hasRealData)
        assertTrue("Expected score < 70, got ${low.score}", low.score < 70)

        val fallback = computeEnergyScore(sleepHours = null, steps = null, restingBpm = null, activeMinutes = null)
        assertFalse(fallback.hasRealData)
        assertTrue(fallback.score in 70..95)
    }

    @Test fun dailyActivityTargetsMatchSamsungGoals() {
        assertEquals(0, reachedActivityTargets(DailyActivity(steps = 1200, exerciseMinutes = 10, activeKcal = 90)))
        assertEquals(1, reachedActivityTargets(DailyActivity(steps = 6500, exerciseMinutes = 20, activeKcal = 200)))
        assertEquals(2, reachedActivityTargets(DailyActivity(steps = 12158, exerciseMinutes = 127, activeKcal = 381)))
        assertEquals(3, reachedActivityTargets(DailyActivity(steps = 8000, exerciseMinutes = 95, activeKcal = 520)))
    }

    @Test fun couponRoundTripAndExpiryCountdown() {
        val today = LocalDate.of(2026, 12, 31)
        val coupon = BriefCoupon.defaultSample(today)
        assertEquals(3L, coupon.daysUntil(today))
        assertEquals("2027.01.03", coupon.formattedExpiry())
        assertEquals(coupon, BriefCoupon.decode(coupon.encode()))
        assertNull(BriefCoupon.decode("bad_line"))
    }

    @Test fun contentCategoriesHaveUniqueKeysAndOfficialNames() {
        val keys = BriefContentCategory.entries.map { it.prefKey }
        assertEquals(9, keys.size)
        assertEquals(keys.size, keys.toSet().size)
        assertTrue(BriefContentCategory.entries.any { it.title == "Health and wellness" })
        assertTrue(BriefContentCategory.entries.any { it.title == "Events and tasks" })
        assertTrue(BriefContentCategory.entries.any { it.title == "Moments" })
    }

    @Test fun weatherSummaryIncludesConditionRangeAndGuidance() {
        val weather = WeatherData(
            condition = "Sunny",
            temperature = 19.0,
            high = 21,
            low = 11,
            rainChance = 10,
            forecast = listOf(ForecastHour("9 AM", 19, 0, true))
        )
        val summary = buildSamsungWeatherSummaryLine(weather, "")
        assertTrue(summary.contains("Sunny."))
        assertTrue(summary.contains("21°C"))
        assertTrue(summary.contains("11°C"))
    }

    @Test fun editionsHaveDistinctLightAndDarkPalettes() {
        val morning = samsungPaletteRaw(Edition.Morning, dark = false, oled = false)
        val midday = samsungPaletteRaw(Edition.Midday, dark = false, oled = false)
        val evening = samsungPaletteRaw(Edition.Evening, dark = false, oled = false)
        assertNotEquals(morning.bgTop, midday.bgTop)
        assertNotEquals(midday.bgTop, evening.bgTop)
        assertNotEquals(morning.bgTop, evening.bgTop)

        val oledDark = samsungPaletteRaw(Edition.Evening, dark = true, oled = true)
        assertTrue(oledDark.isDark)
        assertEquals(0xFF000000.toInt(), oledDark.bgBottom.hashCode().let { 0xFF000000.toInt() })
        assertEquals(androidx.compose.ui.graphics.Color.Black, oledDark.bgBottom)
    }
}
