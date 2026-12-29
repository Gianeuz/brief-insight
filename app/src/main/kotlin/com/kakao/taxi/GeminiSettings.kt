// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.kakao.taxi.ui.theme.BriefSwitch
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
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Gemini AI", style = MaterialTheme.typography.titleMedium)
                Text(when (mode) {
                    GeminiMode.Enabled -> "On · Encrypted key saved"
                    GeminiMode.Paused -> "Off · Key saved on this device"
                    else -> "Optional · Local summaries by default"
                }, style = MaterialTheme.typography.bodyMedium)
            }
            BriefSwitch(mode == GeminiMode.Enabled, if (busy || mode == null) null else { on ->
                if (!saved) editor = true
                else runAction(if (on) "Gemini will run on the next refresh." else "Using local summaries.") {
                    Gemini.save(c, requireNotNull(Gemini.key(c, true)), on)
                }
            })
        }
        Text("Use your own Google AI Studio key for daily summaries, focus tips and music picks.",
            style = MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ error = ""; editor = true }, enabled = !busy && mode != null) {
                Text(if (saved) "Replace key" else "Add API key")
            }
            if (saved) {
                TextButton({ runAction("Connected to Gemini.") {
                    Gemini.test(requireNotNull(Gemini.key(c, true)))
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
        BriefLanguage()
    }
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
                        runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey"))) }
                            .onFailure { error = "Open aistudio.google.com/apikey in a browser." }
                    }, enabled = !busy) { Text("Get a key in Google AI Studio ↗") }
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
                    Gemini.test(value)
                    Gemini.save(c, value, true)
                }
            }, enabled = !busy && draft.isNotBlank()) { Text(if (busy) "Testing…" else "Test & enable") } },
            dismissButton = { TextButton({ close() }, enabled = !busy) { Text("Cancel") } })
    }
}
