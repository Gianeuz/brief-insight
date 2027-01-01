// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi.ui.theme

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.Lifecycle
import com.kakao.taxi.service.BriefArt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import androidx.compose.ui.res.colorResource
import com.kakao.taxi.R
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

// A null override means "follow the system", so track loading separately.
// Keep the splash color until both persisted preferences have arrived.
@Composable
internal fun rememberBriefTheme(darkOverride: Flow<Boolean?>, oledEnabled: Flow<Boolean>): Pair<Boolean, Boolean>? {
    val persisted by remember(darkOverride, oledEnabled) {
        combine(darkOverride, oledEnabled) { dark, oled -> dark to oled }
    }.collectAsState(initial = null)
    val theme = persisted
    if (theme == null) {
        Box(Modifier.fillMaxSize().background(colorResource(R.color.ic_launcher_background)))
        return null
    }
    return (theme.first ?: androidx.compose.foundation.isSystemInDarkTheme()) to theme.second
}

@Composable
internal fun ComponentActivity.BriefTheme(
    isDarkTheme: Boolean,
    isOledTheme: Boolean,
    content: @Composable () -> Unit
) {
    SideEffect {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !isDarkTheme
            isAppearanceLightNavigationBars = !isDarkTheme
        }
    }
    val scheme = briefColors(isDarkTheme, isOledTheme)
    MaterialTheme(colorScheme = scheme, shapes = Shapes(medium = RoundedCornerShape(26.dp))) {
        Box(Modifier.fillMaxSize().background(briefBackground(isDarkTheme, isOledTheme))) {
            content()
        }
    }
}

internal fun briefColors(isDarkTheme: Boolean, isOledTheme: Boolean) =
    if (isDarkTheme) darkColorScheme(
        primary = Color(0xFFABCBFF),
        onPrimary = Color(0xFF0D315E),
        surface = if (isOledTheme) Color.Black else Color(0xFF141927),
        onSurface = Color(0xFFF7F8FF),
        onSurfaceVariant = Color(0xFFC3C8D6),
        secondaryContainer = Color(0xFF354866),
        onSecondaryContainer = Color(0xFFDCEAFF),
        surfaceContainerHighest = if (isOledTheme) Color(0xFF171719) else Color(0xDB242B3D)
    ) else lightColorScheme(
        primary = Color(0xFF245DC3),
        onPrimary = Color.White,
        onSurface = Color(0xFF171D2C),
        onSurfaceVariant = Color(0xFF535C70),
        secondaryContainer = Color(0xFFE4EDFF),
        onSecondaryContainer = Color(0xFF204E97),
        surfaceContainerHighest = Color(0xE6FFFFFF)
    )

@Composable
internal fun briefBackground(isDarkTheme: Boolean, isOledTheme: Boolean): Brush {
    val period = currentPeriod()
    val top = when (period) {
        BriefArt.MORNING -> if (isDarkTheme) 0xFF182C4C else 0xFFC2E1FF
        BriefArt.AFTERNOON -> if (isDarkTheme) 0xFF1A3328 else 0xFFD5EED2
        BriefArt.EVENING -> if (isDarkTheme) 0xFF2B224C else 0xFFD4D2FB
        BriefArt.NIGHT -> if (isDarkTheme) 0xFF181F44 else 0xFFC8D4FA
    }
    val middle = when (period) {
        BriefArt.MORNING -> if (isDarkTheme) 0xFF131F36 else 0xFFD8EEFF
        BriefArt.AFTERNOON -> if (isDarkTheme) 0xFF15241D else 0xFFE6F3DA
        BriefArt.EVENING -> if (isDarkTheme) 0xFF1E1938 else 0xFFE3DFFB
        BriefArt.NIGHT -> if (isDarkTheme) 0xFF12162F else 0xFFDDDDFB
    }
    val bottom = when (period) {
        BriefArt.MORNING -> if (isDarkTheme) 0xFF0D1018 else 0xFFEAF6FF
        BriefArt.AFTERNOON -> if (isDarkTheme) 0xFF0D1018 else 0xFFF3F6E3
        BriefArt.EVENING -> if (isDarkTheme) 0xFF0D1018 else 0xFFF1EDFD
        BriefArt.NIGHT -> if (isDarkTheme) 0xFF0D1018 else 0xFFEEEBFE
    }
    val oled = isDarkTheme && isOledTheme
    val start by animateColorAsState(if (oled) Color.Black else Color(top), label = "Sky")
    val center by animateColorAsState(if (oled) Color.Black else Color(middle), label = "Horizon")
    val end by animateColorAsState(if (oled) Color.Black else Color(bottom), label = "Base")
    return Brush.verticalGradient(listOf(start, center, end))
}

@Composable
internal fun currentPeriod(): BriefArt {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    return produceState(BriefArt.current(), lifecycle, com.kakao.taxi.BriefControls.schedule) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = BriefArt.current()
                delay(60000L - System.currentTimeMillis() % 60000L)
            }
        }
    }.value
}

@Composable
internal fun BriefSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?) {
    val track by animateColorAsState(
        if (checked) Color(0xFF3478F6) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.27f),
        label = "Switch track"
    )
    val offset by animateDpAsState(if (checked) 20.dp else 0.dp, label = "Switch thumb")
    val modifier = if (onCheckedChange == null) Modifier else Modifier.toggleable(
        checked, role = Role.Switch, onValueChange = onCheckedChange)
    Box(modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(46.dp, 26.dp)
            .drawBehind { drawRoundRect(track, cornerRadius = CornerRadius(size.height / 2)) }
            .padding(3.dp)) {
            Box(Modifier.offset { IntOffset(offset.roundToPx(), 0) }.size(20.dp).background(Color.White, CircleShape))
        }
    }
}
