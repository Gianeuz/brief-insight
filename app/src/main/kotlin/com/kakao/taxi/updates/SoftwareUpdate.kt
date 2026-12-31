// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi.updates

import com.kakao.taxi.ui.settings.SectionDivider
import com.kakao.taxi.ui.settings.SettingRow
import com.kakao.taxi.ui.settings.SettingSwitch
import com.kakao.taxi.ui.settings.SettingsLink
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
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal val automatic = booleanPreferencesKey("updates.automatic")
private val lastCheck = longPreferencesKey("updates.lastSuccess")
private val lastOffered = stringPreferencesKey("updates.lastOffered")
private val offeredAt = longPreferencesKey("updates.offeredAt")
private val checkLock = Mutex()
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

internal suspend fun Context.checkLatest(manual: Boolean, background: Boolean = false): Check =
    withContext(Dispatchers.IO) {
        try {
            checkLock.withLock {
                val before = dataStore.data.first()
                if (!manual && !due(before[automatic] ?: true, if (background) null else before[lastCheck],
                        System.currentTimeMillis())) return@withLock Check()
                val result = fetchRelease(BuildConfig.VERSION_NAME)
                ensureActive()
                val release = result.update
                if (release == null) {
                    if (!background && result.message == CURRENT) {
                        dataStore.edit { it[lastCheck] = System.currentTimeMillis() }
                    }
                    return@withLock result
                }
                val prefs = dataStore.data.first()
                if (!manual && prefs[automatic] == false) return@withLock Check()
                val now = System.currentTimeMillis()
                if (!shouldAlert(release.version, prefs[skipped], prefs[lastOffered], prefs[offeredAt],
                        now, background, manual)) {
                    if (!background) dataStore.edit { it[lastCheck] = now }
                    return@withLock Check()
                }
                if (background) {
                    if (postUpdate(release)) dataStore.edit {
                        // Keep the in-app popup eligible even after a background alert.
                        it[lastOffered] = release.version
                        it.remove(offeredAt)
                        it.remove(lastCheck)
                    }
                }
                result
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Check(RETRY)
        }
    }

private fun Context.openPage(url: String) {
    try {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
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
    LaunchedEffect(release.version) {
        context.clearUpdateNotification()
        context.persist {
            it[lastOffered] = release.version
            it[offeredAt] = System.currentTimeMillis()
            it[lastCheck] = System.currentTimeMillis()
        }
    }
    fun later() {
        context.persist { it[offeredAt] = System.currentTimeMillis() }
        close()
    }
    AlertDialog(
        onDismissRequest = { later() },
        title = { Text("Now Brief ${release.version} is available") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Installed · " + BuildConfig.VERSION_NAME)
                if (release.highlights.isNotEmpty()) {
                    Text("What’s new", style = MaterialTheme.typography.titleMedium)
                    release.highlights.forEach { Text("•  $it") }
                }
                Text("Download the APK from GitHub, then open it to confirm installation.",
                    style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Button({ close(); context.openPage(release.apkUrl) },
                    Modifier.fillMaxWidth()) { Text("Download APK") }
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
    SettingSwitch(
        value = prefs[automatic] ?: true,
        title = { Text("Automatic update checks") },
        summary = { Text("Check when you open the app and in the background. Allow notifications for alerts.") },
        onValueChange = { on -> context.persist { it[automatic] = on } }
    )
    SectionDivider()
    SettingRow(
        title = { Text(if (busy) "Checking for updates…" else "Check for updates") },
        summary = {
            Text("Current version · " + BuildConfig.VERSION_NAME)
            if (result.message.isNotBlank()) Text(result.message, color = MaterialTheme.colorScheme.primary)
        },
        onClick = if (busy) null else ({
            busy = true
            result = Check()
            scope.launch {
                try { result = context.checkLatest(true) } finally { busy = false }
            }
            Unit
        })
    )
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    SectionDivider()
    SettingsLink("What’s new") { context.openPage("$PROJECT/releases") }
    SectionDivider()
    SettingsLink("View on GitHub") { context.openPage(PROJECT) }
    result.update?.let { UpdateDialog(it) { result = Check() } }
}
