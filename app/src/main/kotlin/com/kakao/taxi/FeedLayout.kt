// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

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
import androidx.compose.ui.layout.onSizeChanged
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
    Philippines("Philippine updates"), Music("Music"), Summary("Daily summary")
}

internal data class FeedLayout(
    val order: List<FeedCard>,
    val hidden: Set<FeedCard> = emptySet(),
    val pinned: Set<FeedCard> = emptySet(),
    val compact: Boolean = false
) {
    val visible get() = order.filterNot { it in hidden }.sortedByDescending { it in pinned }

    fun toggleVisibility(card: FeedCard) = if (card in hidden) copy(hidden = hidden - card)
        else copy(hidden = hidden + card, pinned = pinned - card)
    fun togglePin(card: FeedCard) = if (card in pinned) copy(pinned = pinned - card)
        else copy(pinned = pinned + card, hidden = hidden - card)

    fun move(card: FeedCard, delta: Int): FeedLayout {
        val group = visible.filter { (it in pinned) == (card in pinned) }
        if (card !in group) return this
        val other = group.getOrNull(group.indexOf(card) + delta) ?: return this
        return copy(order = order.map { when (it) { card -> other; other -> card; else -> it } })
    }

    fun encode() = listOf(order, hidden, pinned).joinToString("|") { cards ->
        cards.joinToString(",") { it.name }
    } + "|$compact"

    companion object {
        fun defaults(edition: Edition): FeedLayout {
            val order = FeedCard.entries.toMutableList()
            if (edition == Edition.Evening || edition == Edition.Night) {
                order.remove(FeedCard.Tomorrow)
                order.add(0, FeedCard.Tomorrow)
            }
            if (edition != Edition.Morning) {
                order.removeAll(listOf(FeedCard.Activity, FeedCard.Week))
                order.addAll(order.indexOf(FeedCard.Summary), listOf(FeedCard.Activity, FeedCard.Week))
            }
            return FeedLayout(order)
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
internal fun FeedEditor(initial: Edition, close: () -> Unit) {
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
    Dialog(close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.systemBarsPadding().padding(horizontal = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Edit feed", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                    TextButton(close) { Text("Done") }
                }
                Box {
                    OutlinedButton({ expanded = true }, Modifier.fillMaxWidth()) {
                        Text(edition.title)
                        Icon(Icons.Default.ArrowDropDown, null)
                    }
                    DropdownMenu(expanded, { expanded = false }) {
                        Edition.entries.forEach { option ->
                            DropdownMenuItem({ Text(option.title) }, { edition = option; expanded = false })
                        }
                    }
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(false, true).forEach { compact ->
                            FilterChip(layout.compact == compact, { save(layout.copy(compact = compact)) },
                                { Text(if (compact) "Compact" else "Expanded") })
                        }
                    }
                    Text("Drag the handles to reorder. Pin cards to keep them first. Changes save automatically.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val visible = layout.visible
                    if (visible.isEmpty()) Text("Only the opening and shortcuts are visible.", Modifier.padding(vertical = 12.dp))
                    visible.forEach { card ->
                        key(edition, card) {
                            var offset by remember { mutableFloatStateOf(0f) }
                            var height by remember { mutableIntStateOf(0) }
                            var dragging by remember { mutableStateOf(false) }
                            fun move(direction: Int): Boolean {
                                val next = layout.move(card, direction)
                                if (next == layout) return false
                                save(next)
                                return true
                            }
                            val drag = rememberDraggableState { delta ->
                                offset += delta
                                while (height > 0 && abs(offset) > height / 2f) {
                                    val direction = if (offset > 0) 1 else -1
                                    if (!move(direction)) { offset = 0f; break }
                                    offset -= direction * height
                                }
                            }
                            val pinned = card in layout.pinned
                            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).onSizeChanged { height = it.height }
                                .zIndex(if (dragging) 1f else 0f).graphicsLayer { translationY = offset }
                                .background(if (dragging) MaterialTheme.colorScheme.secondaryContainer
                                    else MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp)),
                                verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.DragHandle, "Reorder ${card.title}", Modifier.size(48.dp)
                                    .semantics {
                                        customActions = listOf(CustomAccessibilityAction("Move up") { move(-1) },
                                            CustomAccessibilityAction("Move down") { move(1) })
                                    }.draggable(drag, Orientation.Vertical,
                                        onDragStarted = { dragging = true },
                                        onDragStopped = { dragging = false; offset = 0f }).padding(12.dp))
                                Text(card.title, Modifier.weight(1f))
                                IconButton({ save(layout.togglePin(card)) }) {
                                    Icon(if (pinned) Icons.Default.PushPin else Icons.Outlined.PushPin,
                                        (if (pinned) "Unpin " else "Pin ") + card.title,
                                        tint = if (pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton({ save(layout.toggleVisibility(card)) }) {
                                    Icon(Icons.Default.VisibilityOff, "Hide ${card.title}")
                                }
                            }
                        }
                    }
                    if (layout.hidden.isNotEmpty()) {
                        HorizontalDivider()
                        Text("Hidden", Modifier.padding(vertical = 12.dp), style = MaterialTheme.typography.titleMedium)
                        layout.order.filter { it in layout.hidden }.forEach { card ->
                            TextButton({ save(layout.toggleVisibility(card)) }) {
                                Icon(Icons.Default.Add, null)
                                Text("Show ${card.title}")
                            }
                        }
                    }
                    HorizontalDivider()
                    TextButton({ confirm = true }) { Text("Apply to all editions") }
                    TextButton({ save(FeedLayout.defaults(edition)) }) { Text("Reset this edition") }
                    Text("Cards appear when data is available. Hiding a card only changes Today. Manage permissions and Gemini sharing in Settings.",
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 20.dp))
                }
            }
        }
    }
    if (confirm) AlertDialog({ confirm = false }, title = { Text("Replace all feed layouts?") },
        text = { Text("Use this order, card visibility and size for all four editions.") },
        confirmButton = { TextButton({ save(layout, true); confirm = false }) { Text("Apply") } },
        dismissButton = { TextButton({ confirm = false }) { Text("Cancel") } })
}
