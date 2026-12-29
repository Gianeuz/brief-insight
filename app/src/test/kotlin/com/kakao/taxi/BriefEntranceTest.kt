// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import com.kakao.taxi.service.BriefArt
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class BriefEntranceTest {
    private val date = LocalDate.of(2026, 12, 31)

    @Test fun editionChangesAtLocalBoundaries() {
        assertEquals(BriefArt.NIGHT, BriefArt.atHour(3))
        assertEquals(BriefArt.MORNING, BriefArt.atHour(4))
        assertEquals(BriefArt.AFTERNOON, BriefArt.atHour(12))
        assertEquals(BriefArt.EVENING, BriefArt.atHour(17))
        assertEquals(BriefArt.NIGHT, BriefArt.atHour(21))
    }

    @Test fun recapSpansMidnightAndResetsNextNight() {
        val next = date.plusDays(1)
        val night = editionDay(date, 21, Edition.Night)
        assertEquals(night, editionDay(next, 0, Edition.Night))
        assertEquals(night, editionDay(next, 3, Edition.Night))
        assertNotEquals(night, editionDay(next, 21, Edition.Night))
        assertEquals(next.toEpochDay(), editionDay(next, 4, Edition.Morning))
    }

    @Test fun eachEditionHasItsOwnDailySlot() {
        val seen = mutableMapOf<Edition, Long>()
        fun open(edition: Edition, day: LocalDate, hour: Int): Boolean {
            val id = editionDay(day, hour, edition)
            return seen.put(edition, id) != id
        }
        Edition.entries.zip(listOf(4, 12, 17, 21)).forEach { (edition, hour) ->
            assertTrue(open(edition, date, hour))
            assertFalse(open(edition, date, hour + 1))
            assertTrue(open(edition, date.plusDays(1), hour))
        }
    }
}
