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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal data class DailyHighlight(val fact: Highlight, val id: String, val event: TodayEvent? = null)

internal fun Signals.dailyHighlights(scope: String, city: String, next: TodayEvent?) =
    // Keep sunrise and sunset in the forecast and widget, outside Smart Highlights.
    copy(sun = "").highlights().map { fact ->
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
            if (index > 0) {
                HorizontalDivider(
                    Modifier.padding(vertical = 12.dp),
                    thickness = 0.6.dp,
                    color = colors.onSurface.copy(alpha = 0.08f)
                )
            }
            val slide = item.fact.slide
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        slide.title,
                        color = colors.onSurface,
                        fontSize = 16.5.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (slide.subtitle.isNotBlank()) {
                        Text(
                            slide.subtitle,
                            color = colors.onSurfaceVariant,
                            fontSize = 14.sp,
                            lineHeight = 20.sp
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(colors.onSurface.copy(alpha = 0.06f))
                        .clickable(role = Role.Button) { dismiss(item.id) }
                        .semantics { contentDescription = "Dismiss ${slide.title}" },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = null,
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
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
            if (action != null) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    onClick = {
                        when (source) {
                            SlideKind.Weather, SlideKind.Alert -> onDetail(1)
                            SlideKind.Steps -> onDetail(3)
                            SlideKind.Battery -> context.openHighlight(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS))
                            SlideKind.Alarm -> context.openHighlight(Intent(AlarmClock.ACTION_SHOW_ALARMS))
                            SlideKind.Events -> item.event?.let(context::openCalendarEvent)
                            else -> Unit
                        }
                    },
                    shape = CircleShape,
                    color = colors.primary.copy(alpha = 0.11f),
                    contentColor = colors.primary,
                    shadowElevation = 0.dp
                ) {
                    Text(
                        text = action,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                    )
                }
            }
        }
        if (visible.size > 1 || hidden > 0) {
            Row(
                Modifier.padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (visible.size > 1) {
                    Text(
                        text = if (expanded) "Show fewer" else "Show all ${visible.size} highlights",
                        color = colors.primary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(role = Role.Button) { expanded = !expanded }
                            .padding(vertical = 4.dp)
                    )
                }
                if (hidden > 0) {
                    Text(
                        text = if (hidden == 1) "Restore dismissed" else "Restore $hidden dismissed",
                        color = colors.onSurfaceVariant,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClick = restore)
                            .padding(vertical = 4.dp)
                    )
                }
            }
        }
    }
}
