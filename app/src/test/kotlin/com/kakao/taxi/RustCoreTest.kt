package com.kakao.taxi

import androidx.health.connect.client.records.SleepSessionRecord.Stage
import com.kakao.taxi.data.repository.HealthConnectRepository.SleepStageBreakdown
import com.kakao.taxi.data.repository.SleepStats
import java.time.Instant
import kotlin.random.Random
import kotlin.system.measureNanoTime
import org.junit.Assert.*
import org.junit.Test

class RustCoreTest {
    private val native = java.lang.Boolean.getBoolean("brief.testNative")
    private val start = Instant.EPOCH
    private val end = start.plusSeconds(8 * 3600)
    private val cards = SlideKind.entries.map { it to Slide(it.name) }
    private val highlights = Signals("Storms near noon", 8, eventTime = "9 AM", soon = true,
        steps = 7000, earlyAlarm = "5 AM").highlights()

    private fun stages(count: Int) = List(count) { i ->
        val from = start.plusSeconds(i * 120L)
        Stage(from, from.plusSeconds(119), i % 8)
    }

    @Test fun stageTypesAndPartialMinutes() {
        val expected = SleepStageBreakdown(480, 4, 1, 1, 1, 2, 0, start, end, true)
        assertEquals(expected, SleepStats.breakdown(start, end, stages(8)))
        assertEquals(expected, SleepStats.breakdown(start, end, stages(8), false))
        assertEquals(SleepStageBreakdown(480, 480, 0, 0, 0, 0, 100, start, end, false),
            SleepStats.breakdown(start, end, emptyList()))
        if (native) {
            assertArrayEquals(longArrayOf(4, 1, 1, 1, 2),
                RustCore.sleep(LongArray(16) { if (it % 2 == 0) it / 2L else 1L }))
            assertNull(RustCore.sleep(longArrayOf(1)))
        }
    }

    @Test fun batchesMatchKotlin() {
        val random = Random(35)
        repeat(100) {
            val input = stages(random.nextInt(1, 240)).map {
                Stage(it.startTime, it.startTime.plusSeconds(random.nextLong(1, 121)), random.nextInt(8))
            }
            assertEquals(SleepStats.breakdown(start, end, input, false),
                SleepStats.breakdown(start, end, input, true))
            val shuffled = (cards + cards.first()).shuffled(random)
            val tied = highlights.map { it.copy(priority = random.nextInt(3)) }
            assertEquals(rotateCards(shuffled, tied, true, false), rotateCards(shuffled, tied, true, true))
        }
        if (native) assertArrayEquals(intArrayOf(1, 2, 0), RustCore.rank(intArrayOf(1, 2, 2)))
    }

    @Volatile private var result: Any? = null

    @Test fun compareHostTimings() {
        if (!native) return
        val input = stages(240)
        fun compare(label: String, operation: (Boolean) -> Any) {
            repeat(10000) { result = operation(it % 2 == 0) }
            fun median(enabled: Boolean) = List(51) {
                measureNanoTime { repeat(100) { result = operation(enabled) } } / 100
            }.sorted()[25]
            println("$label median ns Kotlin=${median(false)} JNI=${median(true)}")
        }
        compare("240 stages") { SleepStats.breakdown(start, end, input, it) }
        compare("8 cards") { rotateCards(cards, highlights, true, it) }
    }
}
