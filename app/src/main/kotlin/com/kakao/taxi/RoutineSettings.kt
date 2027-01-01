// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import com.kakao.taxi.ui.settings.SettingsDialog
import com.kakao.taxi.ui.settings.SettingsAction
import com.kakao.taxi.ui.settings.ChoiceSetting
import com.kakao.taxi.ui.settings.SectionDivider
import com.kakao.taxi.ui.settings.SettingRow
import androidx.core.content.edit
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import com.kakao.taxi.ui.theme.BriefSwitch
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.google.gson.Gson
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private fun Routine.clock() = LocalTime.of(minute / 60, minute % 60)
    .format(DateTimeFormatter.ofPattern("h:mm a"))

@Composable
internal fun BriefChoices(items: List<String>, selected: String, choose: (Int) -> Unit) {
    val style = MaterialTheme.typography.labelLarge
    val measurer = rememberTextMeasurer()
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
        // Fit whole labels first, then distribute the remaining space evenly.
        val gap = 6.dp
        val widest = with(LocalDensity.current) {
            items.maxOf { measurer.measure(it, style).size.width }.toDp() + 18.dp
        }
        val capacity = ((maxWidth + gap) / (widest + gap)).toInt().coerceIn(1, items.size)
        val rows = (items.size + capacity - 1) / capacity
        val columns = (items.size + rows - 1) / rows
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            items.indices.chunked(columns).forEach { indices ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    indices.forEach { index ->
                        val active = items[index] == selected
                        Surface(
                            selected = active, onClick = { choose(index) },
                            modifier = Modifier.weight(1f).semantics { role = Role.RadioButton },
                            shape = RoundedCornerShape(14.dp),
                            color = if (active) colors.primary else colors.onSurface.copy(alpha = 0.055f),
                            contentColor = if (active) colors.onPrimary else colors.onSurface
                        ) {
                            Box(Modifier.heightIn(min = 48.dp).padding(8.dp), contentAlignment = Alignment.Center) {
                                Text(items[index], style = style, textAlign = TextAlign.Center)
                            }
                        }
                    }
                    repeat(columns - indices.size) { Spacer(Modifier.weight(1f)) }
                }
            }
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
    var rain by remember { mutableIntStateOf(prefs.getInt("rainBuffer", 0)) }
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
        Text("Start Now Brief in Settings and allow notifications. Routines run once a day while active. Android may delay them.",
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        if (!context.getSystemService(android.app.NotificationManager::class.java).areNotificationsEnabled()) {
            TextButton({ context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) }) { Text("Notification settings") }
        }
        rules.forEach { rule ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).clickable(onClickLabel = "Edit routine") { editing = rule }.heightIn(min = 48.dp).padding(end = 10.dp, top = 8.dp, bottom = 8.dp)) {
                    Text(rule.note.ifBlank { rule.action.title }, style = MaterialTheme.typography.titleMedium)
                    Text(rule.trigger.title + if (rule.scheduled) " · ${rule.clock()}" else "",
                        style = MaterialTheme.typography.bodySmall)
                }
                Box(Modifier.semantics(mergeDescendants = true) {
                    contentDescription = rule.note.ifBlank { rule.action.title }
                }) {
                    BriefSwitch(rule.enabled) { on ->
                        save(rules.map { if (it.id == rule.id) it.copy(enabled = on) else it })
                    }
                }
            }
        }
    }
    SettingRow(title = { Text("Add routine", color = MaterialTheme.colorScheme.primary) },
        onClick = { editing = Routine((rules.maxOfOrNull { it.id } ?: 5000) + 1) },
        trailing = { Icon(Icons.Rounded.Add, null, tint = MaterialTheme.colorScheme.primary) })
    SectionDivider()
    Column {
        val times = listOf(0, 10, 15, 30, 45, 60, 90, 120)
        val labels = times.map { if (it == 0) "Off" else "$it min" }
        ChoiceSetting("Departure reminders", labels, labels[times.indexOf(travel).coerceAtLeast(0)],
            "Choose how early to leave for calendar events with a location. Include your travel buffer. Live traffic isn’t included.") { index ->
            val minutes = times[index]
            if (minutes == 0 || context.allowed(Manifest.permission.READ_CALENDAR)) setTravel(minutes)
            else {
                requested = minutes
                permission.launch(Manifest.permission.READ_CALENDAR)
            }
        }
        val classTimes = listOf(0,5,10,15,30,60)
        val classLabels = classTimes.map { if (it == 0) "Off" else "$it min" }
        var requestedClass by remember { mutableIntStateOf(0) }
        val calendar = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            if (it) context.controls.edit { putInt("classMinutes",requestedClass) }
            denied = !it
        }
        ChoiceSetting("Class reminders",classLabels,classLabels[classTimes.indexOf(BriefControls.number("classMinutes",0)).coerceAtLeast(0)],
            "For timed calendar entries with course codes, classes, lectures, labs and exams.") {
            requestedClass = classTimes[it]
            if (requestedClass == 0 || context.allowed(Manifest.permission.READ_CALENDAR))
                context.controls.edit { putInt("classMinutes",requestedClass) }
            else calendar.launch(Manifest.permission.READ_CALENDAR)
        }
        if (travel > 0) {
            SectionDivider()
            val choices = rainOptions.map { if (it == 0) "Off" else "+$it min" }
            ChoiceSetting("Extra time for rain", choices, choices[rainOptions.indexOf(rain).coerceAtLeast(0)],
                "Uses the hourly forecast for your selected city. Route and destination weather aren’t checked.") {
                rain = rainOptions[it]
                prefs.edit { putInt("rainBuffer", rain) }
            }
        }
        if (denied || (travel > 0 && !context.allowed(Manifest.permission.READ_CALENDAR))) {
            TextButton({ context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${context.packageName}"))) }) { Text("Allow calendar access") }
        }
    }
    editing?.let { rule ->
        val existing = rules.any { it.id == rule.id }
        val valid = (rule.action != RoutineAction.Note || rule.note.isNotBlank()) &&
            (rule.trigger != Trigger.Home || rule.wifi.isNotBlank())
        SettingsDialog(onDismissRequest = { editing = null },
            title = { Text(if (existing) "Edit routine" else "New routine") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("When")
                    BriefChoices(Trigger.entries.map { it.title }, rule.trigger.title) { editing = rule.copy(trigger = Trigger.entries[it]) }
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
                    BriefChoices(RoutineAction.entries.map { it.title }, rule.action.title) {
                        editing = rule.copy(action = RoutineAction.entries[it])
                    }
                    if (rule.action == RoutineAction.Tasks)
                        Text("Only notify when tasks are due today or overdue. Shows counts without titles.")
                    if (rule.action == RoutineAction.Note) OutlinedTextField(rule.note,
                        { editing = rule.copy(note = it.take(150)) }, label = { Text("Reminder text") })
                    if (existing) TextButton({
                        save(rules.filterNot { it.id == rule.id })
                        prefs.edit().remove("sent_${rule.id}").apply()
                        editing = null
                    }) { Text("Delete routine", color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = { SettingsAction({
                val result = rule.copy(note = if (rule.action == RoutineAction.Note) rule.note.trim() else "",
                    wifi = if (rule.trigger == Trigger.Home) rule.wifi else "")
                save(if (existing) rules.map { if (it.id == rule.id) result else it } else rules + result)
                editing = null
            }, enabled = valid) { Text("Save") } },
            dismissButton = { SettingsAction({ editing = null }) { Text("Cancel") } })
    }
}

@Composable
internal fun BriefLanguage() {
    val prefs = LocalContext.current.routinePrefs
    var language by remember { mutableStateOf(prefs.getString("language", "English")!!) }
    ChoiceSetting("Brief language", languages, language, "Applies on the next summary refresh.") {
        language = languages[it]
        prefs.edit().putString("language", language).apply()
        Gemini.invalidate()
    }
}
