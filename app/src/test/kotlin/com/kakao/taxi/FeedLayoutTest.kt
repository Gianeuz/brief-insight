// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import org.junit.Assert.*
import org.junit.Test

class FeedLayoutTest {
    private val morning = FeedLayout.defaults(Edition.Morning)

    @Test fun defaultsKeepEveryCardAndAdaptToTheEdition() {
        Edition.entries.forEach {
            val cards = FeedLayout.defaults(it).visible
            assertEquals(FeedCard.entries.size, cards.size)
            assertEquals(FeedCard.entries.toSet(), cards.toSet())
        }
        assertEquals(FeedCard.Weather, morning.visible.first())
        assertEquals(FeedCard.Tomorrow, FeedLayout.defaults(Edition.Night).visible.first())
    }

    @Test fun pinHideRestoreAndReorderSurviveRestart() {
        val layout = morning.togglePin(FeedCard.News).toggleVisibility(FeedCard.Trip)
            .toggleVisibility(FeedCard.Energy)
            .move(FeedCard.Calendar, -1, Edition.Morning).copy(compact = true)
        assertEquals(listOf(FeedCard.News, FeedCard.Calendar, FeedCard.Weather), layout.visible.take(3))
        assertEquals(layout, FeedLayout.decode(layout.encode(), Edition.Morning))
        assertFalse(FeedCard.Trip in layout.visible)
        assertTrue(FeedCard.Trip in layout.toggleVisibility(FeedCard.Trip).visible)
        assertFalse(FeedCard.News in layout.toggleVisibility(FeedCard.News).pinned)
    }

    @Test fun pinnedCardsStayTogetherAndMoveWithinTheirGroup() {
        val layout = morning.togglePin(FeedCard.Music).togglePin(FeedCard.News)
        assertEquals(layout, layout.move(FeedCard.Weather, -1, Edition.Morning))
        assertEquals(layout, layout.move(FeedCard.News, -1, Edition.Morning))
        assertEquals(FeedCard.Music, layout.move(FeedCard.Music, -1, Edition.Morning).visible.first())
    }

    @Test fun restoredLayoutsIgnoreUnknownIdsAndAddNewCardsOnce() {
        assertEquals(morning, FeedLayout.decode("invalid", Edition.Morning))
        val restored = FeedLayout.decode("Music,Music,Old|Week|Week,Music|true", Edition.Morning)
        assertEquals(FeedCard.entries.size, restored.order.size)
        assertEquals(setOf(FeedCard.Music), restored.pinned)
        assertEquals(FeedCard.Music, restored.visible.first())
        assertTrue(restored.compact)
    }

    @Test fun savedMiddayOrderControlsTheFeedEvenWhenSomeCardsHaveNoData() {
        val edition = Edition.Midday
        val layout = FeedLayout.defaults(edition)
            .move(FeedCard.Weather, -1, edition)
            .togglePin(FeedCard.Highlights)
            .toggleVisibility(FeedCard.News)
        val available = setOf(FeedCard.Weather, FeedCard.Calendar, FeedCard.Highlights, FeedCard.News)
        val restored = FeedLayout.decode(layout.encode(), edition)
        assertEquals(listOf(FeedCard.Highlights, FeedCard.Weather, FeedCard.Calendar),
            restored.visibleFor(edition).filter { it in available })
    }

    @Test fun draggingAcrossCardsFromAnotherEditionMovesOneVisibleRow() {
        val layout = FeedLayout.decode("Weather,Energy,Moments,Calendar|||false", Edition.Midday)
        val moved = layout.move(FeedCard.Calendar, -1, Edition.Midday)
        assertEquals(listOf(FeedCard.Calendar, FeedCard.Weather), moved.visibleFor(Edition.Midday).take(2))
        assertTrue(FeedCard.Energy in moved.visibleFor(Edition.Morning))
        assertTrue(FeedCard.Moments in moved.visibleFor(Edition.Night))
        assertFalse(FeedCard.Calendar in moved.visibleFor(Edition.Evening))
    }

    @Test fun everyEditionCanMoveTheLastCardToTheTopAndBack() {
        for (edition in Edition.entries) {
            val layout = FeedLayout.defaults(edition)
            val cards = layout.visibleFor(edition)
            var moved = layout
            repeat(cards.lastIndex) { moved = moved.move(cards.last(), -1, edition) }
            assertEquals(listOf(cards.last()) + cards.dropLast(1),
                FeedLayout.decode(moved.encode(), edition).visibleFor(edition))
            repeat(cards.lastIndex) { moved = moved.move(cards.last(), 1, edition) }
            assertEquals(layout, moved)
        }
    }
}
