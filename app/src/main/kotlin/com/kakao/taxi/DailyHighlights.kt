// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal data class DailyHighlight(val fact: Highlight, val id: String, val event: TodayEvent? = null)

internal fun Signals.dailyHighlights(scope: String, city: String, next: TodayEvent?) =
    highlights().map { fact ->
        // Ignore routine reading changes, but resurface a more urgent alert or a new event.
        val detail = when (fact.source) {
            SlideKind.Events -> "${next?.id}:${next?.begin}"
            SlideKind.Alert, SlideKind.Weather -> city
            SlideKind.Steps -> if (steps != null && steps >= 8000) "goal" else "progress"
            SlideKind.Alarm -> earlyAlarm.orEmpty()
            else -> ""
        }
        DailyHighlight(fact, "$scope:${fact.source}:${fact.priority}:$detail",
            next.takeIf { fact.source == SlideKind.Events })
    }

internal data class DailyHighlights(
    val visible: List<DailyHighlight>,
    val hidden: Int,
    val dismiss: (String) -> Unit,
    val restore: () -> Unit
)

@Composable
internal fun rememberHighlights(scope: String, facts: List<DailyHighlight>): DailyHighlights {
    var dismissed by rememberSaveable(scope) { mutableStateOf<List<String>>(emptyList()) }
    val visible = facts.filterNot { it.id in dismissed }
    return DailyHighlights(visible, facts.size - visible.size,
        { dismissed = dismissed + it }, { dismissed = emptyList() })
}

private fun Context.openHighlight(intent: Intent) {
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, "No app available for this action", Toast.LENGTH_SHORT).show()
    } catch (_: SecurityException) {
        Toast.makeText(this, "This action is restricted on your device", Toast.LENGTH_SHORT).show()
    }
}

internal fun Context.openCalendarEvent(event: TodayEvent) {
    val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, event.id)
    openHighlight(Intent(Intent.ACTION_VIEW, uri)
        .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, event.begin)
        .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, event.end))
}

@Composable
internal fun HighlightList(highlights: DailyHighlights, onDetail: (Int) -> Unit) = with(highlights) {
    val context = LocalContext.current
    var expanded by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        visible.take(if (expanded) visible.size else 1).forEachIndexed { index, item ->
            if (index > 0) HorizontalDivider(Modifier.padding(vertical = 8.dp))
            val slide = item.fact.slide
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(slide.title, color = colors.onSurface, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text(slide.subtitle, color = colors.onSurface, fontSize = 15.sp)
                }
                IconButton(onClick = { dismiss(item.id) }) {
                    Icon(Icons.Default.Close, "Dismiss ${slide.title}", tint = colors.onSurfaceVariant)
                }
            }
            val source = item.fact.source
            val action = when (source) {
                SlideKind.Weather, SlideKind.Alert -> "View forecast"
                SlideKind.Steps -> "Open Vitals"
                SlideKind.Battery -> "Battery settings"
                SlideKind.Alarm -> "Open alarms"
                SlideKind.Events -> "Open event"
                else -> null
            }
            if (action != null) TextButton(onClick = {
                when (source) {
                    SlideKind.Weather, SlideKind.Alert -> onDetail(1)
                    SlideKind.Steps -> onDetail(3)
                    SlideKind.Battery -> context.openHighlight(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS))
                    SlideKind.Alarm -> context.openHighlight(Intent(AlarmClock.ACTION_SHOW_ALARMS))
                    SlideKind.Events -> item.event?.let(context::openCalendarEvent)
                    else -> Unit
                }
            }, contentPadding = PaddingValues(horizontal = 4.dp)) { Text(action) }
        }
        if (visible.size > 1) TextButton(onClick = { expanded = !expanded }) {
            Text(if (expanded) "Show fewer" else "Show all ${visible.size} highlights")
        }
        if (hidden > 0) TextButton(onClick = restore) {
            Text(if (hidden == 1) "Restore dismissed highlight" else "Restore $hidden dismissed highlights")
        }
    }
}
