// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import android.content.Context
import android.widget.ImageView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.kakao.taxi.service.BriefArt
import com.kakao.taxi.ui.theme.currentPeriod

internal data class HomeChoice(
    val primary: String = ORIGINAL,
    val both: Boolean = false,
    val rotate: Boolean = false
) {
    val layout get() = if (both && rotate) ROTATE else primary
    val other get() = if (primary == CLASSIC) ORIGINAL else CLASSIC

    fun toggle(style: String) = when {
        both -> HomeChoice(if (style == primary) other else primary)
        style == primary -> this
        else -> copy(both = true, rotate = true)
    }

    companion object {
        const val ORIGINAL = "Original"
        const val CLASSIC = "Classic"
        const val ROTATE = "Rotate"

        fun fromSaved(layout: String?, both: Boolean = false, rotate: Boolean = false) =
            HomeChoice(if (layout == CLASSIC) CLASSIC else ORIGINAL, both, both && rotate)
    }
}

internal fun Context.homeChoice() = getSharedPreferences("brief", 0).let {
    HomeChoice.fromSaved(it.getString("homeLayout", null), it.getBoolean("homeBoth", false),
        it.getBoolean("homeRotate", false))
}

@Composable
internal fun previewStyle(mode: String, first: String = HomeChoice.CLASSIC): String {
    if (mode != HomeChoice.ROTATE) return mode
    val style by produceState(first, first) {
        while (true) {
            kotlinx.coroutines.delay(10_000L)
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
            .putBoolean("homeRotate", value.rotate).remove("landscapeSize").apply()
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
                    !choice.both -> "Select both styles to switch every 10 seconds."
                    choice.rotate -> "Switches every 10 seconds."
                    choice.primary == HomeChoice.CLASSIC -> "Paused on Classic icon."
                    else -> "Paused on Original."
                }, style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = choice.rotate, onCheckedChange = null, enabled = choice.both)
        }
        OutlinedButton({ preview = true }, Modifier.fillMaxWidth()) { Text("Preview widget") }
        WidgetEditor(choice)
    }
    if (preview) AlertDialog(
        onDismissRequest = { preview = false },
        title = { Text(if (choice.rotate) "Rotating styles" else "Widget preview") },
        text = {
            val style = previewStyle(choice.layout, choice.primary)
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
private fun HomeArt(
    art: BriefArt,
    options: SlideOptions,
    data: WidgetSky,
    mode: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    clockOverride: String? = null
) {
    val context = LocalContext.current
    val image = remember(art, mode, data, options.adaptive, clockOverride) {
        context.widgetArtwork(art, options, data, WidgetSize(232, 105), mode, clockOverride).first
    }
    AndroidView(factory = { ImageView(it) }, modifier = modifier.aspectRatio(232f / 105f),
        update = { it.setImageBitmap(image) })
}
