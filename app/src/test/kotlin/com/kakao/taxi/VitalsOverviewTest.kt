// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import org.junit.Assert.assertEquals
import org.junit.Test

class VitalsOverviewTest {
    @Test fun durationsKeepMinutesAndOmitEmptyUnits() {
        assertEquals("0m", vitalDuration(0))
        assertEquals("59m", vitalDuration(59))
        assertEquals("2h", vitalDuration(120))
        assertEquals("4h 38m", vitalDuration(278))
        assertEquals("7h 30m", vitalDuration(450))
    }
}
