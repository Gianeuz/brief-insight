// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import com.kakao.taxi.ui.settings.ChoiceSetting
import com.kakao.taxi.ui.settings.SectionDivider
import com.kakao.taxi.ui.settings.SettingRow
import com.kakao.taxi.ui.settings.SettingSwitch
import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.core.content.edit
import androidx.core.net.toUri
import kotlinx.coroutines.*

@Composable
internal fun GeminiSettings() {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf<GeminiMode?>(null) }
    var editor by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    val saved = mode == GeminiMode.Enabled || mode == GeminiMode.Paused

    fun runAction(success: String, task: () -> Unit) {
        busy = true
        error = ""
        message = ""
        scope.launch {
            try {
                mode = withContext(Dispatchers.IO) {
                    task()
                    Gemini.mode(c)
                }
                editor = false
                message = success
            } catch (e: CancellationException) {
                throw e
            } catch (e: GeminiFailure) {
                error = geminiMessage(e.status)
            } catch (_: java.io.IOException) {
                error = "Couldn’t complete the request. Check your connection and try again."
            } catch (_: Exception) {
                error = "Couldn’t verify or save the key. Try entering it again."
            } finally {
                busy = false
            }
        }
    }

    LaunchedEffect(Unit) {
        mode = withContext(Dispatchers.IO) { runCatching { Gemini.mode(c) }.getOrDefault(GeminiMode.Local) }
    }
    SettingSwitch(
        value = mode == GeminiMode.Enabled,
        enabled = !busy && mode != null,
        title = { Text("Gemini AI") },
        summary = { Text(when (mode) {
            GeminiMode.Enabled -> "On · Encrypted key saved"
            GeminiMode.Paused -> "Off · Key saved on this device"
            else -> "Optional · Local summaries by default"
        }) },
        onValueChange = { on ->
            if (!saved) { error = ""; editor = true }
            else runAction(if (on) "Gemini will run on the next refresh." else "Using local summaries.") {
                Gemini.save(c, requireNotNull(Gemini.key(c, true)), on)
            }
        }
    )
    var manageKey by rememberSaveable { mutableStateOf(false) }
    if (busy && !editor) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (!editor && (error.isNotEmpty() || message.isNotEmpty())) {
        Text(error.ifEmpty { message }, Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
            color = if (error.isEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium)
    }
    SectionDivider()
    SettingRow(
        title = { Text(if (saved) "Manage API key" else "Add API key") },
        summary = { Text("Use Google AI Studio for highlights, plans and recaps.") },
        onClick = if (busy || mode == null) null else ({
            error = ""
            if (saved) manageKey = true else editor = true
        })
    )
    if (manageKey && saved) AlertDialog(
        onDismissRequest = { manageKey = false },
        title = { Text("Gemini API key") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Your key is encrypted on this device.", Modifier.padding(bottom = 8.dp))
                TextButton({
                    manageKey = false
                    runAction("Connected to Gemini.") { Gemini.test(c, requireNotNull(Gemini.key(c, true))) }
                }, enabled = !busy) { Text("Test connection") }
                TextButton({ manageKey = false; editor = true }, enabled = !busy) { Text("Replace key") }
                TextButton({ manageKey = false; deleting = true }, enabled = !busy) {
                    Text("Remove key", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = { TextButton({ manageKey = false }) { Text("Close") } }
    )
    SectionDivider()
    PreferredNameField()
    SectionDivider()
    BriefLanguage()
    GeminiPreferences(mode)
    if (deleting) AlertDialog(onDismissRequest = { deleting = false },
        title = { Text("Remove API key?") },
        text = { Text("This deletes the key from this device and switches future briefs to local summaries.") },
        confirmButton = { TextButton({
            deleting = false
            runAction("Key removed.") { Gemini.remove(c) }
        }) { Text("Remove") } },
        dismissButton = { TextButton({ deleting = false }) { Text("Cancel") } })
    if (editor) {
        var draft by remember { mutableStateOf("") }
        var reveal by remember { mutableStateOf(false) }
        fun close() { if (!busy) { editor = false; error = "" } }
        AlertDialog(onDismissRequest = { close() },
            properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
            title = { Text(if (saved) "Replace Gemini key" else "Set up Gemini") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("The test sends a short sample to Google. A successful test saves your key encrypted on this device and turns on Gemini.")
                    OutlinedTextField(draft, { draft = it.trim().take(513); error = "" },
                        modifier = Modifier.fillMaxWidth(), enabled = !busy, singleLine = true,
                        label = { Text("Gemini API key") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                        visualTransformation = if (reveal) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = { IconButton({ reveal = !reveal }) {
                            Icon(if (reveal) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                if (reveal) "Hide key" else "Show key")
                        } })
                    TextButton({
                        runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, "https://aistudio.google.com/apikey".toUri())) }
                            .onFailure { error = "Open aistudio.google.com/apikey in a browser." }
                    }, enabled = !busy) {
                        Text("Get a key in Google AI Studio")
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(16.dp))
                    }
                    Text("When enabled, brief refreshes send your city, weather, time, language and headlines to Google. Background refreshes also use your quota and may incur charges.",
                        style = MaterialTheme.typography.bodySmall)
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = { Button({
                val value = draft
                if (!validGeminiInput(value)) error = "Paste the complete key without spaces."
                else runAction("Connected. Gemini will run on the next refresh.") {
                    Gemini.test(c, value)
                    Gemini.save(c, value, true)
                }
            }, enabled = !busy && draft.isNotBlank()) { Text(if (busy) "Testing…" else "Test & enable") } },
            dismissButton = { TextButton({ close() }, enabled = !busy) { Text("Cancel") } })
    }
}

@Composable
private fun GeminiPreferences(mode: GeminiMode?) {
    val context = LocalContext.current
    val prefs = context.routinePrefs
    var options by remember(mode) { mutableStateOf(context.aiOptions()) }
    fun update(key: String, value: String) {
        prefs.edit { putString(key, value) }
        options = context.aiOptions()
        Gemini.invalidate()
    }
    SectionDivider()
    ChoiceSetting("Personality", personalities, options.style.personality) { update("aiTone", personalities[it]) }
    SectionDivider()
    ChoiceSetting("Response length", lengths, options.style.length) { update("aiLength", lengths[it]) }
    SectionDivider()
    var expanded by rememberSaveable { mutableStateOf(false) }
    val sharing = options.sharing
    val count = listOf(sharing.activity, sharing.calendar, sharing.battery).count { it } + sharing.extra.size
    SettingRow(
        title = { Text("Personal insights") },
        summary = { Text(if (count == 0) "Choose what to share with Google" else "$count selected for sharing with Google") },
        onClick = { expanded = !expanded },
        trailing = {
            Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                if (expanded) "Collapse" else "Expand")
        }
    )
    if (expanded) {
        Text("Only shared when your brief is open. Personal insights stay out of notifications and background summaries.",
            Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        @Composable fun SharingOption(key: String, title: String, detail: String, checked: Boolean) {
            SettingSwitch(
                value = checked,
                enabled = checked || mode == GeminiMode.Enabled,
                title = { Text(title) },
                summary = { Text(detail) },
                onValueChange = { value ->
                    prefs.edit { putBoolean(key, value) }
                    options = context.aiOptions()
                    Gemini.invalidate()
                }
            )
        }
        SharingOption("aiActivity", "Activity", "Today’s and yesterday’s steps, step goal, exercise minutes and active calories.",
            options.sharing.activity)
        SharingOption("aiCalendar", "Calendar", "Event counts and next start times for today and tomorrow. Titles and places stay private.",
            options.sharing.calendar)
        SharingOption("aiBattery", "Battery", "Current percentage and charging status.", options.sharing.battery)
        InsightSettings(options, mode == GeminiMode.Enabled) {
            options = context.aiOptions()
            Gemini.invalidate()
        }
        Text("Requires Gemini and available readings. Manage activity and calendar permissions separately.",
            Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    SectionDivider()
    var showUsage by rememberSaveable { mutableStateOf(false) }
    val usage by produceState(context.geminiUsage()) {
        while (isActive) {
            value = context.geminiUsage()
            delay(2000)
        }
    }
    SettingRow(title = { Text("Gemini usage today") },
        summary = { Text("%,d requests · %,d tokens · %,d cached replies".format(usage.requests, usage.tokens, usage.reused)) },
        onClick = { showUsage = true })
    if (showUsage) AlertDialog(
        onDismissRequest = { showUsage = false },
        title = { Text("Gemini usage today") },
        text = { Text("Counts include tests and failed attempts on this device. Google reports token counts when available. Matching replies can be reused for 30 minutes. Requests may cost money.") },
        confirmButton = { TextButton({ showUsage = false }) { Text("Done") } }
    )
}
