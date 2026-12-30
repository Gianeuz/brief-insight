// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.kakao.taxi.data.model.WeatherData
import com.kakao.taxi.service.BriefArt
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

internal val LocalForecastBounds = compositionLocalOf<Modifier> { Modifier }

@Composable
internal fun rememberLandscape(weather: WeatherData): Landscape {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    fun periodNow() = skyPeriod(System.currentTimeMillis(), weather.sunriseAt, weather.sunsetAt, BriefArt.current())
    val period by key(weather.sunriseAt, weather.sunsetAt) {
        produceState(periodNow(), lifecycle) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    value = periodNow()
                    delay(60_000L - System.currentTimeMillis() % 60_000L)
                }
            }
        }
    }
    val code = weather.currentCode ?: weather.forecast.firstOrNull()?.code
    val sky = skyFor(code)
    val adaptive = LocalWallpaper.current
    val colors = context.horizon(period, sky, adaptive)
    return remember(period, code, colors, weather.sunriseAt, weather.sunsetAt, weather.windSpeed) {
        Landscape(period, sky, colors, weather.sunriseAt, weather.sunsetAt, code, weather.windSpeed.toFloat())
    }
}

@Composable
internal fun feedColors(edition: Edition, scene: Landscape): List<Color> {
    val motion = LocalBriefMotion.current
    val adaptive = LocalWallpaper.current
    val mix = if (adaptive) .72f else .35f
    val top = lerp(edition.top, lerp(Color(scene.colors.zenith), Color.White, .73f), mix)
    val bottom = lerp(edition.bottom, lerp(Color(scene.colors.glow), Color.White, .82f), mix)
    val spec = if (motion) tween<Color>(700) else snap<Color>()
    val a by animateColorAsState(top, spec, label = "Upper sky")
    val b by animateColorAsState(bottom, spec, label = "Horizon")
    return listOf(a, b)
}

@Composable
internal fun ForecastScene(
    w: WeatherData, scene: Landscape, entrance: BriefEntrance = BriefEntrance.Still,
    start: Int = 0, open: (() -> Unit)? = null
) {
    val motion = LocalBriefMotion.current
    var expanded by rememberSaveable { mutableStateOf(false) }
    val soft = Color.White.copy(alpha = .94f)
    val ridge by animateColorAsState(Color(scene.colors.ridge), if (motion) tween(280) else snap(),
        label = "Forecast surface")
    Column(LocalForecastBounds.current.fillMaxWidth().background(ridge, RoundedCornerShape(22.dp))
        .clip(RoundedCornerShape(22.dp))) {
        Box(Modifier.fillMaxWidth().then(if (open != null) Modifier.clickable(
            onClickLabel = "Open weather details", onClick = open) else Modifier)) {
            Crossfade(scene, Modifier.matchParentSize(),
                animationSpec = if (motion) tween(700) else snap(), label = "Weather change") {
                SkyView(it, Modifier.fillMaxSize())
            }
            Column(Modifier.fillMaxWidth(.66f).padding(start = 18.dp, top = 16.dp, bottom = 13.dp)) {
                val heading = if (w.cityId == null) w.cityName else w.cityName.substringBefore(',')
                Text(heading, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("${w.temperature.roundToInt()}°C", color = Color.White, fontSize = 40.sp,
                    lineHeight = 46.sp, fontWeight = FontWeight.Medium)
                Text(w.condition, color = Color.White, fontSize = 15.sp)
                Text("↑${w.high}°  ↓${w.low}°  ·  Feels ${w.feelsLike.roundToInt()}°", color = soft, fontSize = 13.sp)
            }
            if (open != null) Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = Color.White,
                modifier = Modifier.align(Alignment.TopEnd).padding(15.dp).size(18.dp))
        }
        Box(Modifier.padding(vertical = 10.dp)) { HourlyStrip(w, entrance, start) }
        if (open != null) {
            HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = Color.White.copy(.18f))
            Row(Modifier.fillMaxWidth().clickable(
                onClickLabel = if (expanded) "Hide conditions" else "Show conditions"
            ) { expanded = !expanded }.heightIn(min = 48.dp).padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(w.nextSunEvent.ifBlank { "Conditions" }, Modifier.weight(1f), color = soft, fontSize = 14.sp)
                Text(if (expanded) "Less" else "More", color = Color.White, fontSize = 14.sp)
                Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null, tint = Color.White)
            }
            AnimatedVisibility(expanded,
                enter = if (motion) expandVertically(tween(280)) + fadeIn(tween(210)) else EnterTransition.None,
                exit = if (motion) shrinkVertically(tween(210)) + fadeOut(tween(150)) else ExitTransition.None) {
                Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf("Humidity" to "${w.humidity}%", "Wind" to "${w.windSpeed.roundToInt()} km/h",
                        "UV index" to w.uvIndex.toString()).forEach { (label, value) ->
                        Column {
                            Text(label, color = soft, fontSize = 13.sp)
                            Text(value, color = Color.White, fontWeight = FontWeight.Medium, fontSize = 16.sp)
                        }
                    }
                }
            }
        }
    }
}
