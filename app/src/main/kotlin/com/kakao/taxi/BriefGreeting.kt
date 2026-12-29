// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import android.content.SharedPreferences
import androidx.compose.foundation.layout.fillMaxWidth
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
    val preview = preferredGreeting(briefEdition())
    fun update(value: String) {
        val singleLine = value.filterNot { it.isISOControl() }
        if (singleLine.length > 40) return
        name = singleLine
        prefs.edit {
            if (name.isBlank()) remove(NAME) else putString(NAME, name.trim())
        }
    }
    OutlinedTextField(name, ::update, Modifier.fillMaxWidth(), singleLine = true,
        label = { Text("Preferred name") },
        placeholder = { Text("Name, nickname or title") },
        trailingIcon = {
            if (name.isNotEmpty()) IconButton({ update("") }) {
                Icon(Icons.Rounded.Close, contentDescription = "Clear preferred name")
            }
        },
        supportingText = { Text(preview ?: "Leave blank for automatic greetings.") })
    Text("Used in your brief and read aloud. Your lock-screen name is separate. This name stays out of Gemini requests.",
        style = MaterialTheme.typography.bodySmall)
}
