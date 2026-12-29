// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import org.junit.Assert.*
import org.junit.Test

class DailyActivityTest {
    @Test fun recordedValuesTakePriorityEvenAtZero() {
        val activity = DailyActivity(1217, 13, 51)
        assertEquals(13, activity.minutes)
        assertEquals(51, activity.calories)
        assertEquals(0, activity.copy(exerciseMinutes = 0).minutes)
        assertEquals(0, activity.copy(activeKcal = 0).calories)
    }

    @Test fun estimatesOnlyFillMissingMetricsAndCanExceedGoals() {
        val activity = DailyActivity(15000)
        assertEquals(150, activity.minutes)
        assertEquals(600, activity.calories)
        assertTrue(activity.source!!.contains("estimated"))
        assertEquals(600, activity.copy(exerciseMinutes = 40).calories)
        assertEquals(150, activity.copy(activeKcal = 450).minutes)
    }

    @Test fun missingStepsDoNotHideIndependentReadingsOrInventZeros() {
        assertNull(DailyActivity().minutes)
        assertNull(DailyActivity().calories)
        assertEquals(23, DailyActivity(exerciseMinutes = 23).minutes)
        assertEquals(130, DailyActivity(activeKcal = 130).calories)
    }
}
