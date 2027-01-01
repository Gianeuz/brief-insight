// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import com.kakao.taxi.ui.settings.SettingsDialog
import com.kakao.taxi.ui.settings.SettingsAction
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.edit
import kotlin.math.abs

internal enum class FeedCard(val title: String) {
    Weather("Weather"), Trip("Departure"), Calendar("Calendar"), Tasks("My tasks"), Tomorrow("Tomorrow"),
    Activity("Daily activity"), Week("Weekly recap"), News("Headlines"),
    Philippines("Philippine updates"), Music("Music"), Summary("Daily summary"),
    Energy("Energy score"), Coupon("Coupons"), Moments("Memorable moments"),
    Wellbeing("Digital Wellbeing"), Highlights("Smart highlights"),
    Rain("Rain forecast"), Battery("Battery insights"), Sleep("Sleep summary"), School("School schedule"),
    Spotify("Spotify"), Water("Hydration"), Dates("Birthdays and anniversaries"), Bedtime("Bedtime"),
    Comparison("Daily comparison"), Month("Monthly recap"), Weekend("Weekend plans");

    fun supports(edition: Edition) = when (this) {
        Energy -> edition == Edition.Morning
        Coupon -> edition == Edition.Midday
        Calendar -> edition == Edition.Morning || edition == Edition.Midday
        Bedtime, Tomorrow, Moments, Week, Month -> edition == Edition.Evening || edition == Edition.Night
        else -> true
    }
}

internal data class FeedLayout(
    val order: List<FeedCard>,
    val hidden: Set<FeedCard> = emptySet(),
    val pinned: Set<FeedCard> = emptySet(),
    val compact: Boolean = false
) {
    val visible get() = order.filterNot { it in hidden }.sortedByDescending { it in pinned }

    fun visibleFor(edition: Edition) = visible.filter { it.supports(edition) }

    fun toggleVisibility(card: FeedCard) = if (card in hidden) copy(hidden = hidden - card)
        else copy(hidden = hidden + card, pinned = pinned - card)
    fun togglePin(card: FeedCard) = if (card in pinned) copy(pinned = pinned - card)
        else copy(pinned = pinned + card, hidden = hidden - card)

    fun move(card: FeedCard, delta: Int, edition: Edition): FeedLayout {
        val group = visibleFor(edition).filter { (it in pinned) == (card in pinned) }
        if (card !in group) return this
        val other = group.getOrNull(group.indexOf(card) + delta) ?: return this
        return copy(order = order.map { when (it) { card -> other; other -> card; else -> it } })
    }

    fun encode() = listOf(order, hidden, pinned).joinToString("|") { cards ->
        cards.joinToString(",") { it.name }
    } + "|$compact"

    companion object {
        fun defaults(edition: Edition): FeedLayout {
            val first = when (edition) {
                Edition.Morning -> listOf(FeedCard.Weather, FeedCard.Energy, FeedCard.Calendar)
                Edition.Midday -> listOf(FeedCard.Coupon, FeedCard.Calendar, FeedCard.Weather, FeedCard.Activity)
                Edition.Evening, Edition.Night -> listOf(FeedCard.Tomorrow, FeedCard.Moments,
                    FeedCard.Activity, FeedCard.Wellbeing, FeedCard.Weather)
            }
            val rest = listOf(FeedCard.Highlights, FeedCard.Trip, FeedCard.Tasks, FeedCard.Activity,
                FeedCard.School, FeedCard.Dates, FeedCard.Rain, FeedCard.Weekend, FeedCard.News, FeedCard.Philippines,
                FeedCard.Music, FeedCard.Spotify, FeedCard.Sleep, FeedCard.Water, FeedCard.Battery,
                FeedCard.Comparison, FeedCard.Bedtime, FeedCard.Week, FeedCard.Month, FeedCard.Summary)
            // Keep other editions' cards in storage for Apply to all editions.
            return FeedLayout((first + rest + FeedCard.entries).distinct())
        }

        fun decode(raw: String?, edition: Edition): FeedLayout {
            val parts = raw?.split('|') ?: return defaults(edition)
            if (parts.size != 4) return defaults(edition)
            fun cards(index: Int) = parts[index].split(',').mapNotNull { id ->
                FeedCard.entries.find { it.name == id }
            }
            val hidden = cards(1).toSet()
            return FeedLayout((cards(0) + defaults(edition).order).distinct(), hidden,
                cards(2).toSet() - hidden, parts[3].toBoolean())
        }
    }
}

@Composable
internal fun FeedEditor(initial: Edition, dark: Boolean, oled: Boolean, state: com.kakao.taxi.data.model.BriefState, close: () -> Unit) {
    val prefs = LocalContext.current.getSharedPreferences("feed_layouts", 0)
    var edition by rememberSaveable { mutableStateOf(initial) }
    var expanded by remember { mutableStateOf(false) }
    var layout by remember(edition) { mutableStateOf(FeedLayout.decode(prefs.getString(edition.name, null), edition)) }
    fun save(value: FeedLayout, all: Boolean = false) {
        layout = value
        prefs.edit {
            if (all) Edition.entries.forEach { putString(it.name, value.encode()) }
            else putString(edition.name, value.encode())
        }
    }
    var confirm by remember { mutableStateOf(false) }
    val feedback = androidx.compose.ui.platform.LocalView.current
    var preview by rememberSaveable { mutableStateOf(false) }
    val palette = rememberSamsungPalette(edition, dark, oled)
    var previewFocus by remember(edition) { mutableStateOf<FeedCard?>(null) }
    val visible = layout.visibleFor(edition)
    val hidden = layout.order.filter { it in layout.hidden && it.supports(edition) }
    val scroll = rememberScrollState()
    LaunchedEffect(edition) { scroll.scrollTo(0) }
    Dialog(close, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().samsungBriefBackdrop(palette).safeDrawingPadding()
            .padding(horizontal = 18.dp)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Card layout", Modifier.weight(1f), fontSize = 28.sp, fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.7).sp, color = palette.ink)
                IconToggleButton(preview,{ preview = it }) {
                    Icon(Icons.Default.Visibility,"Live preview",tint = if (preview) palette.accent else palette.inkMuted)
                }
                TextButton(close) {
                    Text("Done", color = palette.accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (preview) {
                val previewScroll = rememberScrollState()
                val tasks = rememberTasks()
                val today = java.time.LocalDate.now()
                val coupons = rememberCoupons(today)
                val stride = with(androidx.compose.ui.platform.LocalDensity.current) { 146.dp.roundToPx() }
                LaunchedEffect(edition, visible, previewFocus) {
                    val index = visible.indexOfFirst { it == previewFocus }
                    if (index >= 0) previewScroll.scrollTo(index * stride)
                    else if (previewFocus == null) previewScroll.scrollTo(0)
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(previewScroll).padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    visible.forEachIndexed { position, card ->
                        val detail = when (card) {
                            FeedCard.Weather -> if (state.weather.forecast.isEmpty()) null else "${state.weather.temperature.toInt()}° · ${state.weather.condition}"
                            FeedCard.Tasks -> tasks.taskHint(today, null)
                            FeedCard.Coupon -> "${coupons.size} saved"
                            FeedCard.Rain -> if (state.weather.forecast.isEmpty()) null else state.weather.rainReport(System.currentTimeMillis())
                            FeedCard.News -> state.news.firstOrNull()?.title
                            FeedCard.Summary -> state.summary.daySummary
                            FeedCard.Tomorrow -> state.weather.tomorrow?.condition
                            else -> null
                        }
                        Surface(color = if (card == FeedCard.Weather) Color(0xff4987cc) else palette.cardSurface,
                            contentColor = if (card == FeedCard.Weather) Color.White else palette.ink,
                            shape = RoundedCornerShape(18.dp),modifier = Modifier.width(138.dp)) {
                            Column(Modifier.padding(12.dp)) {
                                Text("${position+1} · ${card.title}",fontSize=12.sp,fontWeight=FontWeight.Bold,maxLines=1)
                                if (!layout.compact) {
                                    Text(detail?.takeIf { it.isNotBlank() } ?: "When available",
                                        fontSize = 11.sp, lineHeight = 14.sp, minLines = 2, maxLines = 2,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
            var viewport by remember { mutableStateOf(Rect.Zero) }
            Column(Modifier.weight(1f).onGloballyPositioned {
                viewport = Rect(it.positionInRoot(), it.size.toSize())
            }.verticalScroll(scroll).padding(bottom = 24.dp)) {
                SamsungBriefCard(palette) {
                    Box {
                        Row(Modifier.fillMaxWidth().clickable { expanded = true }.padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(edition.title, Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                            Icon(Icons.Default.KeyboardArrowDown, "Choose edition", tint = palette.inkSecondary)
                        }
                        DropdownMenu(expanded, { expanded = false }) {
                            Edition.entries.forEach { option ->
                                DropdownMenuItem({ Text(option.title) }, { edition = option; expanded = false })
                            }
                        }
                    }
                    Row(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp)
                        .background(palette.ink.copy(alpha = .06f), CircleShape).padding(4.dp)) {
                        listOf(false, true).forEach { compact ->
                            val selected = layout.compact == compact
                            Surface(selected = selected, onClick = { save(layout.copy(compact = compact)) },
                                shape = CircleShape, modifier = Modifier.weight(1f),
                                color = if (selected) palette.accent else Color.Transparent,
                                contentColor = if (!selected) palette.ink else if (dark) Color.Black else Color.White) {
                                Box(Modifier.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                                    Text(if (compact) "Compact" else "Expanded", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
                Text("Drag to reorder. Pinned cards stay at the top.",
                    Modifier.padding(horizontal = 10.dp, vertical = 14.dp), color = palette.inkSecondary,
                    style = MaterialTheme.typography.bodyMedium)
                SamsungBriefCard(palette) {
                    if (visible.isEmpty()) Text("Add a card from Hidden to show it in this brief.", Modifier.padding(18.dp))
                    visible.forEachIndexed { index, card ->
                        key(edition, card) {
                            EditorCardRow(card, palette, card in layout.pinned, index != visible.lastIndex,
                                scroll, viewport,
                                canMoveUp = index > 0 && (visible[index - 1] in layout.pinned) == (card in layout.pinned),
                                canMoveDown = index < visible.lastIndex && (visible[index + 1] in layout.pinned) == (card in layout.pinned),
                                move = { direction ->
                                    val next = layout.move(card, direction, edition)
                                    if (next == layout) false else { feedback.briefTick(); previewFocus = card; save(next); true }
                                },
                                pin = { previewFocus = card; save(layout.togglePin(card)) },
                                hide = { save(layout.toggleVisibility(card)) })
                        }
                    }
                }
                if (hidden.isNotEmpty()) {
                    Text("Hidden", Modifier.padding(start = 12.dp, top = 22.dp, bottom = 8.dp),
                        color = palette.inkSecondary, fontWeight = FontWeight.SemiBold)
                    SamsungBriefCard(palette) {
                        hidden.forEach { card ->
                            Row(Modifier.fillMaxWidth().clickable { previewFocus = card; save(layout.toggleVisibility(card)) }
                                .padding(horizontal = 16.dp).heightIn(min = 52.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.AddCircle, "Show ${card.title}", tint = palette.accent)
                                Text(card.title, Modifier.padding(start = 12.dp), fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
                Text("Changes save automatically. Cards appear when their content is enabled and available.",
                    Modifier.padding(12.dp), color = palette.inkSecondary, style = MaterialTheme.typography.bodySmall)
                SamsungBriefCard(palette) {
                    TextButton({ confirm = true }, Modifier.fillMaxWidth()) { Text("Apply to all editions", color = palette.accent) }
                    HorizontalDivider(Modifier.padding(horizontal = 18.dp), color = palette.ink.copy(alpha = .09f))
                    TextButton({ save(FeedLayout.defaults(edition)) }, Modifier.fillMaxWidth()) { Text("Reset this edition", color = palette.inkSecondary) }
                }
            }
        }
    }
    if (confirm) SettingsDialog({ confirm = false }, title = { Text("Replace all feed layouts?") },
        text = { Text("Use this order, card visibility and size for all four editions.") },
        confirmButton = { SettingsAction({ save(layout, true); confirm = false }) { Text("Apply") } },
        dismissButton = { SettingsAction({ confirm = false }) { Text("Cancel") } })
}

@Composable
private fun EditorCardRow(
    card: FeedCard, palette: SamsungBriefPalette, pinned: Boolean, divider: Boolean,
    scroll: ScrollState, viewport: Rect, canMoveUp: Boolean, canMoveDown: Boolean,
    move: (Int) -> Boolean, pin: () -> Unit, hide: () -> Unit
) {
    var offset by remember { mutableFloatStateOf(0f) }
    var height by remember { mutableIntStateOf(0) }
    var dragging by remember { mutableStateOf(false) }
    var handleTop by remember { mutableFloatStateOf(0f) }
    var finger by remember { mutableFloatStateOf(0f) }
    fun shift(delta: Float) {
        offset += delta
        while (height > 0 && abs(offset) > height / 2f) {
            val direction = if (offset > 0) 1 else -1
            if (!move(direction)) {
                offset = 0f
                break
            }
            offset -= direction * height
        }
    }
    val drag = rememberDraggableState { delta ->
        finger += delta
        shift(delta)
    }
    // Move the list under the held handle when a drag reaches the viewport edge.
    val shiftBy by rememberUpdatedState(::shift)
    LaunchedEffect(dragging, viewport, canMoveUp, canMoveDown) {
        while (dragging) {
            withFrameNanos { }
            val step = when {
                canMoveUp && finger < viewport.top + height / 2 -> -height / 12f
                canMoveDown && finger > viewport.bottom - height / 2 -> height / 12f
                else -> 0f
            }
            if (step != 0f) shiftBy(scroll.scrollBy(step))
        }
    }
    Box(Modifier.fillMaxWidth().onGloballyPositioned { height = it.size.height }
        .zIndex(if (dragging) 1f else 0f).graphicsLayer { translationY = offset }
        .background(if (dragging) palette.cardSurface else Color.Transparent, RoundedCornerShape(16.dp))) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.DragHandle, "Reorder ${card.title}", Modifier.size(48.dp)
                .onGloballyPositioned { handleTop = it.positionInRoot().y }
                .semantics {
                    customActions = buildList {
                        if (canMoveUp) add(CustomAccessibilityAction("Move up") { move(-1) })
                        if (canMoveDown) add(CustomAccessibilityAction("Move down") { move(1) })
                    }
                }.draggable(drag, Orientation.Vertical,
                    onDragStarted = { finger = handleTop + it.y; dragging = true },
                    onDragStopped = { dragging = false; offset = 0f }).padding(12.dp),
                tint = if (dragging) palette.accent else palette.inkMuted)
            Text(card.title, Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.Medium)
            IconButton(pin) {
                Icon(if (pinned) Icons.Default.PushPin else Icons.Outlined.PushPin,
                    (if (pinned) "Unpin " else "Pin ") + card.title,
                    tint = if (pinned) palette.accent else palette.inkMuted, modifier = Modifier.size(21.dp))
            }
            IconButton(hide) {
                Icon(Icons.Default.RemoveCircle, "Hide ${card.title}", tint = Color(0xFFEB5757),
                    modifier = Modifier.size(21.dp))
            }
        }
        if (divider && !dragging) HorizontalDivider(Modifier.align(Alignment.BottomCenter)
            .padding(start = 52.dp, end = 18.dp), color = palette.ink.copy(alpha = .09f))
    }
}
