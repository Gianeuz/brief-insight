package com.kakao.taxi

import android.Manifest
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.*
import com.kakao.taxi.data.repository.HealthConnectRepository
import com.kakao.taxi.data.repository.NowBriefRepository
import com.kakao.taxi.ui.settings.SettingSwitch
import kotlinx.coroutines.*
import org.koin.core.context.GlobalContext
import java.time.LocalDate

@Composable
internal fun InsightSettings(options: AiOptions, enabled: Boolean, refresh: () -> Unit) {
    val context = LocalContext.current
    val prefs = context.routinePrefs
    var editing by remember { mutableStateOf<Insight?>(null) }
    var preview by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val health = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) {
        message = if (it.isEmpty()) "No health access granted. Manage access in Health Connect."
            else "Health access updated. Preview to check available readings."
    }
    fun toggle(key: String, checked: Boolean) {
        prefs.edit { putBoolean(key, checked) }
        refresh()
    }
    @Composable fun SourceRow(source: Insight) {
        val checked = source in options.sharing.extra
        SettingSwitch(value = checked, enabled = checked || enabled,
            title = { Text(source.title) }, summary = { Text(source.detail) },
            onValueChange = { toggle(source.key, it) })
        when (source) {
            Insight.Profile, Insight.Commute, Insight.Tasks, Insight.Goals ->
                TextButton({ editing = source }, Modifier.padding(horizontal = 12.dp)) {
                    Text(when (source) {
                        Insight.Profile -> "Edit profile"
                        Insight.Commute -> "Edit commute"
                        Insight.Tasks -> "Manage tasks"
                        else -> "Track daily goals"
                    })
                }
            Insight.Notifications, Insight.Screen -> if (checked) {
                val notifications = source == Insight.Notifications
                Column(Modifier.padding(horizontal = 18.dp)) {
                    if (notifications) Text("Android notification access can expose message content. The brief only counts notifications. Revoke access in Android settings.",
                        style = MaterialTheme.typography.bodySmall)
                    TextButton({
                        val action = if (notifications) Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS
                            else Settings.ACTION_USAGE_ACCESS_SETTINGS
                        runCatching { context.startActivity(Intent(action)) }
                            .onFailure { message = "Open Special app access in Android settings." }
                    }) { Text(if (notifications) "Manage notification access" else "Manage usage access") }
                }
            }
            Insight.Sleep, Insight.Health, Insight.Trends -> if (checked) {
                TextButton({
                    val permissions = when (source) {
                        Insight.Sleep -> setOf(HealthPermission.getReadPermission(SleepSessionRecord::class))
                        Insight.Trends -> setOf(HealthPermission.getReadPermission(StepsRecord::class))
                        else -> setOf(HealthPermission.getReadPermission(HeartRateRecord::class),
                            HealthPermission.getReadPermission(RestingHeartRateRecord::class))
                    }
                    runCatching { health.launch(permissions) }
                        .onFailure { message = "Check Health Connect availability and permissions." }
                }, Modifier.padding(horizontal = 12.dp)) { Text("Connect ${source.title.lowercase()} data") }
            }
            else -> Unit
        }
    }
    fun count(vararg sources: Insight) = sources.count { it in options.sharing.extra }
    val wellbeing = arrayOf(Insight.Sleep, Insight.Health, Insight.Trends)
    val device = arrayOf(Insight.Screen, Insight.Alarm, Insight.Media, Insight.Notifications)
    val personal = arrayOf(Insight.Tasks, Insight.Goals, Insight.Commute, Insight.Profile)
    InsightGroup("Sleep, health & trends", count(*wellbeing)) { wellbeing.forEach { SourceRow(it) } }
    InsightGroup("Screen time, alarms & more", count(*device)) { device.forEach { SourceRow(it) } }
    InsightGroup("Tasks, goals, commute & profile", count(*personal)) { personal.forEach { SourceRow(it) } }
    InsightGroup("Insight preferences", options.guidance.size) {
        Text("These guide personal replies when at least one reading is available.",
            Modifier.padding(horizontal = 18.dp), style = MaterialTheme.typography.bodySmall)
        for (option in Guidance.entries) {
            SettingSwitch(option in options.guidance, { toggle("guide.$option", it) },
                title = { Text(option.label) }, summary = {})
        }
    }
    if (message.isNotEmpty()) Text(message, Modifier.padding(horizontal = 18.dp))
    OutlinedButton({ preview = true }, Modifier.padding(horizontal = 18.dp)) { Text("Preview shared data") }
    editing?.let { InsightEditor(it, { editing = null }, refresh) }
    if (preview) SharedDataPreview(context.aiOptions(), enabled) { preview = false }
}

@Composable
private fun InsightGroup(label: String, count: Int, content: @Composable () -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    HorizontalDivider(Modifier.padding(horizontal = 18.dp))
    TextButton({ expanded = !expanded }, Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface)
        if (count > 0) Text("$count on", Modifier.padding(horizontal = 6.dp))
        Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
            if (expanded) "Collapse" else "Expand")
    }
    if (expanded) content()
}

@Composable
private fun SharedDataPreview(options: AiOptions, enabled: Boolean, close: () -> Unit) {
    val context = LocalContext.current
    val sharing = options.sharing
    val activity = sharing.activity || Insight.Trends in sharing.extra
    val sensor = if (enabled && activity && context.allowed(Manifest.permission.ACTIVITY_RECOGNITION))
        rememberStepCount() else null
    val latestSteps by rememberUpdatedState(sensor)
    val preview by produceState<String?>(null, options, enabled) {
        value = when {
            !enabled -> "Gemini is off. No personal data will be sent."
            sharing == Sharing() -> "All personal sharing is off."
            else -> try {
                val date = LocalDate.now()
                val daily = if (activity) GlobalContext.get().get<HealthConnectRepository>().dailyActivity(date)
                    else DailyActivity()
                val readings = daily.copy(steps = daily.steps ?: latestSteps)
                withContext(Dispatchers.IO) {
                    fun events(day: LocalDate) = if (sharing.calendar)
                        runCatching { context.readTodayEvents(day) }.getOrNull() else null
                    val brief = GlobalContext.get().get<NowBriefRepository>().briefState.value
                    val weather = brief.insightWeather(System.currentTimeMillis())
                    val signals = context.signals(System.currentTimeMillis(), emptyList(), null, "", "",
                        setOf(SlideKind.Battery))
                    val snapshot = context.insightSnapshot(options, weather, readings, signals, events(date),
                        events(date.plusDays(1)))
                    if (snapshot.personal.isEmpty()) "No selected data available. No personal request would be sent."
                    else {
                        val data = com.google.gson.GsonBuilder().setPrettyPrinting().create()
                        "Personal data\n${data.toJson(snapshot.personal)}\n\nFull prompt\n${snapshot.prompt(options)}"
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                "Couldn’t load the preview. Check permissions and try again."
            }
        }
    }
    AlertDialog(onDismissRequest = close, properties = privateDialog,
        title = { Text("Preview shared data") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Personal request only. This preview stays on your device. Readings and weather can change before the next brief.")
                if (preview == null) LinearProgressIndicator()
                else Text(preview.orEmpty(), style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(close) { Text("Close") } })
}
