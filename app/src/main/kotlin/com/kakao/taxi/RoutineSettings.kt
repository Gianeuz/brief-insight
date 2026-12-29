// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.gson.Gson
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private fun Routine.clock() = LocalTime.of(minute / 60, minute % 60)
    .format(DateTimeFormatter.ofPattern("h:mm a"))

@Composable
private fun choices(items: List<String>, selected: String, choose: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEachIndexed { index, value ->
            FilterChip(value == selected, { choose(index) }, { Text(value) })
        }
    }
}

@Composable
internal fun RoutineSettings() {
    val context = LocalContext.current
    val prefs = context.routinePrefs
    var rules by remember { mutableStateOf(context.routines()) }
    var editing by remember { mutableStateOf<Routine?>(null) }
    var travel by remember { mutableIntStateOf(prefs.getInt("travel", 0)) }
    var requested by remember { mutableIntStateOf(0) }
    var denied by remember { mutableStateOf(false) }
    fun save(list: List<Routine>) {
        prefs.edit().putString("items", Gson().toJson(list)).apply()
        rules = list
    }
    fun setTravel(minutes: Int) {
        travel = minutes
        prefs.edit().putInt("travel", minutes).apply()
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        denied = !it
        if (it) setTravel(requested)
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Start Now Brief on the main screen and allow notifications. Routines run once per day while the service is active. Android may delay them.",
            style = MaterialTheme.typography.bodyMedium)
        if (!context.getSystemService(android.app.NotificationManager::class.java).areNotificationsEnabled()) {
            TextButton({ context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) }) { Text("Notification settings") }
        }
        rules.forEach { rule ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).clickable { editing = rule }.padding(vertical = 8.dp)) {
                    Text(rule.note.ifBlank { rule.action.title }, style = MaterialTheme.typography.titleMedium)
                    Text(rule.trigger.title + if (rule.scheduled) " · ${rule.clock()}" else "",
                        style = MaterialTheme.typography.bodySmall)
                }
                Switch(rule.enabled, { on -> save(rules.map { if (it.id == rule.id) it.copy(enabled = on) else it }) })
            }
        }
        OutlinedButton({
            editing = Routine((rules.maxOfOrNull { it.id } ?: 5000) + 1)
        }) { Text("Add routine") }
        HorizontalDivider()
        Text("Departure reminders", style = MaterialTheme.typography.titleMedium)
        Text("Notify me before calendar events with a place. Choose travel time including your buffer. Live traffic is excluded.",
            style = MaterialTheme.typography.bodyMedium)
        val times = listOf(0, 10, 15, 30, 45, 60, 90, 120)
        val labels = times.map { if (it == 0) "Off" else "$it min" }
        choices(labels, labels[times.indexOf(travel).coerceAtLeast(0)]) { index ->
            val minutes = times[index]
            if (minutes == 0 || context.allowed(Manifest.permission.READ_CALENDAR)) setTravel(minutes)
            else {
                requested = minutes
                permission.launch(Manifest.permission.READ_CALENDAR)
            }
        }
        if (denied || (travel > 0 && !context.allowed(Manifest.permission.READ_CALENDAR))) {
            TextButton({ context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${context.packageName}"))) }) { Text("Allow calendar access") }
        }
        HorizontalDivider()
    }
    editing?.let { rule ->
        val existing = rules.any { it.id == rule.id }
        val valid = (rule.action != RoutineAction.Note || rule.note.isNotBlank()) &&
            (rule.trigger != Trigger.Home || rule.wifi.isNotBlank())
        AlertDialog(onDismissRequest = { editing = null },
            title = { Text(if (existing) "Edit routine" else "New routine") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("When")
                    choices(Trigger.entries.map { it.title }, rule.trigger.title) { editing = rule.copy(trigger = Trigger.entries[it]) }
                    when (rule.trigger) {
                        Trigger.Daily, Trigger.Weekdays -> OutlinedButton({
                            TimePickerDialog(context, { _, h, m -> editing = rule.copy(minute = h * 60 + m) },
                                rule.minute / 60, rule.minute % 60, android.text.format.DateFormat.is24HourFormat(context)).show()
                        }) { Text(rule.clock()) }
                        Trigger.Home -> {
                            Text("When your Wi-Fi name is visible after 4 PM. Android may hide it in the background.")
                            OutlinedTextField(rule.wifi, { editing = rule.copy(wifi = it.take(32)) },
                                label = { Text("Home network name") }, singleLine = true)
                            context.wifiName()?.let { name ->
                                TextButton({ editing = rule.copy(wifi = name) }) { Text("Use connected network") }
                            }
                        }
                        Trigger.Alarm -> Text("After the next system alarm time, including snoozed alarms.")
                        Trigger.Headphones -> Text("When wired or Bluetooth headphones connect.")
                        Trigger.Battery -> Text("At 20% or below while unplugged.")
                    }
                    Text("Send a notification")
                    choices(RoutineAction.entries.map { it.title }, rule.action.title) {
                        editing = rule.copy(action = RoutineAction.entries[it])
                    }
                    if (rule.action == RoutineAction.Note) OutlinedTextField(rule.note,
                        { editing = rule.copy(note = it.take(150)) }, label = { Text("Reminder text") })
                    if (existing) TextButton({
                        save(rules.filterNot { it.id == rule.id })
                        prefs.edit().remove("sent_${rule.id}").apply()
                        editing = null
                    }) { Text("Delete routine", color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = { TextButton({
                val result = rule.copy(note = if (rule.action == RoutineAction.Note) rule.note.trim() else "",
                    wifi = if (rule.trigger == Trigger.Home) rule.wifi else "")
                save(if (existing) rules.map { if (it.id == rule.id) result else it } else rules + result)
                editing = null
            }, enabled = valid) { Text("Save") } },
            dismissButton = { TextButton({ editing = null }) { Text("Cancel") } })
    }
}

@Composable
internal fun BriefLanguage() {
    val prefs = LocalContext.current.routinePrefs
    Text("Brief language", style = MaterialTheme.typography.titleMedium)
    val languages = listOf("English", "Filipino", "Taglish")
    var language by remember { mutableStateOf(prefs.getString("language", "English")!!) }
    choices(languages, language) {
        language = languages[it]
        prefs.edit().putString("language", language).apply()
    }
    Text("Applies on the next summary refresh.", style = MaterialTheme.typography.bodySmall)
}
