// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.kakao.taxi.service.BriefArt

internal val widgetModes = listOf("Default", "Original", "Classic", HomeChoice.ROTATE, "Weather", "Overview", "Tasks", "Next event")
internal val widgetPages = listOf("Today", "Weather", "News", "Vitals")
internal const val WIDGET_PAGE = "widgetPage"

internal data class WidgetChoice(val mode: String, val page: Int) {
    fun resolved(default: String) = if (mode == "Default" || mode !in widgetModes) default else mode
    fun encode() = "$mode|$page"
    companion object {
        fun read(raw: String?): WidgetChoice {
            val saved = raw?.substringBefore('|')
            val mode = when (saved) {
                "Auto", "Compact", "Expanded", "Landscape" -> HomeChoice.ORIGINAL
                else -> saved?.takeIf { it in widgetModes } ?: "Default"
            }
            val page = raw?.substringAfter('|', "")?.toIntOrNull()?.takeIf { it in widgetPages.indices } ?: 0
            return WidgetChoice(mode, page)
        }
    }
}

internal val Context.widgetChoices get() = getSharedPreferences("home_instances", 0)
internal fun Context.widgetChoice(id: Int) = WidgetChoice.read(widgetChoices.getString(id.toString(), null))

@Composable
internal fun WidgetEditor(default: HomeChoice) {
    val context = LocalContext.current
    val manager = AppWidgetManager.getInstance(context)
    var active by remember { mutableStateOf<Int?>(null) }
    var version by remember { mutableIntStateOf(0) }
    var instances by remember { mutableStateOf(emptyList<Triple<Int, String, WidgetSize>>()) }
    androidx.lifecycle.compose.LifecycleResumeEffect(context, version) {
        instances = BriefHomeWidget.providers.flatMap { type ->
            manager.getAppWidgetIds(ComponentName(context, type)).map { id ->
                Triple(id, when (type) {
                    WeatherWidget::class.java -> "Weather"
                    OverviewWidget::class.java -> "Overview"
                    else -> "Home"
                }, manager.getAppWidgetOptions(id).widgetSize())
            }
        }
        onPauseOrDispose {}
    }
    HorizontalDivider()
    Text("Individual widgets", style = MaterialTheme.typography.titleMedium)
    if (instances.isEmpty()) Text("Add a Now Brief home widget on your launcher to customize its layout and tap action.",
        style = MaterialTheme.typography.bodySmall)
    instances.forEach { (id, name, size) ->
        val choice = context.widgetChoice(id)
        val base = if (name == "Home") default.layout else name
        OutlinedButton({ active = id }, Modifier.fillMaxWidth()) {
            Text("$name #$id · ${size.width} × ${size.height} dp\n${choice.resolved(base)} → ${widgetPages[choice.page]}")
        }
        if (active == id) key(id) {
            var draft by remember { mutableStateOf(choice) }
            val mode = previewStyle(draft.resolved(base), default)
            val options = remember { SlideOptions.load(context) }
            var calendarAllowed by remember { mutableStateOf(context.allowed(android.Manifest.permission.READ_CALENDAR)) }
            val event by produceState<List<String>?>(null, mode, calendarAllowed) {
                value = if (mode == "Next event") kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    context.nextEventLines()
                } else null
            }
            val sky = remember(options, event) { context.widgetSky(options).copy(event = event) }
            val art = remember { BriefArt.current() }
            AlertDialog(onDismissRequest = { active = null }, title = { Text("$name #$id") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        WidgetCanvas(Modifier.fillMaxWidth().heightIn(max = 152.dp)
                            .aspectRatio(size.width.toFloat() / size.height), size) {
                            context.drawWidgetArtwork(it, art, options, sky, size, mode)
                        }
                        Text("Layout", style = MaterialTheme.typography.titleSmall)
                        BriefChoices(widgetModes, draft.mode) { draft = draft.copy(mode = widgetModes[it]) }
                        if (mode == "Next event") {
                            Text("Shows the next timed event on your home screen.",style=MaterialTheme.typography.bodySmall)
                            val request = androidx.activity.compose.rememberLauncherForActivityResult(
                                androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
                            ) { calendarAllowed = it; if (it) BriefHomeWidget.refresh(context) }
                            if (!calendarAllowed)
                                TextButton({ request.launch(android.Manifest.permission.READ_CALENDAR) }) { Text("Allow calendar access") }
                        }
                        Text(if (mode == "Tasks") "Shows counts only. Task titles stay off the widget."
                            else if (draft.resolved(base) == HomeChoice.ROTATE) "Classic icon and Original switch every ${default.durationLabel}."
                            else if (mode == "Next event") "Uses today and tomorrow’s calendars." else "Default follows the $name widget settings.", style = MaterialTheme.typography.bodySmall)
                        Text("Open on tap", style = MaterialTheme.typography.titleSmall)
                        BriefChoices(widgetPages, widgetPages[draft.page]) { draft = draft.copy(page = it) }
                        TextButton({ draft = WidgetChoice.read(null) }) { Text("Reset this widget") }
                    }
                }, confirmButton = { Button({
                    context.widgetChoices.edit { putString(id.toString(), draft.encode()) }
                    BriefHomeWidget.refresh(context)
                    version++
                    active = null
                }) { Text("Save") } },
                dismissButton = { TextButton({ active = null }) { Text("Cancel") } })
        }
    }
}
