// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import org.junit.Assert.*
import org.junit.Test

class WidgetSizeTest {
    @Test fun lockPillFitsShortFramesAndHandlesMissingBounds() {
        assertEquals(61, lockPillHeight(NOW_BAR_HEIGHT, 99))
        assertEquals(36, lockPillHeight(NOW_BAR_HEIGHT, 36))
        assertEquals(45, lockPillHeight(45, 0))
        assertEquals(26, lockPillHeight(1, 99))
        assertEquals(90, lockPillHeight(120, 200))
    }

    @Test fun autoRespondsToEitherAxis() {
        assertFalse(WidgetSize(156, 78).expanded("Auto"))
        assertTrue(WidgetSize(244, 78).expanded("Auto"))
        assertTrue(WidgetSize(156, 177).expanded("Auto"))
        assertTrue(WidgetSize(334, 177).expanded("Auto"))
    }
    @Test fun explicitChoiceOverridesAuto() {
        assertFalse(WidgetSize(334, 177).expanded("Compact"))
        assertTrue(WidgetSize(156, 78).expanded("Expanded"))
    }
}
