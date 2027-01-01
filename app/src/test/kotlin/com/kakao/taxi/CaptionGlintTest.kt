package com.kakao.taxi

import org.junit.Assert.assertEquals
import org.junit.Test

class CaptionGlintTest {
    @Test fun beamStartsAndEndsClearOfTheWholePhrase() {
        for (width in listOf(86f, 460f, 940f, 1460f)) {
            val radius = width * .32f
            assertEquals(-radius, captionGlintCenter(0f, width, radius), .001f)
            assertEquals(width / 2, captionGlintCenter(.5f, width, radius), .001f)
            assertEquals(width + radius, captionGlintCenter(1f, width, radius), .001f)
        }
    }
}
