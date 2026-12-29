// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import org.junit.Assert.assertEquals
import org.junit.Test

class HomeChoiceTest {
    @Test fun existingLayoutsArePreserved() {
        for (layout in listOf("Original", "Compact", "Expanded", "Auto")) {
            assertEquals(layout, HomeChoice.fromSaved(layout, null).layout)
        }
        assertEquals("Auto", HomeChoice.fromSaved(null, null).layout)
    }

    @Test fun switchingBackRestoresTheLastLandscapeSize() {
        val original = HomeChoice.fromSaved("Original", "Expanded")
        assertEquals("Original", original.layout)
        assertEquals("Expanded", original.copy(original = false).layout)
    }
}
