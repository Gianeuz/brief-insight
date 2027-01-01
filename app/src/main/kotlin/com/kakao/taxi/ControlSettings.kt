package com.kakao.taxi

import android.app.TimePickerDialog
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.kakao.taxi.ui.settings.SettingRow
import com.kakao.taxi.ui.theme.BriefSwitch
import org.json.JSONObject
import kotlinx.coroutines.*

private val switches = mapOf(
    "sleepTiming" to "Follow last night’s sleep", "weekend" to "Weekend mode",
    "priorities" to "Prioritize urgent cards", "greeting" to "Contextual greeting",
    "adaptiveSummary" to "Avoid repeated summaries", "history" to "Save briefing history",
    "weatherMotion" to "Weather backgrounds", "haptics" to "Haptic feedback",
    "saver" to "Battery saver", "offline" to "Offline only", "batteryRotation" to "Pause rotation on low battery",
    "spotify" to "Spotify controls", "expandedCards" to "Expandable cards"
)
private val descriptions = mapOf(
    "sleepTiming" to "Use last night’s Health Connect times for morning and evening when available.",
    "weekend" to "Move music, moments and outdoor plans up on Saturdays and Sundays.",
    "priorities" to "Move imminent departures, rain, low battery and deadlines below pinned cards.",
    "history" to "Keep daily summaries and activity totals on this device for 62 days. Turning this off clears them.",
    "offline" to "Use saved and local data. Block new app network requests, including Gemini and update checks.",
    "saver" to "Reduce motion, slow refreshes and pause rotating home widgets.",
    "spotify" to "Use notification access to control the active Spotify session and show recent tracks in memory.",
    "batteryRotation" to "Pause rotating home widgets at 20% or less when unplugged."
)
private val accents = linkedMapOf("Auto" to 0, "Blue" to 0xff3169cd.toInt(), "Green" to 0xff348359.toInt(),
    "Violet" to 0xff8054c7.toInt(), "Rose" to 0xffbe4871.toInt())
private val ranges = mapOf("speed" to 50..200, "budget" to 0..500, "widgetOpacity" to 0..100,
    "newsRefresh" to 5..360, "weatherRefresh" to 5..360, "summaryRefresh" to 5..360,
    "gradient" to 0..3)

@Composable
internal fun ControlSettings() {
    val c = LocalContext.current
    val prefs = c.controls
    var panel by remember { mutableStateOf("") }
    val groups = linkedMapOf(
        "Briefing times" to listOf("sleepTiming","weekend"),
        "Smart cards" to listOf("priorities","greeting","adaptiveSummary","expandedCards","spotify","history"),
        "Colors and motion" to listOf("weatherMotion","haptics"),
        "Data and battery" to listOf("offline","saver","batteryRotation"),
        "Backup and restore" to emptyList()
    )
    groups.keys.forEach { title -> SettingRow({ Text(title) }, onClick = { panel = title },
        trailing = { Text("›", style = MaterialTheme.typography.headlineSmall) }) }
    if (panel.isEmpty()) return
    AlertDialog(onDismissRequest = { panel = "" }, title = { Text(panel) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (panel == "Briefing times") {
                Text("Auto switches at these local times. Choose a start time to edit it.")
                Edition.entries.forEachIndexed { index, edition ->
                    val schedule = BriefControls.base
                    val start = schedule.starts[index]
                    OutlinedButton({
                        TimePickerDialog(c, { _, h, m ->
                            val next = schedule.update(index,h*60+m)
                            if (next != null) {
                                prefs.edit { putString("schedule",next.starts.joinToString(",")) }
                                c.updateBriefWidgets()
                            } else Toast.makeText(c,"Keep the four start times in order",Toast.LENGTH_SHORT).show()
                        }, start/60,start%60,true).show()
                    }, Modifier.fillMaxWidth()) { Text(edition.title, Modifier.weight(1f)); Text(start.clockTime()) }
                }
                TextButton({ prefs.edit { remove("schedule") }; c.updateBriefWidgets() }) { Text("Reset times") }
                Text("Bedtime suggestions use your sleep goal in Vitals.",style=MaterialTheme.typography.bodySmall)
                if (BriefControls.flag("sleepTiming")) Text("Active starts · " + BriefControls.schedule.starts.joinToString(" · ") { it.clockTime() })
            }
            groups[panel].orEmpty().forEach { key ->
                val on = BriefControls.flag(key, key in listOf("haptics","weatherMotion","expandedCards","batteryRotation"))
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(switches.getValue(key),Modifier.weight(1f),style=MaterialTheme.typography.titleSmall)
                    BriefSwitch(on) { enabled ->
                        prefs.edit {
                            putBoolean(key,enabled)
                            if (!enabled && key == "sleepTiming") { remove("wake"); remove("bed"); remove("sleepDay") }
                        }
                        if (key=="history" && !enabled) c.getSharedPreferences("daily_archive",0).edit { clear() }
                        if (key=="offline") Gemini.invalidate()
                        if (key in listOf("batteryRotation","saver","sleepTiming")) c.updateBriefWidgets()
                    }
                }
                descriptions[key]?.let { Text(it,style=MaterialTheme.typography.bodySmall) }
                if (key=="spotify" && on) TextButton({ c.startActivity(android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }) { Text("Notification access") }
            }
            when (panel) {
                "Colors and motion" -> {
                    Text("Accent color")
                    BriefChoices(accents.keys.toList(), accents.entries.firstOrNull { it.value == BriefControls.number("accent",0) }?.key ?: "Auto") {
                        prefs.edit { putInt("accent",accents.values.elementAt(it)) }
                    }
                    NumberControl("Animation speed","speed",100,listOf(50,75,100,125,150,200),"%")
                }
                "Data and battery" -> {
                    Text("Automatic refresh while the brief or its service is running. Pull to refresh at any time.")
                    listOf("Weather" to "weatherRefresh","Headlines" to "newsRefresh","Daily summary" to "summaryRefresh").forEach { (label,key) ->
                        NumberControl(label,key,30,listOf(5,15,30,60,120,360)," min")
                    }
                    NumberControl("Gemini requests per day","budget",0,listOf(0,5,10,20,50,100,200,500),"")
                    Text("0 means unlimited. At the limit, the brief uses local summaries.")
                }
                "Backup and restore" -> PreferenceFiles()
            }
        }
    },confirmButton = { TextButton({ panel = "" }) { Text("Done") } })
}

@Composable
internal fun NumberControl(label: String,key: String, default: Int, choices: List<Int>, unit: String) {
    val c = LocalContext.current
    val options = choices.map { "$it$unit" }
    Text(label,style=MaterialTheme.typography.titleSmall)
    BriefChoices(options,"${BriefControls.number(key,default)}$unit") {
        c.controls.edit { putInt(key,choices[it]) }
        if (key == "widgetOpacity") c.updateBriefWidgets()
    }
}

private fun Context.backupJson(): String {
    val settings = JSONObject()
    for ((key,value) in controls.all) if (key in ranges || key in switches || key=="schedule" || key=="accent") {
        if (key !in listOf("spotify","history","sleepTiming","offline")) settings.put(key,value)
    }
    val layouts = JSONObject()
    val saved = getSharedPreferences("feed_layouts",0)
    Edition.entries.forEach { layouts.put(it.name,FeedLayout.decode(saved.getString(it.name,null),it).encode()) }
    val home = homeChoice()
    return JSONObject().put("version",1).put("settings",settings).put("layouts",layouts)
        .put("primary",home.primary).put("both",home.both).put("rotate",home.rotate).put("interval",home.seconds).toString()
}

private fun Context.restoreJson(raw: String) {
    val root = JSONObject(raw)
    require(root.getInt("version")==1)
    val settings = root.getJSONObject("settings")
    val layouts = root.getJSONObject("layouts")
    val home = HomeChoice.fromSaved(root.getString("primary"),root.getBoolean("both"),root.getBoolean("rotate"),root.getInt("interval"))
    val decoded = Edition.entries.associateWith { FeedLayout.decode(layouts.getString(it.name),it) }
    controls.edit {
        for (key in switches.keys - setOf("spotify","history","sleepTiming","offline")) {
            if (settings.has(key)) putBoolean(key,settings.getBoolean(key)) else remove(key)
        }
        for ((key,range) in ranges) if (settings.has(key)) putInt(key,settings.getInt(key).also { require(it in range) }) else remove(key)
        putInt("accent",settings.optInt("accent",0).also { require(it in accents.values) })
        putString("schedule",BriefSchedule.parse(settings.optString("schedule")).starts.joinToString(","))
    }
    getSharedPreferences("feed_layouts",0).edit { decoded.forEach { (edition,value) -> putString(edition.name,value.encode()) } }
    getSharedPreferences("brief",0).edit {
        putString("homeLayout",home.primary); putBoolean("homeBoth",home.both)
        putBoolean("homeRotate",home.rotate); putInt("homeRotationSeconds",home.seconds)
    }
}

@Composable
private fun PreferenceFiles() {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    fun transfer(uri: android.net.Uri?, save: Boolean) {
        if (uri == null) return
        scope.launch {
            val result = withContext(Dispatchers.IO) { runCatching {
                if (save) requireNotNull(c.contentResolver.openOutputStream(uri,"wt")).bufferedWriter().use { it.write(c.backupJson()) }
                else requireNotNull(c.contentResolver.openInputStream(uri)).bufferedReader().use {
                    val raw = StringBuilder()
                    while (true) {
                        val char = it.read()
                        if (char < 0) break
                        require(raw.length < 65536)
                        raw.append(char.toChar())
                    }
                    c.restoreJson(raw.toString())
                }
            } }
            if (!save && result.isSuccess) { c.updateBriefWidgets(); (c as? android.app.Activity)?.recreate() }
            Toast.makeText(c,if (result.isSuccess) "Preferences " + if (save) "saved" else "restored" else "Could not process this file",Toast.LENGTH_SHORT).show()
        }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { transfer(it,true) }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { transfer(it,false) }
    Text("Includes card layouts, home style, timing, colors, refresh and display preferences. Restore replaces those settings. No keys, history, personal records or sharing permissions are included.")
    OutlinedButton({ export.launch("now-brief.json") }) { Text("Save backup") }
    OutlinedButton({ restore.launch(arrayOf("application/json","text/plain")) }) { Text("Restore from file") }
}
