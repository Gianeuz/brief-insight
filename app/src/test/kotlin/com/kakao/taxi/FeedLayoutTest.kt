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
            .move(FeedCard.Calendar, -1).copy(compact = true)
        assertEquals(listOf(FeedCard.News, FeedCard.Calendar, FeedCard.Weather), layout.visible.take(3))
        assertEquals(layout, FeedLayout.decode(layout.encode(), Edition.Morning))
        assertFalse(FeedCard.Trip in layout.visible)
        assertTrue(FeedCard.Trip in layout.toggleVisibility(FeedCard.Trip).visible)
        assertFalse(FeedCard.News in layout.toggleVisibility(FeedCard.News).pinned)
    }

    @Test fun pinnedCardsStayTogetherAndMoveWithinTheirGroup() {
        val layout = morning.togglePin(FeedCard.Music).togglePin(FeedCard.News)
        assertEquals(layout, layout.move(FeedCard.Weather, -1))
        assertEquals(layout, layout.move(FeedCard.News, -1))
        assertEquals(FeedCard.Music, layout.move(FeedCard.Music, -1).visible.first())
    }

    @Test fun restoredLayoutsIgnoreUnknownIdsAndAddNewCardsOnce() {
        assertEquals(morning, FeedLayout.decode("invalid", Edition.Morning))
        val restored = FeedLayout.decode("Music,Music,Old|Week|Week,Music|true", Edition.Morning)
        assertEquals(FeedCard.entries.size, restored.order.size)
        assertEquals(setOf(FeedCard.Music), restored.pinned)
        assertEquals(FeedCard.Music, restored.visible.first())
        assertTrue(restored.compact)
    }
}
