// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import org.junit.Assert.*
import org.junit.Test

class LandscapeTest {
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
}
