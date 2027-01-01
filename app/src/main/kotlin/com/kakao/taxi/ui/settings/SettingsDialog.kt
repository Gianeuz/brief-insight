// Modified by Gianeuz for Brief Insight (2027). See NOTICE.
package com.kakao.taxi.ui.settings

import android.view.Gravity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider

internal fun settingsSurface(dark: Boolean) = if (dark) Color(0xFF17181E) else Color.White

@Composable
internal fun SettingsDialog(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    properties: DialogProperties = DialogProperties()
) {
    val colors = MaterialTheme.colorScheme
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            securePolicy = properties.securePolicy,
            dismissOnBackPress = properties.dismissOnBackPress,
            dismissOnClickOutside = properties.dismissOnClickOutside
        )
    ) {
        val window = (LocalView.current.parent as DialogWindowProvider).window
        SideEffect {
            window.setGravity(Gravity.BOTTOM)
            window.setDimAmount(.38f)
        }
        Surface(
            modifier = Modifier.widthIn(max = 540.dp).fillMaxWidth().padding(12.dp),
            color = settingsSurface(colors.surface.luminance() < .5f),
            contentColor = colors.onSurface,
            shape = RoundedCornerShape(28.dp)
        ) {
            Column(Modifier.padding(top = 22.dp, bottom = 8.dp)) {
                Box(Modifier.padding(horizontal = 24.dp).semantics { heading() }) {
                    ProvideTextStyle(MaterialTheme.typography.titleLarge.copy(
                        fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold,
                        letterSpacing = (-.3).sp
                    ), title)
                }
                Spacer(Modifier.height(12.dp))
                // Keep the title and actions visible as the keyboard reduces the available height.
                Box(Modifier.weight(1f, fill = false).fillMaxWidth()
                    .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                    CompositionLocalProvider(LocalContentColor provides colors.onSurfaceVariant) {
                        ProvideTextStyle(MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 15.sp, lineHeight = 21.sp, letterSpacing = 0.sp
                        ), text)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (dismissButton != null) {
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { dismissButton() }
                        VerticalDivider(Modifier.height(20.dp), color = colors.onSurface.copy(alpha = .15f))
                    }
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { confirmButton() }
                }
            }
        }
    }
}

@Composable
internal fun SettingsAction(onClick: () -> Unit, enabled: Boolean = true, content: @Composable () -> Unit) {
    TextButton(onClick, Modifier.fillMaxWidth().heightIn(min = 50.dp), enabled = enabled) {
        ProvideTextStyle(MaterialTheme.typography.titleMedium.copy(
            fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, letterSpacing = 0.sp
        ), content)
    }
}

@Composable
internal fun SettingsChoiceDialog(
    label: String,
    options: List<String>,
    selectedIndex: Int,
    detail: String? = null,
    close: () -> Unit,
    choose: (Int) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    SettingsDialog(
        onDismissRequest = close,
        title = { Text(label) },
        text = {
            Column(Modifier.selectableGroup()) {
                if (detail != null) Text(detail, Modifier.padding(start = 4.dp, end = 4.dp, bottom = 12.dp),
                    fontSize = 14.sp, lineHeight = 20.sp)
                options.forEachIndexed { index, option ->
                    val selected = index == selectedIndex
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                            .background(if (selected) colors.primary.copy(alpha = .10f) else Color.Transparent)
                            .selectable(selected, role = Role.RadioButton) {
                                close()
                                choose(index)
                            }
                            .heightIn(min = 50.dp).padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(option, Modifier.weight(1f), fontSize = 16.sp, lineHeight = 22.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) colors.primary else colors.onSurface)
                        if (selected) Icon(Icons.Rounded.Check, null,
                            Modifier.padding(start = 8.dp).size(22.dp), tint = colors.primary)
                    }
                }
            }
        },
        confirmButton = { SettingsAction(close) { Text("Cancel") } }
    )
}
