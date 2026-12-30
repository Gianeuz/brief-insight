// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.edit
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.kakao.taxi.data.repository.WeatherPlace
import com.kakao.taxi.data.repository.searchCities
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun WeatherLocationPicker(current: WeatherPlace?, close: () -> Unit, select: (WeatherPlace?) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    var query by rememberSaveable { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf(emptyList<WeatherPlace>()) }
    var message by remember { mutableStateOf<String?>(null) }
    val prefs = context.getSharedPreferences("brief", 0)
    var denied by remember { mutableStateOf(prefs.getBoolean("locationDenied", false)) }
    fun deviceResult() {
        denied = !context.allowed(Manifest.permission.ACCESS_COARSE_LOCATION)
        prefs.edit { putBoolean("locationDenied", denied) }
        if (!denied) select(null)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { deviceResult() }
    val settings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { deviceResult() }
    fun search() {
        if (loading || query.trim().length < 2) return
        keyboard?.hide()
        loading = true
        message = null
        results = emptyList()
        scope.launch {
            try {
                results = searchCities(query)
                if (results.isEmpty()) message = "No matches. Try a nearby town or add the country."
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                message = "Couldn’t look up cities. Check your connection and search again."
            } finally {
                loading = false
            }
        }
    }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Weather location") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                current?.let { Text("Selected city · ${it.name}") }
                Text("Search for a city without sharing your device location.", style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(query, {
                    query = it.take(100)
                    message = null
                    results = emptyList()
                }, Modifier.fillMaxWidth(), enabled = !loading, label = { Text("City or town") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { search() }))
                Button(::search, Modifier.fillMaxWidth(), enabled = !loading && query.trim().length >= 2) {
                    Text(if (loading) "Searching…" else "Search")
                }
                Text("Searches go to Open-Meteo · GeoNames", style = MaterialTheme.typography.bodySmall)
                message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                results.forEach { place ->
                    Text(place.name, Modifier.fillMaxWidth().clickable { select(place) }.padding(vertical = 14.dp),
                        color = MaterialTheme.colorScheme.primary)
                    HorizontalDivider()
                }
                val openSettings = denied && !context.allowed(Manifest.permission.ACCESS_COARSE_LOCATION)
                if (openSettings) Text("Location access is off. You can keep using city search.")
                OutlinedButton({
                    when {
                        context.allowed(Manifest.permission.ACCESS_COARSE_LOCATION) -> select(null)
                        openSettings -> settings.launch(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null)))
                        else -> permission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                    }
                }, Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.LocationOn, null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (openSettings) "Allow in Settings" else "Use device location")
                }
                Text("Approximate location is enough for weather.", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(close) { Text("Close") } }
    )
}
