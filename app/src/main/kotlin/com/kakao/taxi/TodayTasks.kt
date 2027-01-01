// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import android.content.SharedPreferences
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import java.time.LocalDate

private const val taskKey = "list.Tasks"

@Composable
internal fun rememberTasks(): List<ChecklistItem> {
    val prefs = LocalContext.current.routinePrefs
    var tasks by remember(prefs) { mutableStateOf(prefs.items(Insight.Tasks)) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key == taskKey) tasks = prefs.items(Insight.Tasks)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return tasks
}

internal fun List<ChecklistItem>.taskOrder() = indices.sortedWith(
    compareBy<Int>({ this[it].progress > 0 }, { this[it].date })
)

internal fun List<ChecklistItem>.taskHint(today: LocalDate, nextMinutes: Long?): String {
    val pending = filter { it.progress == 0 }
    val late = pending.count { it.date < today }
    val due = pending.count { it.date == today }
    return when {
        isEmpty() -> "Add a task here to keep track of what’s due."
        pending.isEmpty() -> "All caught up. Every task is checked off."
        late + due == 0 -> "Nothing due today. Next up on ${pending.minOf { it.date }}."
        nextMinutes != null && nextMinutes in 0..30 ->
            "Your next event starts in ${nextMinutes.coerceAtLeast(1)} min. $late overdue · $due due today."
        late > 0 -> "$late overdue · $due due today. Start with the oldest one."
        else -> "$due due today. Pick one to finish first."
    }
}

internal fun List<ChecklistItem>.weeklyTasks(today: LocalDate): String? {
    val due = filter { it.date in today.minusDays(6)..today }
    if (due.isEmpty()) return null
    return "Tasks · ${due.count { it.progress > 0 }} of ${due.size} due in the last 7 days are complete"
}

@Composable
internal fun TodayTasks(tasks: List<ChecklistItem>, agenda: Agenda, compact: Boolean) {
    val feedback = androidx.compose.ui.platform.LocalView.current
    val prefs = LocalContext.current.routinePrefs
    var editing by rememberSaveable { mutableStateOf(false) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    val today = agenda.date
    val next = agenda.events.orEmpty().firstOrNull { it.time != null && it.begin > agenda.now }
    val limit = if (compact) 2 else 4
    InsightPanel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("My tasks", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            TextButton({ editing = true }) { Text(if (tasks.isEmpty()) "Add task" else "Add or manage") }
        }
        Text(tasks.taskHint(today, next?.let { (it.begin - agenda.now + 59999) / 60000 }),
            style = MaterialTheme.typography.bodyMedium)
        val order = tasks.taskOrder()
        val shown = if (expanded) order else order.take(limit)
        shown.forEach { index ->
            val item = tasks[index]
            val done = item.progress > 0
            key(index) {
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).toggleable(done, role = Role.Checkbox) { checked ->
                    // Never write a stale snapshot over edits made in Settings.
                    if (prefs.items(Insight.Tasks) == tasks) {
                        if (checked) feedback.briefTick()
                        val updated = tasks.toMutableList()
                        updated[index] = item.copy(progress = if (checked) 1 else 0)
                        prefs.edit {
                            putString(taskKey, updated.joinToString("\n") { it.encode() })
                            putLong("insightVersion", prefs.getLong("insightVersion", 0) + 1)
                        }
                    }
                }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(done, null)
                    Column(Modifier.padding(start = 12.dp)) {
                        Text(item.title, textDecoration = if (done) TextDecoration.LineThrough else null)
                        val overdue = !done && item.date < today
                        Text(when {
                            done -> "Completed"
                            overdue -> "Overdue · ${item.date}"
                            item.date == today -> "Due today"
                            item.date == today.plusDays(1) -> "Due tomorrow"
                            else -> "Due ${item.date}"
                        }, style = MaterialTheme.typography.labelMedium,
                            color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        if (order.size > limit) TextButton({ expanded = !expanded }) {
            Text(if (expanded) "Show fewer" else "Show all ${tasks.size} tasks")
        }
    }
    if (editing) InsightEditor(Insight.Tasks, close = { editing = false }, saved = {})
}
