// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi.updates

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.kakao.taxi.BuildConfig
import com.kakao.taxi.data.repository.dataStore
import com.kakao.taxi.ui.theme.BriefSwitch
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

private val automatic = booleanPreferencesKey("updates.automatic")
private val lastCheck = longPreferencesKey("updates.lastCheck")
private val skipped = stringPreferencesKey("updates.skipped")
private val changes = CoroutineScope(SupervisorJob() + Dispatchers.IO)

private fun Context.persist(change: (MutablePreferences) -> Unit) {
    val app = applicationContext
    changes.launch {
        try {
            app.dataStore.edit { change(it) }
        } catch (_: java.io.IOException) {
            withContext(Dispatchers.Main) {
                Toast.makeText(app, "Couldn’t save update preferences.", Toast.LENGTH_SHORT).show()
            }
        }
    }
}

private suspend fun Context.checkLatest(manual: Boolean): Check = withContext(Dispatchers.IO) {
    try {
        // Reserve the daily check atomically across both entry points.
        var allowed = manual
        dataStore.edit {
            val now = System.currentTimeMillis()
            if (manual || due(it[automatic] ?: true, it[lastCheck], now)) {
                allowed = true
                it[lastCheck] = now
            }
        }
        if (!allowed) return@withContext Check()
        val result = fetchRelease(BuildConfig.VERSION_NAME)
        val prefs = dataStore.data.first()
        if (!manual && prefs[automatic] == false) return@withContext Check()
        if (result.update != null && !shouldShow(result.update.version, prefs[skipped], manual)) Check()
        else result
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        Check(RETRY)
    }
}

private fun Context.openPage(path: String) {
    try {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PROJECT + path)))
    } catch (_: android.content.ActivityNotFoundException) {
        Toast.makeText(this, "Open github.com/Gianeuz/brief-insight in a browser.", Toast.LENGTH_LONG).show()
    }
}

@Composable
internal fun AutomaticUpdate() {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var offer by remember { mutableStateOf<Release?>(null) }
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (offer == null) offer = context.checkLatest(false).update
        }
    }
    offer?.let { UpdateDialog(it) { offer = null } }
}

@Composable
internal fun UpdateDialog(release: Release, close: () -> Unit) {
    val context = LocalContext.current
    fun later() {
        context.persist { it[lastCheck] = System.currentTimeMillis() }
        close()
    }
    AlertDialog(
        onDismissRequest = { later() },
        title = { Text("Update available") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Now Brief " + release.version, style = MaterialTheme.typography.titleLarge)
                Text("Installed · " + BuildConfig.VERSION_NAME)
                if (release.highlights.isNotEmpty()) {
                    Text("What’s new", style = MaterialTheme.typography.titleMedium)
                    release.highlights.forEach { Text("•  $it") }
                }
                Text("Opens the official Brief Insight release on GitHub. You choose whether to install it.",
                    style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Button({ close(); context.openPage("/releases/tag/" + release.version) },
                    Modifier.fillMaxWidth()) { Text("Update now") }
                TextButton({ later() }) { Text("Remind me later") }
                TextButton({
                    context.persist { it[skipped] = release.version }
                    close()
                }) { Text("Skip this version") }
            }
        }
    )
}

@Composable
internal fun SoftwareUpdate() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs by context.dataStore.data.collectAsState(initial = emptyPreferences())
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf(Check()) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Current version · " + BuildConfig.VERSION_NAME, style = MaterialTheme.typography.titleMedium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Automatic update checks")
                Text("Check GitHub when you open Now Brief, at most once a day.",
                    style = MaterialTheme.typography.bodySmall)
            }
            BriefSwitch(prefs[automatic] ?: true) { on -> context.persist { it[automatic] = on } }
        }
        OutlinedButton({
            busy = true
            result = Check()
            scope.launch {
                try { result = context.checkLatest(true) } finally { busy = false }
            }
        }, enabled = !busy) { Text(if (busy) "Checking…" else "Check for updates") }
        if (result.message.isNotBlank()) Text(result.message, style = MaterialTheme.typography.bodyMedium)
        FlowRow {
            TextButton({ context.openPage("/releases") }) { Text("What’s new") }
            TextButton({ context.openPage("") }) { Text("View on GitHub") }
        }
    }
    result.update?.let { UpdateDialog(it) { result = Check() } }
}
