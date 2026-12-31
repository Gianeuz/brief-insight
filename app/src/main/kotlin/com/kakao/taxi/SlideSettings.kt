// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import android.Manifest
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import com.kakao.taxi.service.BriefArt
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.zIndex
import androidx.lifecycle.repeatOnLifecycle
import com.kakao.taxi.ui.theme.BriefSwitch
import com.kakao.taxi.ui.theme.currentPeriod
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import android.widget.ImageView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

@Composable
internal fun SlideSettings() {
    Card(Modifier.fillMaxWidth()) {
        LockScreenWidgetOptions(showHeader = true)
    }
}

@Composable
internal fun LockScreenWidgetOptions(showHeader: Boolean = false) {
    val context = LocalContext.current
    var o by remember { mutableStateOf(SlideOptions.load(context)) }
    var expanded by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var preview by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var playing by remember { mutableStateOf(true) }
    var pending by remember { mutableStateOf<SlideKind?>(null) }
    val life = LocalLifecycleOwner.current
    fun set(value: SlideOptions) {
        o = value
        value.save(context)
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        pending?.let { if (granted) set(o.copy(cards = o.cards + it)) }
        pending = null
    }
    DisposableEffect(life) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                o = SlideOptions.load(context)
                val allowed = o.cards.filter { kind ->
                    when (kind) {
                        SlideKind.Events -> context.allowed(Manifest.permission.READ_CALENDAR)
                        SlideKind.Steps -> context.allowed(Manifest.permission.ACTIVITY_RECOGNITION)
                        else -> true
                    }
                }.toSet()
                if (allowed != o.cards) set(o.copy(cards = allowed))
            }
        }
        life.lifecycle.addObserver(observer)
        onDispose { life.lifecycle.removeObserver(observer) }
    }
    val art = currentPeriod()
    val motion = o.motion && LocalBriefMotion.current
    val scale = androidx.compose.ui.platform.LocalDensity.current.density
    val slides by produceState(listOf(greeting(art, o.name) to 5), life, art, o) {
        life.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = withContext(Dispatchers.IO) { BriefWidget.cards(context, o, art) }
                delay(5000)
            }
        }
    }
    var index by remember(o.order, o.cards, o.name) { mutableIntStateOf(0) }
    val current = index % slides.size
    val slide = slides[current].first
    LaunchedEffect(playing, index, slides, life) {
        if (playing && slides.size > 1) life.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            delay(slides[current].second * 1000L)
            index = (current + 1) % slides.size
        }
    }
    val styles = listOf("Classic", "Landscape", "Glass", "Minimal")
    Column(
        Modifier.padding(
            horizontal = if (showHeader) 14.dp else 18.dp,
            vertical = 12.dp
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (showHeader || slides.size > 1) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (showHeader) {
                    Text("Lock screen", Modifier.weight(1f).padding(start = 4.dp),
                        style = MaterialTheme.typography.titleLarge)
                } else {
                    Text("Live preview", Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (slides.size > 1) {
                    Text("${current + 1} / ${slides.size}", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    IconButton(onClick = { playing = !playing }) {
                        Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            if (playing) "Pause preview" else "Play preview")
                    }
                }
            }
        }
        WidgetPreview(o.style == "Glass", o.opacity, o.lockHeight) {
            PreviewBackground(art, o, motion, scale)
            Crossfade(slide, Modifier.matchParentSize(),
                animationSpec = if (motion) androidx.compose.animation.core.tween(280) else androidx.compose.animation.core.snap(),
                label = "Widget preview") { frame ->
                val bitmap = remember(scale, o.style, o.opacity, frame) { slideText(o, frame, scale) }
                AndroidView(factory = { ImageView(it) }, modifier = Modifier.fillMaxSize(),
                    update = {
                        it.setImageBitmap(bitmap)
                        it.contentDescription = listOf(frame.title, frame.subtitle).joinToString(" ")
                    })
            }
            if (motion) BriefBadgeMotion(art, Modifier.matchParentSize())
        }
        @Composable
        fun StyleCard(style: String, modifier: Modifier) {
            val selected = o.style == style
            val colors = MaterialTheme.colorScheme
            val option = remember(o, style) { o.copy(style = style) }
            val previewBg = remember(scale, art, style, o.opacity, o.adaptive, o.cards) {
                slideBackground(context, art, option, animated = false, scale = scale)
            }
            val previewText = remember(scale, art, style, o.opacity, o.name) {
                slideText(option, greeting(art, o.name), scale)
            }
            Surface(
                modifier = modifier.selectable(selected, role = Role.RadioButton) {
                    set(o.copy(style = style))
                },
                shape = RoundedCornerShape(18.dp),
                color = if (selected) colors.secondaryContainer else colors.surface,
                border = BorderStroke(
                    if (selected) 2.dp else 1.dp,
                    if (selected) colors.primary else colors.outlineVariant
                )
            ) {
                Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    val pillModifier = Modifier.fillMaxWidth().aspectRatio(384f / 104f)
                    if (style == "Glass") {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(Color(0xFF253C76), Color(0xFF8482CF), Color(0xFFF5B19B))
                                    )
                                )
                                .padding(horizontal = 6.dp, vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(pillModifier) {
                                AndroidView(factory = { ImageView(it) }, modifier = Modifier.matchParentSize(),
                                    update = { it.setImageBitmap(previewBg) })
                                AndroidView(factory = { ImageView(it) }, modifier = Modifier.matchParentSize(),
                                    update = { it.setImageBitmap(previewText) })
                            }
                        }
                    } else {
                        Box(Modifier.fillMaxWidth().padding(vertical = 7.dp), contentAlignment = Alignment.Center) {
                            Box(pillModifier) {
                                AndroidView(factory = { ImageView(it) }, modifier = Modifier.matchParentSize(),
                                    update = { it.setImageBitmap(previewBg) })
                                AndroidView(factory = { ImageView(it) }, modifier = Modifier.matchParentSize(),
                                    update = { it.setImageBitmap(previewText) })
                            }
                        }
                    }
                    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected, onClick = null)
                        Spacer(Modifier.width(6.dp))
                        Text(style, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
            val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
            val wide = maxWidth >= 110.dp + 180.dp * fontScale
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (wide) {
                    styles.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            pair.forEach { style -> StyleCard(style, Modifier.weight(1f)) }
                        }
                    }
                } else {
                    styles.forEach { style -> StyleCard(style, Modifier.fillMaxWidth()) }
                }
            }
        }
        Text(
            "Lock-screen pill with time-of-day icon, colors, and rotating highlights.",
            style = MaterialTheme.typography.bodySmall
        )
        OutlinedButton({ preview = true }, Modifier.fillMaxWidth()) { Text("Preview widget") }
        ToggleRow("Smart rotation", o.smart) { set(o.copy(smart = it)) }
        if (o.smart) Text("Show timely cards first and skip repeated highlights.",
            style = MaterialTheme.typography.bodySmall)
        ToggleRow(if (o.style == "Classic" && !o.adaptive) "Animate icon and gradient" else "Animate icon", o.motion) { set(o.copy(motion = it)) }
        if (o.motion && !motion) Text("Motion is paused by your appearance or power settings.")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = { index = (current + 1) % slides.size }, enabled = slides.size > 1) {
                Text("Next card")
            }
            FilledTonalButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Done" else "Customize") }
        }
        AnimatedVisibility(expanded) {
            Column {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Pill height · ${o.lockHeight} dp", Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { set(o.copy(lockHeight = NOW_BAR_HEIGHT)) }) { Text("Now Bar") }
                }
                Slider(o.lockHeight.toFloat(), { o = o.copy(lockHeight = kotlin.math.round(it).toInt()) },
                    valueRange = lockHeights.first.toFloat()..lockHeights.last.toFloat(),
                    steps = lockHeights.last - lockHeights.first - 1, onValueChangeFinished = { set(o) })
                Text("Width scales with height. Leave room around the pill in LockStar and move it above the media bar to avoid overlap.",
                    style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(12.dp))
                Text("Background opacity · ${o.opacity}%")
                Slider(o.opacity.toFloat(), { o = o.copy(opacity = it.toInt()) },
                    valueRange = 0f..100f, onValueChangeFinished = { set(o) })
                ToggleRow("Match wallpaper colors", o.adaptive) { set(o.copy(adaptive = it)) }
                HorizontalDivider(Modifier.padding(vertical = 12.dp))
                Text("Card rotation", style = MaterialTheme.typography.titleMedium)
                Text("Repeats on the lock screen and all Gradient widgets. Cards without data are skipped.",
                    style = MaterialTheme.typography.bodySmall)
                Text("Drag the handles to reorder cards.", style = MaterialTheme.typography.bodySmall)
                val active = o.order.filter { it in o.cards }
                var start = 0
                active.forEachIndexed { index, kind ->
                    val end = start + o.duration(kind)
                    val from = start
                    key(kind) {
                        var height by remember { mutableIntStateOf(0) }
                        var offset by remember { mutableFloatStateOf(0f) }
                        var dragging by remember { mutableStateOf(false) }
                        val tint by animateColorAsState(if (dragging) MaterialTheme.colorScheme.secondaryContainer
                            else Color.Transparent, label = "Dragging")
                        val drag = rememberDraggableState { delta ->
                            if (height > 0) {
                                offset += delta
                                val direction = if (offset > 0) 1 else -1
                                if (kotlin.math.abs(offset) > height / 2f) {
                                    val moved = o.move(kind, direction)
                                    if (moved != o) {
                                        o = moved
                                        offset -= direction * height
                                    } else offset = 0f
                                }
                            }
                        }
                        Column(Modifier.onSizeChanged { height = it.height }
                            .zIndex(if (dragging) 1f else 0f)
                            .graphicsLayer { translationY = offset }
                            .background(tint, RoundedCornerShape(16.dp))) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.DragHandle, "Reorder ${kind.label}",
                                Modifier.size(48.dp).draggable(drag, Orientation.Vertical,
                                    onDragStarted = { dragging = true },
                                    onDragStopped = {
                                        dragging = false
                                        offset = 0f
                                        set(o)
                                    }).padding(10.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        ToggleRow(kind.label, true) {
                            set(o.copy(cards = o.cards - kind))
                        }
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("$from–$end s", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary)
                            var menu by remember { mutableStateOf(false) }
                            Box {
                                OutlinedButton(onClick = { menu = true },
                                    contentPadding = PaddingValues(horizontal = 10.dp)) {
                                    Text("${o.duration(kind)} s")
                                    Icon(Icons.Default.KeyboardArrowDown, "Duration for ${kind.label}")
                                }
                                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                    SlideOptions.durations.forEach { seconds ->
                                        DropdownMenuItem(text = { Text("$seconds seconds") }, onClick = {
                                            menu = false
                                            set(o.copy(seconds = o.seconds + (kind to seconds)))
                                        })
                                    }
                                }
                            }
                            IconButton(onClick = { set(o.move(kind, -1)) }, enabled = index > 0) {
                                Icon(Icons.Default.KeyboardArrowUp, "Move ${kind.label} up")
                            }
                            IconButton(onClick = { set(o.move(kind, 1)) }, enabled = index < active.lastIndex) {
                                Icon(Icons.Default.KeyboardArrowDown, "Move ${kind.label} down")
                            }
                        }
                        HorizontalDivider(Modifier.padding(top = 4.dp))
                        }
                    }
                    start = end
                }
                if (active.isEmpty()) Text("Only the Now Brief shortcut is shown.")
                TextButton(onClick = { set(o.copy(order = SlideKind.entries, seconds = emptyMap())) }) {
                    Text("Reset order and timing")
                }
                Text("Available cards", style = MaterialTheme.typography.titleMedium)
                Text("Weather uses your last saved location. Rain and storm forecasts are not emergency alerts.",
                    style = MaterialTheme.typography.bodySmall)
                o.order.filterNot { it in o.cards }.forEach { kind ->
                    ToggleRow(kind.label, kind in o.cards) { enabled ->
                        val permission = when (kind) {
                            SlideKind.Events -> Manifest.permission.READ_CALENDAR
                            SlideKind.Steps -> Manifest.permission.ACTIVITY_RECOGNITION
                            else -> null
                        }
                        when {
                            enabled && permission != null && !context.allowed(permission) -> {
                                pending = kind
                                request.launch(permission)
                            }
                            else -> {
                                set(o.copy(cards = if (enabled) o.cards + kind else o.cards - kind))
                            }
                        }
                    }
                }
            }
        }
    }
    if (preview) AlertDialog(
        onDismissRequest = { preview = false },
        title = { Text("Lock screen · ${o.style}") },
        text = {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                for (period in BriefArt.entries) {
                    Text(period.scheduleLabel, style = MaterialTheme.typography.titleSmall)
                    val periodText = remember(scale, period, o.style, o.opacity, o.name) {
                        slideText(o, greeting(period, o.name), scale)
                    }
                    WidgetPreview(o.style == "Glass", o.opacity, o.lockHeight.coerceAtMost(64)) {
                        PreviewBackground(period, o, motion, scale)
                        AndroidView(factory = { ImageView(it) }, modifier = Modifier.matchParentSize(),
                            update = { it.setImageBitmap(periodText) })
                        if (motion) BriefBadgeMotion(period, Modifier.matchParentSize())
                    }
                }
            }
        },
        confirmButton = { TextButton({ preview = false }) { Text("Done") } }
    )
}

@Composable
private fun BoxScope.PreviewBackground(art: BriefArt, options: SlideOptions, motion: Boolean, scale: Float) {
    val context = LocalContext.current
    val gradient = options.gradientResource(art, motion)
    if (gradient != 0) {
        // Changing the slide or dragging the opacity slider must not restart the loop.
        key(gradient) {
            AndroidView(factory = { ImageView(it).apply { setImageResource(gradient) } },
                modifier = Modifier.matchParentSize(),
                update = { it.imageAlpha = options.opacity * 255 / 100 })
        }
    } else {
        val bitmap = remember(scale, art, options.style, options.opacity, options.adaptive, options.cards, motion) {
            slideBackground(context, art, options, motion, scale)
        }
        AndroidView(factory = { ImageView(it) }, modifier = Modifier.matchParentSize(),
            update = { it.setImageBitmap(bitmap) })
    }
}

@Composable
private fun WidgetPreview(glass: Boolean, opacity: Int, height: Int, content: @Composable BoxScope.() -> Unit) {
    val frame = Modifier.fillMaxWidth().padding(vertical = 8.dp)
    val pill = Modifier.width((height * 384f / 104f).dp).aspectRatio(384f / 104f)
    if (!glass) {
        Box(frame, contentAlignment = Alignment.Center) { Box(pill, content = content) }
        return
    }
    // Only the preview owns its backdrop. Keep the lock-screen bitmap and
    // its icon/text layers above the lens so the lettering stays sharp.
    val backdrop = rememberLayerBackdrop()
    Box(frame.clip(RoundedCornerShape(22.dp)), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize().layerBackdrop(backdrop)) {
            val w = size.width
            val h = size.height
            drawRect(Brush.linearGradient(listOf(Color(0xFF253C76), Color(0xFF8482CF), Color(0xFFF5B19B))))
            val wave = Path().apply {
                moveTo(0f, .18f * h)
                cubicTo(.33f * w, 1.27f * h, .51f * w, -.26f * h, w, .18f * h)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(wave, Brush.linearGradient(listOf(Color(0xFF71DBD5), Color(0xFF337EB0),
                Color(0xFF28356E)), Offset.Zero, Offset(.8f * w, h)))
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFFCE9E), Color(0xFFEB8BB8),
                Color(0x00DB7CC2)), Offset(w, .8f * h), .43f * w), .43f * w, Offset(w, .8f * h))
        }
        Box(Modifier.padding(horizontal = 12.dp, vertical = 21.dp).then(pill)) {
            if (opacity > 0) Box(Modifier.matchParentSize().padding(1.dp)
                .graphicsLayer { alpha = opacity / 100f }
                .drawBackdrop(backdrop = backdrop, shape = { RoundedCornerShape(50) },
                    effects = {
                        vibrancy()
                        blur(6.dp.toPx())
                        lens(12.dp.toPx(), 19.dp.toPx(), chromaticAberration = true)
                    }))
            content()
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = change)
        .heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        BriefSwitch(checked, null)
    }
}
