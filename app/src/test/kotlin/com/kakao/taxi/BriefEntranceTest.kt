// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import com.kakao.taxi.service.BriefArt
import org.junit.Assert.*
import org.junit.Test

class BriefEntranceTest {

    @Test fun editionChangesAtLocalBoundaries() {
        assertEquals(BriefArt.NIGHT, BriefArt.atHour(3))
        assertEquals(BriefArt.MORNING, BriefArt.atHour(4))
        assertEquals(BriefArt.AFTERNOON, BriefArt.atHour(12))
        assertEquals(BriefArt.EVENING, BriefArt.atHour(17))
        assertEquals(BriefArt.NIGHT, BriefArt.atHour(21))
    }

    @Test fun cardsEnterInOrderAndStayVisible() {
        assertEquals(0f, cardOpacity(120f, 120), 0f)
        assertEquals(.5f, cardOpacity(260f, 120), 0f)
        assertEquals(0f, cardOpacity(260f, 300), 0f)
        assertEquals(1f, cardOpacity(1400f, 900), 0f)
    }

    @Test fun stillModeShowsCompleteActivityRings() {
        assertEquals(1f, BriefEntrance.Still.ringProgress(), 0f)
    }

    @Test fun insightRowsStartImmediatelyAndFinishWithin300ms() {
        assertEquals(0, insightDelay(0))
        assertTrue(insightDelay(1) in 1 until insightDelay(2))
        assertTrue(insightDelay(2) + INSIGHT_DURATION_MS < 300)
    }
}
