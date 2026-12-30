package com.kakao.taxi

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.core.content.edit
import java.time.LocalDate

internal val privateDialog = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn)

@Composable
internal fun InsightEditor(source: Insight, close: () -> Unit, saved: () -> Unit) {
    val prefs = LocalContext.current.routinePrefs
    val fields = Detail.entries.filter { it.owner == source }
    val values = remember { mutableStateMapOf<Detail, String>().apply {
        fields.forEach { put(it, prefs.getString("detail.$it", null).orEmpty()) }
    } }
    val goals = source == Insight.Goals
    val day = remember { LocalDate.now() }
    val items = remember { prefs.items(source).map { if (goals) it.today(day) else it }.toMutableStateList() }
    var title by remember { mutableStateOf("") }
    var value by remember { mutableStateOf(if (goals) "1" else day.toString()) }
    val due = runCatching { LocalDate.parse(value) }.getOrNull()
    val target = value.toIntOrNull()?.takeIf { it in 1..9999 }
    val validItem = title.isNotBlank() && items.size < 30 && if (goals) target != null else due != null
    fun addItem() {
        items.add(ChecklistItem(title.trim(), due ?: day, 0, target ?: 1))
        title = ""
        value = if (goals) "1" else day.toString()
    }
    val travel = values[Detail.travelMinutes].orEmpty()
    val validTravel = travel.isBlank() || travel.toIntOrNull() in 1..1440
    AlertDialog(onDismissRequest = close, properties = privateDialog,
        title = { Text(source.title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Saved on this device. Sharing with Gemini is controlled separately.", style = MaterialTheme.typography.bodySmall)
                if (fields.isNotEmpty()) {
                    Text("Leave fields blank to omit them. Keep sensitive details out of shared text.")
                    fields.forEach { field ->
                        OutlinedTextField(values[field].orEmpty(), { values[field] = it.take(field.limit) },
                            Modifier.fillMaxWidth(), label = { Text(field.label) },
                            isError = field == Detail.travelMinutes && !validTravel,
                            singleLine = field.limit <= 80)
                    }
                    if (!validTravel) Text("Enter 1 to 1440 minutes.", color = MaterialTheme.colorScheme.error)
                } else {
                    Text(if (goals) "Track daily habits. Progress resets at midnight. Use 1 for a yes/no goal."
                        else "A local checklist for your brief. Due dates flag overdue items without scheduling alerts.")
                    items.forEachIndexed { index, item ->
                        HorizontalDivider()
                        Text(item.title, style = MaterialTheme.typography.titleSmall)
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            if (goals) {
                                TextButton({ items[index] = item.copy(progress = item.progress - 1) },
                                    enabled = item.progress > 0) { Text("−") }
                                Text("${item.progress} / ${item.target}")
                                TextButton({ items[index] = item.copy(progress = item.progress + 1) },
                                    enabled = item.progress < item.target) { Text("+") }
                            } else {
                                Checkbox(item.progress > 0, { items[index] = item.copy(progress = if (it) 1 else 0) })
                                Text(item.date.toString())
                            }
                            Spacer(Modifier.weight(1f))
                            TextButton({ items.removeAt(index) }) { Text("Remove") }
                        }
                    }
                    if (items.size < 30) {
                        OutlinedTextField(title, { title = it.filterNot(Char::isISOControl).take(80) },
                            singleLine = true, label = { Text(if (goals) "Goal or habit" else "Task or reminder") })
                        OutlinedTextField(value, { value = it.take(10) }, singleLine = true,
                            label = { Text(if (goals) "Daily target (1–9999)" else "Due date (YYYY-MM-DD)") },
                            isError = if (goals) target == null else due == null)
                        OutlinedButton(::addItem, enabled = validItem) { Text("Add") }
                    }
                }
            }
        },
        confirmButton = {
            Button({
                if (validItem) addItem()
                prefs.edit {
                    if (fields.isEmpty()) putString("list.$source", items.joinToString("\n") { it.encode() })
                    fields.forEach { field ->
                        val key = "detail.$field"
                        val text = values[field].orEmpty().trim()
                        if (text.isEmpty()) remove(key) else putString(key, text)
                    }
                    putLong("insightVersion", prefs.getLong("insightVersion", 0) + 1)
                }
                saved()
                close()
            }, enabled = validTravel && (title.isBlank() || validItem)) { Text("Save") }
        },
        dismissButton = { TextButton(close) { Text("Cancel") } })
}
