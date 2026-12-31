// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import com.kakao.taxi.ui.settings.SettingRow
import android.content.SharedPreferences
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit

private const val NAME = "preferredName"

// Personalize at display time so the name stays out of Gemini requests and saved summaries.
internal fun namedGreeting(edition: Edition, language: String, name: String): String? {
    val address = name.trim().takeIf { it.isNotEmpty() } ?: return null
    val welcome = when (language) {
        "Filipino" -> when (edition) {
            Edition.Morning -> "Magandang umaga"
            Edition.Midday -> "Magandang hapon"
            Edition.Evening, Edition.Night -> "Magandang gabi"
        }
        "Taglish" -> when (edition) {
            Edition.Morning -> "Good morning"
            Edition.Midday -> "Magandang hapon"
            Edition.Evening -> "Good evening"
            Edition.Night -> "Magandang gabi"
        }
        else -> when (edition) {
            Edition.Morning -> "Good morning"
            Edition.Midday -> "Good afternoon"
            Edition.Evening -> "Good evening"
            Edition.Night -> "Good night"
        }
    }
    val ending = if (address.last() in ".!?") "" else "."
    return "$welcome, $address$ending"
}

@Composable
internal fun preferredGreeting(edition: Edition): String? {
    val prefs = LocalContext.current.routinePrefs
    fun read() = namedGreeting(edition, prefs.getString("language", null).orEmpty(), prefs.getString(NAME, null).orEmpty())
    var greeting by remember(prefs, edition) { mutableStateOf(read()) }
    DisposableEffect(prefs, edition) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == NAME || key == "language" || key == null) greeting = read()
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return greeting
}

@Composable
internal fun PreferredNameField() {
    val prefs = LocalContext.current.routinePrefs
    var name by remember { mutableStateOf(prefs.getString(NAME, null).orEmpty()) }
    val edition = briefEdition()
    var editing by rememberSaveable { mutableStateOf(false) }
    SettingRow(title = { Text("Preferred name") },
        summary = { Text(name.ifBlank { "Automatic greeting" }, color = MaterialTheme.colorScheme.primary) },
        onClick = { editing = true })
    if (!editing) return
    var draft by rememberSaveable { mutableStateOf(name) }
    val preview = namedGreeting(edition, prefs.getString("language", "English").orEmpty(), draft)
    AlertDialog(
        onDismissRequest = { editing = false },
        title = { Text("Preferred name") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(draft, { input ->
                    val clean = input.filterNot { it.isISOControl() }
                    if (clean.length <= 40) draft = clean
                }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("Name or nickname") },
                    trailingIcon = {
                        if (draft.isNotEmpty()) IconButton({ draft = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear preferred name")
                        }
                    },
                    supportingText = { Text(preview ?: "Leave blank for automatic greetings.") })
                Text("Used in your brief and read aloud. Your lock-screen name is separate. This name stays out of Gemini requests.")
            }
        },
        confirmButton = { TextButton({
            name = draft.trim()
            prefs.edit { if (name.isBlank()) remove(NAME) else putString(NAME, name) }
            editing = false
        }) { Text("Save") } },
        dismissButton = { TextButton({ editing = false }) { Text("Cancel") } }
    )
}
