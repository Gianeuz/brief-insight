package com.kakao.taxi.data.repository

import com.kakao.taxi.RustCore
import com.kakao.taxi.data.repository.HealthConnectRepository.HeartRateResult

internal object HeartRateStats {
    fun summarize(samples: LongArray): HeartRateResult? =
        if (samples.isEmpty()) null else native(samples) ?: kotlinSummary(samples)

    internal fun native(samples: LongArray): HeartRateResult? {
        val values = RustCore.heart(samples) ?: return null
        return HeartRateResult(values[0], values[1], values[2], values[3], values[4])
    }

    internal fun kotlinSummary(samples: LongArray): HeartRateResult? {
        if (samples.isEmpty()) return null
        val counts = IntArray(256)
        var sum = 0L
        for (bpm in samples) {
            if (bpm !in 0L..255L) {
                // Preserve the original calculation outside the histogram range.
                val sorted = samples.sortedArray()
                return HeartRateResult(sorted[sorted.size / 10].toInt(), sorted.last().toInt(),
                    sorted.first().toInt(), samples.last().toInt(), (sorted.sum() / sorted.size).toInt())
            }
            counts[bpm.toInt()]++
            sum += bpm
        }
        var rank = samples.size / 10
        var resting = 0
        while (rank >= counts[resting]) rank -= counts[resting++]
        return HeartRateResult(
            restingBpm = resting,
            maxBpm = counts.indexOfLast { it != 0 },
            minBpm = counts.indexOfFirst { it != 0 },
            latestBpm = samples.last().toInt(),
            avgBpm = (sum / samples.size).toInt()
        )
    }
}
