// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.core.content.edit
import androidx.core.net.toUri
import com.kakao.taxi.ui.settings.SettingSwitch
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
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Use your Google AI Studio key for highlights, daily plans, recaps and news explanations.",
            style = MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ error = ""; editor = true }, enabled = !busy && mode != null) {
                Text(if (saved) "Replace key" else "Add API key")
            }
            if (saved) {
                TextButton({ runAction("Connected to Gemini.") {
                    Gemini.test(c, requireNotNull(Gemini.key(c, true)))
                } }, enabled = !busy) { Text("Test connection") }
                TextButton({ deleting = true }, enabled = !busy) {
                    Text("Remove key", color = MaterialTheme.colorScheme.error)
                }
            }
        }
        if (!editor) {
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
            if (message.isNotEmpty()) Text(message, color = MaterialTheme.colorScheme.primary)
        }
        HorizontalDivider()
        PreferredNameField()
        BriefLanguage()
    }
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
    Column(Modifier.padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Personality", style = MaterialTheme.typography.titleMedium)
        BriefChoices(personalities, options.style.personality) { update("aiTone", personalities[it]) }
        Text("Response length", style = MaterialTheme.typography.titleMedium)
        BriefChoices(lengths, options.style.length) { update("aiLength", lengths[it]) }
        HorizontalDivider()
        Text("Personal insights", style = MaterialTheme.typography.titleMedium)
        Text("Choose what to share with Google when the brief is open. Each option is off by default. " +
            "Personal insights stay out of notifications and background summaries.",
            style = MaterialTheme.typography.bodySmall)
    }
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
    Column(Modifier.padding(horizontal = 18.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Requires Gemini and available readings. Manage activity and calendar permissions separately.",
            style = MaterialTheme.typography.bodySmall)
        HorizontalDivider()
        val usage by produceState(context.geminiUsage()) {
            while (isActive) {
                value = context.geminiUsage()
                delay(2000)
            }
        }
        Text("Gemini usage today", style = MaterialTheme.typography.titleMedium)
        Text("%,d requests · %,d tokens · %,d cached replies".format(usage.requests, usage.tokens, usage.reused))
        Text("This device only. Includes tests and failed attempts. Tokens are counted when Google reports them. " +
            "Matching replies can be reused for 30 minutes. Requests may cost money.",
            style = MaterialTheme.typography.bodySmall)
    }
}
