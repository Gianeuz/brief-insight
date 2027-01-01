// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import androidx.compose.runtime.mutableStateOf
import com.kakao.taxi.service.BriefArt
import org.junit.Assert.*
import org.junit.Test

class BriefEntranceTest {

    @Test fun displayPreferenceKeepsNativeFractionalRatesAndLeavesStandardDisplaysAlone() {
        assertNull(briefRefreshRate(emptyList()))
        assertNull(briefRefreshRate(listOf(30f, 59.94f, 60f)))
        assertEquals(90f, briefRefreshRate(listOf(90f, 60f)))
        assertEquals(119.88f, briefRefreshRate(listOf(90f, 119.88f, 60f)))
        assertEquals(120f, briefRefreshRate(listOf(60f, 144f, 120f, 90f)))
    }

    @Test fun openingUsesTheSameTimelineAtEveryRefreshRate() {
        for (hz in listOf(60, 90, 120)) {
            val elapsed = mutableStateOf(0f)
            val opening = BriefOpening(elapsed)
            for (frame in 0..3 * hz) {
                val ms = frame * 1000f / hz
                elapsed.value = ms
                assertEquals(ms >= 1680f, opening.showCards)
                assertEquals((ms / 1800f).coerceAtMost(1f), opening.header, 0f)
                assertEquals((ms / 2600f).coerceAtMost(1f), opening.sweep, 0f)
                assertEquals(((ms - 2300f) / 600f).coerceIn(0f, 1f), opening.cards.ringProgress(), .00001f)
            }
        }
    }

    @Test fun editionChangesAtLocalBoundaries() {
        assertEquals(BriefArt.NIGHT, BriefArt.atHour(3))
        assertEquals(BriefArt.MORNING, BriefArt.atHour(4))
        assertEquals(BriefArt.AFTERNOON, BriefArt.atHour(12))
        assertEquals(BriefArt.EVENING, BriefArt.atHour(17))
        assertEquals(BriefArt.EVENING, BriefArt.atHour(21))
        assertEquals(BriefArt.NIGHT, BriefArt.atHour(22))
        assertEquals(BriefArt.NIGHT, BriefArt.atHour(0))
    }

    @Test fun widgetPreviewsMatchTheNightBoundary() {
        assertTrue(BriefArt.atHour(21).scheduleLabel.endsWith("5 PM – 10 PM"))
        assertTrue(BriefArt.atHour(22).scheduleLabel.endsWith("10 PM – 4 AM"))
    }

    @Test fun lockSparkleWaitsFiveMinutesWithoutBlockingTheGradient() {
        assertTrue(sparkleDue(-1L, 0L))
        val last = 12_000L
        for (elapsed in listOf(0L, 6_000L, 30_000L, 299_999L)) {
            assertFalse(sparkleDue(last, last + elapsed))
        }
        assertTrue(sparkleDue(last, last + 300_000L))
        assertTrue(sparkleDue(last, 1L))
        for (art in BriefArt.entries) {
            assertEquals(art.motionLayer(), art.lockLayer(intro = false))
            assertNotEquals(0, SlideOptions().gradientResource(art, true))
        }
    }

    @Test fun lateNightLockScreenUsesStarsAcrossMidnight() {
        for (hour in listOf(22, 23, 0, 3)) {
            val art = BriefArt.atHour(hour)
            assertEquals(R.drawable.brief_lock_night, art.lockLayer(intro = true))
            assertEquals(R.drawable.brief_layer_stars, art.lockLayer(intro = false))
        }
    }

    @Test fun classicGradientsFollowThePeriodAndMotionSettings() {
        val classic = SlideOptions(opacity = 65)
        val expected = listOf(R.drawable.brief_gradient_morning, R.drawable.brief_gradient_afternoon,
            R.drawable.brief_gradient_evening, R.drawable.brief_gradient_night)
        assertEquals(expected, BriefArt.entries.map { classic.gradientResource(it, true) })
        for (period in BriefArt.entries) {
            assertEquals(0, classic.gradientResource(period, false))
            assertEquals(0, classic.copy(motion = false).gradientResource(period, true))
            assertEquals(0, classic.copy(opacity = 0).gradientResource(period, true))
            assertEquals(0, classic.copy(adaptive = true).gradientResource(period, true))
        }
    }

    @Test fun cardsEnterInOrderAndStayVisible() {
        assertEquals(0f, cardOpacity(120f, 120), 0f)
        assertEquals(.5f, cardOpacity(260f, 120), 0f)
        assertEquals(0f, cardOpacity(260f, 300), 0f)
        assertEquals(1f, cardOpacity(1400f, 900), 0f)
    }

    @Test fun openingStagesHeaderBeforeCardsAndFinishesWithGradient() {
        val elapsed = mutableStateOf(900f)
        val opening = BriefOpening(elapsed)
        assertEquals(.5f, opening.header, 0f)
        assertFalse(opening.showCards)
        elapsed.value = 1800f
        assertTrue(opening.showCards)
        assertEquals(1f, opening.header, 0f)
        assertTrue(opening.sweep < 1f)
        assertEquals(0f, opening.cards.ringProgress(), 0f)
        elapsed.value = 3000f
        assertEquals(1f, opening.sweep, 0f)
        assertEquals(1f, opening.cards.ringProgress(), 0f)
    }

    @Test fun stillOpeningSkipsAllDelays() {
        assertEquals(1f, BriefOpening.Still.header, 0f)
        assertEquals(1f, BriefOpening.Still.sweep, 0f)
        assertTrue(BriefOpening.Still.showCards)
        assertSame(BriefEntrance.Still, BriefOpening.Still.cards)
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
