// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.*
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import kotlin.math.roundToInt
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.kakao.taxi.service.BriefArt
import com.kakao.taxi.ui.theme.currentPeriod

internal data class HomeChoice(
    val primary: String = ORIGINAL,
    val both: Boolean = false,
    val rotate: Boolean = false,
    val seconds: Int = DEFAULT_SECONDS
) {
    val intervalMillis get() = seconds * 1000
    val durationLabel get() = if (seconds == 1) "1 second" else "$seconds seconds"
    val layout get() = if (both && rotate) ROTATE else primary
    val other get() = if (primary == CLASSIC) ORIGINAL else CLASSIC

    fun toggle(style: String) = when {
        both -> copy(primary = if (style == primary) other else primary, both = false, rotate = false)
        style == primary -> this
        else -> copy(both = true, rotate = true)
    }

    companion object {
        const val ORIGINAL = "Original"
        const val CLASSIC = "Classic"
        const val ROTATE = "Rotate"

        const val DEFAULT_SECONDS = 10
        val intervals = 1..60

        fun fromSaved(layout: String?, both: Boolean = false, rotate: Boolean = false,
                      seconds: Int = DEFAULT_SECONDS) =
            HomeChoice(if (layout == CLASSIC) CLASSIC else ORIGINAL, both, both && rotate,
                seconds.takeIf { it in intervals } ?: DEFAULT_SECONDS)
    }
}

internal fun Context.homeChoice() = getSharedPreferences("brief", 0).let {
    HomeChoice.fromSaved(it.getString("homeLayout", null), it.getBoolean("homeBoth", false),
        it.getBoolean("homeRotate", false), it.getInt("homeRotationSeconds", HomeChoice.DEFAULT_SECONDS))
}

@Composable
internal fun previewStyle(mode: String, choice: HomeChoice): String {
    if (mode != HomeChoice.ROTATE) return mode
    val style by produceState(choice.primary, choice) {
        value = choice.primary
        while (true) {
            kotlinx.coroutines.delay(choice.intervalMillis.toLong())
            value = HomeChoice(value).other
        }
    }
    return style
}

@Composable
internal fun HomeWidgetSettings() {
    Card(Modifier.fillMaxWidth()) {
        Text("Home widget", Modifier.padding(start = 18.dp, top = 16.dp),
            style = MaterialTheme.typography.titleLarge)
        HomeWidgetOptions()
    }
}

@Composable
internal fun HomeWidgetOptions() {
    val context = LocalContext.current
    val art = currentPeriod()
    var choice by remember { mutableStateOf(context.homeChoice()) }
    var options by remember { mutableStateOf(SlideOptions.load(context)) }
    var preview by rememberSaveable { mutableStateOf(false) }
    LifecycleResumeEffect(context) {
        choice = context.homeChoice()
        options = SlideOptions.load(context)
        onPauseOrDispose {}
    }
    val data = context.widgetSky(options)
    fun save(value: HomeChoice) {
        if (choice == value) return
        choice = value
        context.getSharedPreferences("brief", 0).edit()
            .putString("homeLayout", value.primary).putBoolean("homeBoth", value.both)
            .putBoolean("homeRotate", value.rotate).putInt("homeRotationSeconds", value.seconds)
            .remove("landscapeSize").apply()
        BriefHomeWidget.refresh(context)
    }
    Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        @Composable
        fun Option(label: String, mode: String, modifier: Modifier) {
            val selected = choice.both || choice.primary == mode
            val colors = MaterialTheme.colorScheme
            Surface(
                modifier = modifier.toggleable(selected, role = Role.Checkbox,
                    enabled = !selected || choice.both) { save(choice.toggle(mode)) },
                shape = RoundedCornerShape(18.dp),
                color = if (selected) colors.secondaryContainer else colors.surface,
                border = BorderStroke(if (selected) 2.dp else 1.dp,
                    if (selected) colors.primary else colors.outlineVariant)
            ) {
                Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    HomeArt(art, options, data, mode)
                    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(selected, onCheckedChange = null)
                        Spacer(Modifier.width(6.dp))
                        Text(label, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale
            if (maxWidth >= 110.dp + 180.dp * scale) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Option("Classic icon", HomeChoice.CLASSIC, Modifier.weight(1f))
                    Option("Original", HomeChoice.ORIGINAL, Modifier.weight(1f))
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Option("Classic icon", HomeChoice.CLASSIC, Modifier.fillMaxWidth())
                    Option("Original", HomeChoice.ORIGINAL, Modifier.fillMaxWidth())
                }
            }
        }
        Row(Modifier.fillMaxWidth().toggleable(choice.rotate, enabled = choice.both, role = Role.Switch) {
            save(choice.copy(rotate = it))
        }, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Rotate styles", style = MaterialTheme.typography.titleMedium)
                Text(when {
                    !choice.both -> "Select both styles to rotate."
                    choice.rotate -> "Switches every ${choice.durationLabel}."
                    choice.primary == HomeChoice.CLASSIC -> "Paused on Classic icon."
                    else -> "Paused on Original."
                }, style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = choice.rotate, onCheckedChange = null, enabled = choice.both)
        }
        RotationInterval(choice.seconds) { save(choice.copy(seconds = it)) }
        OutlinedButton({ preview = true }, Modifier.fillMaxWidth()) { Text("Preview widget") }
        var appearance by rememberSaveable { mutableStateOf(false) }
        TextButton({ appearance = !appearance }, Modifier.fillMaxWidth()) {
            Text(if (appearance) "Hide appearance" else "Widget appearance")
        }
        if (appearance) {
            val styles = listOf("Time of day","Ocean","Orchid","Peach")
            Text("Gradient",style=MaterialTheme.typography.titleSmall)
            BriefChoices(styles,styles[BriefControls.number("gradient",0)]) {
                context.controls.edit().putInt("gradient",it).apply()
                BriefHomeWidget.refresh(context)
            }
            NumberControl("Background opacity","widgetOpacity",100,listOf(0,25,50,75,100),"%")
        }
        WidgetEditor(choice)
    }
    if (preview) AlertDialog(
        onDismissRequest = { preview = false },
        title = { Text(if (choice.rotate) "Rotating styles" else "Widget preview") },
        text = {
            val style = previewStyle(choice.layout, choice)
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (period in BriefArt.entries) {
                    Text(period.scheduleLabel, style = MaterialTheme.typography.titleSmall)
                    Box(Modifier.width(164.dp)) {
                        HomeArt(period, options, data, style, clockOverride = period.sampleClock())
                    }
                }
            }
        },
        confirmButton = { TextButton({ preview = false }) { Text("Done") } }
    )
}

@Composable
private fun RotationInterval(seconds: Int, onSave: (Int) -> Unit) {
    val range = HomeChoice.intervals
    var draft by remember(seconds) { mutableIntStateOf(seconds) }
    val label = if (draft == 1) "1 second" else "$draft seconds"
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Switch interval", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Text(label, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton({ onSave(draft - 1) }, enabled = draft > range.first) {
            Icon(Icons.Rounded.Remove, "Decrease by one second")
        }
        Slider(
            value = draft.toFloat(),
            onValueChange = { draft = it.roundToInt() },
            onValueChangeFinished = { onSave(draft) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = range.last - range.first - 1,
            modifier = Modifier.weight(1f).semantics {
                contentDescription = "Switch interval"
                stateDescription = label
            }
        )
        IconButton({ onSave(draft + 1) }, enabled = draft < range.last) {
            Icon(Icons.Rounded.Add, "Increase by one second")
        }
    }
}

@Composable
private fun HomeArt(
    art: BriefArt,
    options: SlideOptions,
    data: WidgetSky,
    mode: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    clockOverride: String? = null
) {
    val context = LocalContext.current
    val viewport = remember { WidgetSize(232, 105) }
    WidgetCanvas(modifier.aspectRatio(232f / 105f), viewport) {
        context.drawWidgetArtwork(it, art, options, data, viewport, mode, clockOverride)
    }
}
