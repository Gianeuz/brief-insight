// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.kakao.taxi.data.repository.HealthConnectRepository
import kotlinx.coroutines.delay
import org.koin.core.context.GlobalContext
import java.time.LocalDate
import kotlin.math.roundToInt

internal data class DailyActivity(
    val steps: Int? = null,
    val exerciseMinutes: Int? = null,
    val activeKcal: Int? = null
) {
    val minutes get() = exerciseMinutes ?: steps?.div(100)
    val calories get() = activeKcal ?: steps?.let { (it * 0.04).roundToInt() }
    val source get() = when {
        steps == null && minutes == null && calories == null -> "Set up activity tracking"
        exerciseMinutes != null && activeKcal != null -> "Active time counts recorded exercise."
        steps == null -> if (exerciseMinutes != null) "Active time counts recorded exercise." else null
        exerciseMinutes != null -> "Time from recorded exercise · Calories estimated from steps"
        activeKcal != null -> "Active time estimated from steps"
        else -> "Time and calories estimated from steps"
    }
}

// A completed read with no records is different from a read still in progress.
internal data class ActivityReading(val daily: DailyActivity, val loaded: Boolean)

@Composable
internal fun rememberDailyActivity(
    day: LocalDate,
    sensor: Int?,
    refresh: Int = 0,
    onRead: (Long) -> Unit = {}
): ActivityReading {
    val reportRead by rememberUpdatedState(onRead)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val repository = remember { GlobalContext.get().get<HealthConnectRepository>() }
    val recorded by key(day) {
        produceState<DailyActivity?>(null, lifecycle, refresh) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    value = repository.dailyActivity(day)
                    reportRead(System.currentTimeMillis())
                    delay(60_000)
                }
            }
        }
    }
    val daily = recorded ?: DailyActivity()
    return ActivityReading(daily.copy(steps = daily.steps ?: sensor?.takeIf { it >= 0 }), recorded != null)
}
