package com.kakao.taxi.data.repository

import com.kakao.taxi.data.repository.HealthConnectRepository.HeartRateResult
import kotlin.random.Random
import kotlin.system.measureNanoTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HeartRateStatsTest {
    private val checkNative = java.lang.Boolean.getBoolean("brief.testNative")

    private fun reference(input: LongArray): HeartRateResult? {
        if (input.isEmpty()) return null
        val sorted = input.sorted()
        return HeartRateResult(sorted[(input.size * 0.10).toInt()].toInt(),
            sorted.last().toInt(), sorted.first().toInt(), input.last().toInt(),
            (sorted.sum() / sorted.size).toInt())
    }

    @Test fun matchesSortedCalculation() {
        val random = Random(35)
        for (size in listOf(0, 1, 2, 9, 10, 11, 99, 100, 1001, 86400)) {
            for (samples in listOf(LongArray(size) { 80 }, LongArray(size) { random.nextLong(256) })) {
                val expected = reference(samples)
                assertEquals(expected, HeartRateStats.kotlinSummary(samples))
                assertEquals(expected, HeartRateStats.summarize(samples))
                if (checkNative) assertEquals(expected, HeartRateStats.native(samples))
            }
        }
    }

    @Test fun unusualValuesUseGeneralCalculation() {
        val samples = longArrayOf(256, 50, -1, 45, 70)
        assertNull(HeartRateStats.native(samples))
        assertEquals(reference(samples), HeartRateStats.summarize(samples))
    }

    @Volatile private var result: HeartRateResult? = null

    @Test fun compareHostTimings() {
        if (!checkNative) return
        val random = Random(35)
        for (size in listOf(1440, 86400)) {
            val input = LongArray(size) { random.nextLong(45, 160) }
            // Warm the JVM before comparing JIT-compiled Kotlin with native code.
            repeat(if (size == 1440) 12000 else 300) {
                result = HeartRateStats.kotlinSummary(input)
                result = HeartRateStats.summarize(input)
            }
            fun median(operation: (LongArray) -> HeartRateResult?): Long {
                repeat(if (size == 1440) 500 else 50) { result = operation(input) }
                return List(51) { measureNanoTime { result = operation(input) } }.sorted()[25]
            }
            println("Samples=$size median ns sorted=${median(::reference)} " +
                "Kotlin=${median(HeartRateStats::kotlinSummary)} JNI=${median(HeartRateStats::summarize)}")
        }
    }
}
