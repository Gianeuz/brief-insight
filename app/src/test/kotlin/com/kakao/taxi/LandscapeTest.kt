// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import org.junit.Assert.*
import com.kakao.taxi.service.BriefArt
import org.junit.Test

class LandscapeTest {
    @Test fun clearNightMovesAndLoopsWithoutJumping() {
        assertEquals(0f, moonLift(0f), .001f)
        assertTrue(moonLift(.125f) > 3f)
        assertTrue(moonLift(.75f) < -3f)
        assertEquals(moonLift(0f), moonLift(1f), .001f)
        assertTrue(starIntensity(.125f, 0) > starIntensity(0f, 0))
        repeat(34) { i ->
            assertEquals(starIntensity(0f, i), starIntensity(1f, i), .001f)
        }
    }

    @Test fun weatherLayersMatchForecastCodes() {
        assertEquals(Sky.Clear, skyFor(null))
        assertEquals(Sky.Clouds, skyFor(3))
        assertEquals(Sky.Fog, skyFor(48))
        assertEquals(Sky.Rain, skyFor(81))
        assertEquals(Sky.Snow, skyFor(85))
        assertEquals(Sky.Storm, skyFor(96))
    }

    @Test fun solarArcRejectsMissingAndStaleData() {
        val rise = 21600000L
        val set = 64800000L
        assertNull(solarHeight(rise, 0, 0))
        assertNull(solarHeight(rise + 86400000L, rise, set))
        assertEquals(0f, solarHeight(rise, rise, set)!!, .001f)
        assertEquals(1f, solarHeight((rise + set) / 2, rise, set)!!, .001f)
        assertEquals(0f, solarHeight(set, rise, set)!!, .001f)
    }

    @Test fun sceneUsesLocalSunTimesInsteadOfFixedThemeHours() {
        val hour = 3_600_000L
        fun period(at: Long) = skyPeriod(at, 6 * hour, 18 * hour, BriefArt.AFTERNOON)
        assertEquals(BriefArt.NIGHT, period(5 * hour))
        assertEquals(BriefArt.MORNING, period(7 * hour))
        assertEquals(BriefArt.AFTERNOON, period(12 * hour))
        assertEquals(BriefArt.EVENING, period(17 * hour))
        assertEquals(BriefArt.EVENING, period(19 * hour))
        assertEquals(BriefArt.NIGHT, period(20 * hour))
        assertEquals(BriefArt.AFTERNOON, period(33 * hour))
        assertEquals(BriefArt.NIGHT, skyPeriod(7 * hour, 0, 0, BriefArt.NIGHT))
    }

    @Test fun sunriseAndSunsetTravelInOppositeDirectionsAndSettleBehindTheRidge() {
        val rise = 21_600_000L
        val set = 64_800_000L
        val morning = BriefArt.MORNING
        val evening = BriefArt.EVENING
        val dawn = sceneElevation(morning, rise + 3600000, rise, set)
        val dusk = sceneElevation(evening, set + 3600000, rise, set)
        assertTrue(sunPosition(morning, dawn, 0f) > 116f)
        assertTrue(sunPosition(morning, dawn, 1f) < 94f)
        assertTrue(sunPosition(evening, dusk, 0f) < 94f)
        assertTrue(sunPosition(evening, dusk, 1f) > 116f)
        assertNull(sceneElevation(BriefArt.NIGHT, set + 7200000, rise, set))
        assertEquals(94f, sunPosition(evening, sceneElevation(evening, set, rise, set), 1f), .001f)
    }

    @Test fun weatherIntensityChangesTheScene() {
        assertEquals(Sky.Clouds, skyFor(1))
        assertTrue(rainCount(51) < rainCount(61))
        assertTrue(rainCount(61) < rainCount(95))
    }
}
