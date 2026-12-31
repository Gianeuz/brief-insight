// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import android.content.Context
import android.widget.ImageView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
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

// Keep older homeLayout values working and remember the size when switching styles.
internal data class HomeChoice(
    val original: Boolean,
    val size: String,
    val classicIcon: Boolean = false
) {
    val layout get() = when {
        !original -> size
        classicIcon -> CLASSIC
        else -> ORIGINAL
    }

    companion object {
        const val ORIGINAL = "Original"
        const val CLASSIC = "Classic"
        val sizes = listOf("Auto", "Compact", "Expanded")
        fun fromSaved(layout: String?, previousSize: String?) = HomeChoice(
            original = layout !in sizes,
            size = layout?.takeIf { it in sizes }
                ?: previousSize?.takeIf { it in sizes } ?: "Auto",
            classicIcon = layout == CLASSIC
        )
    }
}

internal fun Context.homeChoice() = getSharedPreferences("brief", 0).let {
    HomeChoice.fromSaved(it.getString("homeLayout", null), it.getString("landscapeSize", null))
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
            .putString("homeLayout", value.layout).putString("landscapeSize", value.size).apply()
        BriefHomeWidget.refresh(context)
    }
    Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        @Composable
        fun Option(
            label: String,
            mode: String,
            selected: Boolean,
            modifier: Modifier,
            previewModifier: Modifier = Modifier.fillMaxWidth(),
            onSelect: () -> Unit
        ) {
            val colors = MaterialTheme.colorScheme
            Surface(
                modifier = modifier.selectable(selected, role = Role.RadioButton, onClick = onSelect),
                shape = RoundedCornerShape(18.dp),
                color = if (selected) colors.secondaryContainer else colors.surface,
                border = BorderStroke(if (selected) 2.dp else 1.dp,
                    if (selected) colors.primary else colors.outlineVariant)
            ) {
                Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    HomeArt(
                        art = art,
                        options = options,
                        data = data,
                        mode = mode,
                        large = mode !in listOf(HomeChoice.ORIGINAL, HomeChoice.CLASSIC) && choice.size == "Expanded",
                        modifier = previewModifier
                    )
                    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected, onClick = null)
                        Spacer(Modifier.width(6.dp))
                        Text(label, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
        val isClassic = choice.original && choice.classicIcon
        val isGreeting = choice.original && !choice.classicIcon
        val isLandscape = !choice.original
        BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
            val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale
            val wide = maxWidth >= 110.dp + 180.dp * scale
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (wide) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Option(
                            label = "Classic icon",
                            mode = HomeChoice.CLASSIC,
                            selected = isClassic,
                            modifier = Modifier.weight(1f)
                        ) { save(choice.copy(original = true, classicIcon = true)) }
                        Option(
                            label = "Original",
                            mode = HomeChoice.ORIGINAL,
                            selected = isGreeting,
                            modifier = Modifier.weight(1f)
                        ) { save(choice.copy(original = true, classicIcon = false)) }
                    }
                } else {
                    Option(
                        label = "Classic icon",
                        mode = HomeChoice.CLASSIC,
                        selected = isClassic,
                        modifier = Modifier.fillMaxWidth()
                    ) { save(choice.copy(original = true, classicIcon = true)) }
                    Option(
                        label = "Original",
                        mode = HomeChoice.ORIGINAL,
                        selected = isGreeting,
                        modifier = Modifier.fillMaxWidth()
                    ) { save(choice.copy(original = true, classicIcon = false)) }
                }
                Option(
                    label = "Landscape",
                    mode = choice.size,
                    selected = isLandscape,
                    modifier = Modifier.fillMaxWidth(),
                    previewModifier = Modifier.widthIn(max = 220.dp).fillMaxWidth()
                ) { save(choice.copy(original = false)) }
            }
        }
        if (isClassic) {
            Text("Classic pill with the original icon and colors synced to the time of day.",
                style = MaterialTheme.typography.bodySmall)
        } else if (isGreeting) {
            Text("Time and greeting pill synced to the time of day.",
                style = MaterialTheme.typography.bodySmall)
        } else {
            BriefChoices(HomeChoice.sizes, choice.size) { save(choice.copy(size = HomeChoice.sizes[it])) }
            if (choice.size == "Auto") Text("Resize the widget to switch between compact and expanded.",
                style = MaterialTheme.typography.bodySmall)
        }
        OutlinedButton({ preview = true }, Modifier.fillMaxWidth()) { Text("Preview widget") }
        WidgetEditor(choice.layout)
    }
    if (preview) AlertDialog(
        onDismissRequest = { preview = false },
        title = {
            Text(when {
                choice.original && choice.classicIcon -> "Classic icon"
                choice.original -> "Original"
                else -> "Landscape"
            })
        },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (period in BriefArt.entries) {
                    Text(when (period) {
                        BriefArt.MORNING -> "Morning  ·  4 AM – Noon"
                        BriefArt.AFTERNOON -> "Afternoon  ·  Noon – 5 PM"
                        BriefArt.EVENING -> "Evening  ·  5 PM – 9 PM"
                        BriefArt.NIGHT -> "Night  ·  9 PM – 4 AM"
                    }, style = MaterialTheme.typography.titleSmall)
                    if (choice.layout != "Expanded") Box(Modifier.width(164.dp)) {
                        HomeArt(
                            art = period,
                            options = options,
                            data = data,
                            mode = choice.layout,
                            large = false,
                            clockOverride = period.sampleClock()
                        )
                    }
                    if (choice.layout == "Auto" || choice.layout == "Expanded") {
                        HomeArt(period, options, data, choice.layout, true)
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
    large: Boolean,
    modifier: Modifier = Modifier.fillMaxWidth(),
    clockOverride: String? = null
) {
    val context = LocalContext.current
    val image = remember(art, mode, large, data, options.adaptive, clockOverride) {
        when (mode) {
            HomeChoice.CLASSIC -> context.widgetArtwork(art, options, data, WidgetSize(232, 105), HomeChoice.CLASSIC).first
            HomeChoice.ORIGINAL -> context.widgetArtwork(art, options, data, WidgetSize(232, 105), HomeChoice.ORIGINAL, clockOverride).first
            else -> context.homeImage(art, options, data, large)
        }
    }
    AndroidView(factory = { ImageView(it) }, modifier = modifier.aspectRatio(232f / 105f),
        update = { it.setImageBitmap(image) })
}
