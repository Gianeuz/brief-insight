// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.kakao.taxi.data.repository.DataStoreRepository
import com.kakao.taxi.data.repository.HealthConnectRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.core.context.GlobalContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Date
import kotlin.math.roundToInt

@Composable
internal fun InsightPanel(content: @Composable ColumnScope.() -> Unit) {
    BriefCard(Modifier.fillMaxWidth().padding(top = 14.dp)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
internal fun TripCard(events: List<TodayEvent>, now: Long, state: com.kakao.taxi.data.model.BriefState) {
    val context = LocalContext.current
    val lead = context.routinePrefs.getInt("travel", 0)
    if (lead == 0) return
    val trip = events.filter { it.begin > now && it.inPerson() }.minByOrNull { it.begin } ?: return
    val buffer = state.tripBuffer(now, trip.begin, lead, context.routinePrefs.getInt("rainBuffer", 0))
    val leave = trip.leaveAt(lead + buffer)
    val day = java.text.SimpleDateFormat("EEE", java.util.Locale.getDefault()).format(Date(leave))
    InsightPanel {
        Text(if (leave > now) "Leave $day at ${context.clockLabel(leave)}" else "Time to leave",
            fontSize = 19.sp, fontWeight = FontWeight.Bold)
        Text("${trip.title} · ${context.clockLabel(trip.begin)}")
        Text("${trip.place} · $lead min planned", style = MaterialTheme.typography.bodyMedium)
        if (buffer > 0) Text("Rain outlook · ${state.weather.cityName} · +$buffer min",
            style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = {
            val uri = Uri.parse("geo:0,0?q=${Uri.encode(trip.place)}")
            try { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
            catch (_: android.content.ActivityNotFoundException) {
                android.widget.Toast.makeText(context, "No maps app installed", android.widget.Toast.LENGTH_SHORT).show()
            }
        }) { Text("Open in Maps") }
    }
}

internal data class DayStats(val day: LocalDate, val steps: Long?, val sleep: Long?, val water: Int?)

internal fun weeklyLines(days: List<DayStats>): List<String> = buildList {
    val steps = days.mapNotNull { it.steps }
    if (steps.isNotEmpty()) {
        add("%,d total steps · %,d daily average".format(steps.sum(), steps.average().toLong()))
        val best = days.filter { it.steps != null }.maxBy { it.steps!! }
        add("Best day · ${best.day.format(DateTimeFormatter.ofPattern("EEE d"))} · %,d steps".format(best.steps))
        add("${steps.count { it >= 8000 }} of ${steps.size} recorded days reached 8,000")
    }
    // Today is incomplete, especially for sleep and water.
    val sleep = days.dropLast(1).mapNotNull { it.sleep }
    if (sleep.isNotEmpty()) {
        val minutes = sleep.average().roundToInt()
        add("Sleep · ${minutes / 60}h ${minutes % 60}m average over ${sleep.size} completed days")
    }
    val cups = days.mapNotNull { it.water }
    if (cups.isNotEmpty()) add("Water · ${cups.sum()} cups across ${cups.size} logged days")
}

// Pair the same weekdays and leave the current, unfinished day out of comparisons.
internal fun weeklyComparisons(history: List<DayStats>, today: LocalDate): List<String> {
    val days = history.associateBy { it.day }
    fun comparison(name: String, unit: String, read: (DayStats) -> Long?): String? {
        val changes = (1L..7L).mapNotNull { offset ->
            val date = today.minusDays(offset)
            val recent = days[date]?.let(read) ?: return@mapNotNull null
            val previous = days[date.minusDays(7)]?.let(read) ?: return@mapNotNull null
            recent - previous
        }
        if (changes.size < 3) return null
        val delta = changes.average().roundToInt()
        val change = when {
            delta > 0 -> "+%,d $unit".format(delta)
            delta < 0 -> "%,d $unit".format(delta)
            else -> "No change"
        }
        return "$name · $change per day (${changes.size} matched days)"
    }
    return listOfNotNull(comparison("Steps", "steps") { it.steps }, comparison("Sleep", "min") { it.sleep })
}

@Composable
internal fun WeekCard(today: LocalDate, sensor: Int?, tasks: List<ChecklistItem>, open: () -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val days by produceState<List<DayStats>?>(null, today, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            value = withContext(Dispatchers.IO) {
                val koin = GlobalContext.get()
                val records = koin.get<HealthConnectRepository>().dailyHistory(today, 15)
                val store = koin.get<DataStoreRepository>()
                val water = store.waterHistory()
                val sleep = store.loadSleepHistory(15).toMap()
                (14 downTo 0).map { ago ->
                    val day = today.minusDays(ago.toLong())
                    val record = records[day]
                    DayStats(day, record?.first, record?.second ?: sleep[day.toString()]?.let { (it * 60).toLong() },
                        water[day.toString()])
                }
            }
        }
    }
    val history = days?.takeIf { it.lastOrNull()?.day == today } ?: return
    val comparisons = weeklyComparisons(history, today)
    val data = history.takeLast(7).map {
        if (it.day == today && sensor != null && sensor > 0 && it.steps == null) it.copy(steps = sensor.toLong()) else it
    }
    val lines = weeklyLines(data) + listOfNotNull(tasks.weeklyTasks(today))
    InsightPanel {
        Text("Weekly recap", fontWeight = FontWeight.Bold, fontSize = 19.sp)
        val date = DateTimeFormatter.ofPattern("MMM d")
        Text("${today.minusDays(6).format(date)} – ${today.format(date)}", style = MaterialTheme.typography.labelLarge)
        if (lines.isEmpty() && comparisons.isEmpty()) {
            Text("Connect Health Connect or log water and sleep to see your week here.")
            TextButton(onClick = open) { Text("Open Vitals") }
        } else {
            val max = data.maxOf { it.steps ?: 0L }.coerceAtLeast(8000L)
            if (data.any { it.steps != null }) Row(Modifier.fillMaxWidth()) {
                data.forEach { d ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.height(52.dp), contentAlignment = Alignment.BottomCenter) {
                            val color = if ((d.steps ?: 0L) >= 8000) Color(0xff087963) else Color(0xff3674b0)
                            if (d.steps == null) Text("–") else Box(Modifier.width(14.dp)
                                .height((50f * d.steps / max).coerceAtLeast(2f).dp)
                                .background(color, RoundedCornerShape(7.dp)))
                        }
                        Text(d.day.format(DateTimeFormatter.ofPattern("EEE")), fontSize = 11.sp)
                    }
                }
            }
            lines.forEach { Text(it, fontSize = 14.sp, lineHeight = 19.sp) }
            Text("Includes today. Missing days are excluded.", fontSize = 12.sp)
            if (comparisons.isNotEmpty()) {
                HorizontalDivider()
                Text("Compared with the previous week", fontWeight = FontWeight.SemiBold)
                Text("Seven days ending yesterday, matched by weekday.", fontSize = 12.sp)
                comparisons.forEach { Text(it, fontSize = 14.sp) }
            } else {
                Text("Trends appear after 3 matching weekdays of steps or sleep across two weeks.", fontSize = 12.sp)
            }
            TextButton(onClick = open) { Text("Open Vitals") }
        }
    }
}
