package com.kakao.taxi.data.repository

import androidx.health.connect.client.records.SleepSessionRecord
import com.kakao.taxi.RustCore
import com.kakao.taxi.data.repository.HealthConnectRepository.SleepStageBreakdown
import java.time.Duration
import java.time.Instant

internal object SleepStats {
    fun breakdown(
        start: Instant,
        end: Instant,
        stages: List<SleepSessionRecord.Stage>,
        useRust: Boolean = RustCore.available
    ): SleepStageBreakdown {
        val bed = Duration.between(start, end).toMinutes()
        if (stages.isEmpty())
            return SleepStageBreakdown(bed, bed, 0L, 0L, 0L, 0L, 100, start, end, false)

        val totals = if (useRust) nativeTotals(stages) else null
        val (actual, deep, rem, light, awake) = totals ?: kotlinTotals(stages)
        val efficiency = if (bed > 0) ((actual * 100) / bed).toInt().coerceIn(0, 100) else 0
        return SleepStageBreakdown(bed, actual, deep, rem, light, awake, efficiency, start, end, true)
    }

    private fun nativeTotals(stages: List<SleepSessionRecord.Stage>): LongArray? {
        val pairs = LongArray(stages.size * 2)
        stages.forEachIndexed { i, stage ->
            pairs[i * 2] = stage.stage.toLong()
            pairs[i * 2 + 1] = Duration.between(stage.startTime, stage.endTime).toMinutes()
        }
        return RustCore.sleep(pairs)
    }

    private fun kotlinTotals(stages: List<SleepSessionRecord.Stage>): LongArray {
        var actual = 0L; var deep = 0L; var rem = 0L; var light = 0L; var awak = 0L
        for (st in stages) {
            val m = Duration.between(st.startTime, st.endTime).toMinutes()
            when (st.stage) {
                SleepSessionRecord.STAGE_TYPE_DEEP       -> { deep  += m; actual += m }
                SleepSessionRecord.STAGE_TYPE_REM        -> { rem   += m; actual += m }
                SleepSessionRecord.STAGE_TYPE_LIGHT      -> { light += m; actual += m }
                SleepSessionRecord.STAGE_TYPE_SLEEPING   -> {              actual += m }
                SleepSessionRecord.STAGE_TYPE_AWAKE,
                SleepSessionRecord.STAGE_TYPE_OUT_OF_BED -> { awak  += m }
            }
        }
        return longArrayOf(actual, deep, rem, light, awak)
    }
}
