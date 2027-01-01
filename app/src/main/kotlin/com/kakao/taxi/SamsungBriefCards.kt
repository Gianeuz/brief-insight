// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kakao.taxi.data.model.WeatherData
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.*
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// ═════════════════════════════════════════════════════════════════════════════
// 1. ENERGY SCORE COMPUTATION & SAMSUNG CLOUD-BLOB MASCOT CARD (00:20 - 00:23)
// ═════════════════════════════════════════════════════════════════════════════

internal data class EnergyScoreSummary(
    val score: Int,
    val delta: Int,
    val headline: String,
    val body: String,
    val sleepFactor: String,
    val activityFactor: String,
    val heartFactor: String,
    val hasRealData: Boolean
)

internal fun computeEnergyScore(
    sleepHours: Float?,
    steps: Int?,
    restingBpm: Int?,
    activeMinutes: Int?
): EnergyScoreSummary {
    val hasSleep = sleepHours != null && sleepHours > 0.5f
    val hasSteps = steps != null && steps > 0
    val hasHr = restingBpm != null && restingBpm in 35..130
    val hasAny = hasSleep || hasSteps || hasHr

    if (!hasAny) {
        return EnergyScoreSummary(
            score = 88,
            delta = 4,
            headline = "Well rested",
            body = "Sync sleep and activity in Vitals or Health Connect to calculate your personalized daily Energy score.",
            sleepFactor = "Not synced yet",
            activityFactor = "Not synced yet",
            heartFactor = "Not synced yet",
            hasRealData = false
        )
    }

    val sleepScore = if (hasSleep) {
        val diff = kotlin.math.abs(sleepHours - 7.8f)
        (100f - diff * 14f).coerceIn(48f, 98f)
    } else 84f

    val activityScore = if (hasSteps) {
        val ratio = (steps / 6000f).coerceIn(0f, 1.35f)
        (58f + ratio * 34f).coerceIn(55f, 96f)
    } else 80f

    val hrScore = if (hasHr) {
        when {
            restingBpm in 48..68 -> 94f
            restingBpm in 69..78 -> 84f
            restingBpm in 42..47 || restingBpm in 79..88 -> 74f
            else -> 64f
        }
    } else 84f

    val weighted = (sleepScore * 0.52f + activityScore * 0.28f + hrScore * 0.20f)
        .roundToInt().coerceIn(38, 99)
    val baseline = 82
    val delta = (weighted - baseline).coerceIn(-12, 12)

    val (headline, body) = when {
        weighted >= 85 -> "Well rested" to
            "You've been getting an adequate amount of sleep lately. Well done! Sticking to this routine will have a positive impact on both your physical and mental health."
        weighted >= 70 -> "Good balance" to
            "Your recovery and activity are in a solid rhythm today. Keep steady hydration and take brief movement breaks to sustain your energy."
        weighted >= 55 -> "Moderate energy" to
            "Your body could use a lighter pace today. Prioritize an earlier wind-down tonight so you wake up more refreshed tomorrow."
        else -> "Take it easy" to
            "Your recent rest looks lower than usual. Focus on essential tasks and schedule some quiet recovery time today."
    }

    val sleepText = if (hasSleep) "${"%.1f".format(sleepHours)} hrs recorded" else "No recent record"
    val actText = when {
        hasSteps && activeMinutes != null && activeMinutes > 0 -> "%,d steps · %d mins".format(steps, activeMinutes)
        hasSteps -> "%,d steps today".format(steps)
        else -> "No recent record"
    }
    val hrText = if (hasHr) "$restingBpm bpm resting" else "No recent record"

    return EnergyScoreSummary(
        score = weighted,
        delta = delta,
        headline = headline,
        body = body,
        sleepFactor = sleepText,
        activityFactor = actText,
        heartFactor = hrText,
        hasRealData = true
    )
}

// Follow the polar curve with cubic Béziers, matching the tangent at every join.
private fun energyOutline(center: Offset, radius: Float): Path = Path().apply {
    val lobes = 8
    val amplitude = .088f
    val segments = lobes * 8
    val step = (2 * PI / segments).toFloat()
    var previousControl = Offset.Zero
    for (i in 0..segments) {
        val angle = if (i == segments) 0f else i * step
        val direction = Offset(cos(angle), sin(angle))
        val r = radius * (1f + amplitude * cos(lobes * angle))
        val slope = -radius * amplitude * lobes * sin(lobes * angle)
        val point = center + direction * r
        val tangent = (direction * slope + Offset(-direction.y, direction.x) * r) * (step / 3f)
        if (i == 0) moveTo(point.x, point.y) else {
            val control = point - tangent
            cubicTo(previousControl.x, previousControl.y, control.x, control.y, point.x, point.y)
        }
        previousControl = point + tangent
    }
    close()
}

/**
 * Samsung Health Energy Score 8-lobed scalloped smiling cloud-blob mascot (00:20, 00:23, 00:57).
 */
@Composable
internal fun SamsungEnergyBlobMascot(
    score: Int,
    modifier: Modifier = Modifier.size(62.dp)
) {
    val motion = LocalBriefMotion.current
    val clock = if (motion) rememberInfiniteTransition(label = "energyBlob") else null
    val bob by if (clock != null) {
        clock.animateFloat(
            initialValue = -1.6f,
            targetValue = 1.6f,
            animationSpec = infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "blobBob"
        )
    } else remember { mutableFloatStateOf(0f) }

    val blinkCycle = if (clock != null) {
        clock.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing)),
            label = "blink"
        )
    } else remember { mutableFloatStateOf(0f) }
    val blinking by remember(blinkCycle) { derivedStateOf { blinkCycle.value in 0.92f..0.97f } }

    val (topColor, bottomColor) = when {
        score >= 80 -> Color(0xFF72C6FF) to Color(0xFF47A3F6)
        score >= 65 -> Color(0xFF66DFBC) to Color(0xFF39BA96)
        score >= 50 -> Color(0xFFFFCF6E) to Color(0xFFF3A73C)
        else -> Color(0xFFA7ACFA) to Color(0xFF7E84EA)
    }

    Spacer(modifier.graphicsLayer { translationY = bob.dp.toPx() }.drawWithCache {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val baseR = size.minDimension * .43f
        val path = energyOutline(Offset(cx, cy), baseR)
        val shadowCenter = Offset(cx, cy + baseR * .16f)
        val shadow = Brush.radialGradient(
            listOf(bottomColor.copy(alpha = .25f), Color.Transparent), shadowCenter, baseR * 1.18f
        )
        val fill = Brush.radialGradient(
            colors = listOf(Color.White.copy(alpha = .35f), topColor, bottomColor),
            center = Offset(cx - baseR * .24f, cy - baseR * .28f),
            radius = baseR * 1.55f
        )
        val faceColor = Color(0xFF1A293B)
        val eyeOffsetX = baseR * .24f
        val eyeY = cy - baseR * .03f
        val eyeR = baseR * .072f
        val smile = Stroke(width = 2.1.dp.toPx(), cap = StrokeCap.Round)
        // Cute mouth curve
        val mouthPath = Path().apply {
            val mw = baseR * 0.22f
            val my = cy + baseR * 0.14f
            if (score >= 65) {
                moveTo(cx - mw, my)
                quadraticTo(cx, my + baseR * 0.19f, cx + mw, my)
            } else {
                moveTo(cx - mw * 0.8f, my + baseR * 0.06f)
                quadraticTo(cx, my + baseR * 0.04f, cx + mw * 0.8f, my + baseR * 0.06f)
            }
        }
        onDrawBehind {
            if (size.isEmpty()) return@onDrawBehind
            drawCircle(shadow, baseR * 1.18f, shadowCenter)
            drawPath(path, fill)
            val closed = blinking
            repeat(2) { eye ->
                val x = if (eye == 0) cx - eyeOffsetX else cx + eyeOffsetX
                if (closed) {
                    drawLine(faceColor, Offset(x - eyeR, eyeY), Offset(x + eyeR, eyeY),
                        strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                } else {
                    drawCircle(faceColor, eyeR, Offset(x, eyeY))
                    drawCircle(Color.White.copy(alpha = .85f), eyeR * .32f,
                        Offset(x - eyeR * .25f, eyeY - eyeR * .25f))
                }
            }
            drawPath(mouthPath, faceColor, style = smile)
        }
    })
}

@Composable
internal fun SamsungEnergyScoreCard(
    energy: EnergyScoreSummary,
    palette: SamsungBriefPalette,
    onOpenVitals: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showBreakdown by remember { mutableStateOf(false) }

    Column(modifier.fillMaxWidth()) {
        SamsungNarrativeCaption(
            prefix = "Here's your ",
            highlight = "energy score",
            suffix = " for today.",
            palette = palette,
            shimmerKey = "energy_${energy.score}"
        )
        SamsungBriefCard(palette = palette, onClick = onOpenVitals) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "${energy.score}",
                                fontSize = 38.sp,
                                lineHeight = 42.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.ink,
                                letterSpacing = (-1).sp
                            )
                            if (energy.delta != 0) {
                                Spacer(Modifier.width(8.dp))
                                val up = energy.delta > 0
                                Text(
                                    text = "${if (up) "▲" else "▼"} ${kotlin.math.abs(energy.delta)}",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (up) Color(0xFF28A745) else Color(0xFFE05D44)
                                )
                            }
                        }
                        Text(
                            text = "Energy score",
                            fontSize = 13.sp,
                            color = palette.inkMuted
                        )
                    }
                    SamsungEnergyBlobMascot(
                        score = energy.score,
                        modifier = Modifier.size(64.dp)
                    )
                }

                HorizontalDivider(
                    Modifier.padding(vertical = 14.dp),
                    thickness = 0.75.dp,
                    color = palette.ink.copy(alpha = 0.08f)
                )

                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = energy.headline,
                        fontSize = 16.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.ink,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { showBreakdown = !showBreakdown },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Info,
                            contentDescription = "Energy score details",
                            tint = palette.inkMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))

                Text(
                    text = energy.body,
                    fontSize = 13.5.sp,
                    lineHeight = 19.5.sp,
                    color = palette.inkMuted
                )

                AnimatedVisibility(showBreakdown) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.ink.copy(alpha = 0.045f))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text("Score factors", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = palette.ink)
                        Text("Sleep: ${energy.sleepFactor}", fontSize = 12.sp, color = palette.inkMuted)
                        Text("Activity: ${energy.activityFactor}", fontSize = 12.sp, color = palette.inkMuted)
                        Text("Heart rate: ${energy.heartFactor}", fontSize = 12.sp, color = palette.inkMuted)
                    }
                }
            }
        }
    }
}

// ═════════════════════════════════════════════════════════════════════════════
// 2. ICONIC SAMSUNG BLUE WEATHER BRIEF CARD (00:20 - 00:23)
// ═════════════════════════════════════════════════════════════════════════════

internal fun buildSamsungWeatherSummaryLine(w: WeatherData, advice: String): String {
    if (w.forecast.isEmpty()) return ""
    val range = if (w.high != null && w.low != null) {
        "Highs ${w.high}°C and lows ${w.low}°C."
    } else ""
    val activityHint = advice.ifBlank {
        when {
            w.rainChance >= 55 -> "Keep an umbrella handy today."
            w.temperature in 16.0..27.0 && w.rainChance < 30 -> "Good weather for getting outdoors."
            w.temperature > 32.0 -> "Stay hydrated and take shade during peak heat."
            w.temperature < 14.0 -> "Bring a light jacket before heading out."
            else -> "Comfortable conditions for your plans today."
        }
    }
    return listOf("${w.condition}.", range, activityHint)
        .filter { it.isNotBlank() }
        .joinToString(" ")
}

@Composable
internal fun SamsungWeatherBriefCard(
    weather: WeatherData,
    weatherAdvice: String,
    palette: SamsungBriefPalette,
    edition: Edition,
    onOpenWeather: () -> Unit,
    onChooseLocation: () -> Unit,
    modifier: Modifier = Modifier
) {
    val summaryText = remember(weather, weatherAdvice) {
        buildSamsungWeatherSummaryLine(weather, weatherAdvice)
    }
    val conditionLower = weather.condition.lowercase()
    val cardGradient = when {
        edition == Edition.Night -> listOf(Color(0xFF3E5396), Color(0xFF283A73))
        "storm" in conditionLower || "thunder" in conditionLower -> listOf(Color(0xFF4B6687), Color(0xFF364B66))
        "rain" in conditionLower || "drizzle" in conditionLower -> listOf(Color(0xFF5683B5), Color(0xFF3F6B9B))
        "cloud" in conditionLower || "overcast" in conditionLower -> listOf(Color(0xFF5D9AE0), Color(0xFF4983CB))
        else -> listOf(Color(0xFF63AEF6), Color(0xFF4A92E6))
    }

    Column(modifier.fillMaxWidth()) {
        if (summaryText.isNotBlank()) {
            Text(
                text = summaryText,
                color = palette.inkSecondary,
                fontSize = 15.5.sp,
                lineHeight = 22.sp,
                modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 14.dp)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Brush.linearGradient(cardGradient))
                .clickable(onClick = onOpenWeather)
                .padding(horizontal = 20.dp, vertical = 18.dp)
        ) {
            Column {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    WeatherAnimIcon(weather.condition, Modifier.size(46.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "${weather.temperature.roundToInt()}°",
                            color = Color.White,
                            fontSize = 32.sp,
                            lineHeight = 36.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(onClick = onChooseLocation)
                                .padding(horizontal = 2.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                Icons.Rounded.LocationOn,
                                contentDescription = "Change city",
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(Modifier.width(2.dp))
                            Text(
                                text = weather.cityName.substringBefore(','),
                                color = Color.White.copy(alpha = 0.90f),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = weather.condition,
                            color = Color.White,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.End
                        )
                        if (weather.high != null && weather.low != null) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "↑${weather.high}° / ↓${weather.low}°",
                                color = Color.White.copy(alpha = 0.88f),
                                fontSize = 12.5.sp
                            )
                        }
                    }
                }

                HorizontalDivider(
                    Modifier.padding(vertical = 14.dp),
                    thickness = 0.6.dp,
                    color = Color.White.copy(alpha = 0.24f)
                )

                // Insight 1: Today's temperature (matches 00:20)
                val tempDetail = when {
                    weather.rainChance >= 50 -> "Rain chance is ${weather.rainChance}% · Feels like ${weather.feelsLike.roundToInt()}°"
                    weather.feelsLike.roundToInt() > weather.temperature.roundToInt() + 1 ->
                        "Feels warmer at ${weather.feelsLike.roundToInt()}° with ${weather.humidity}% humidity"
                    weather.feelsLike.roundToInt() < weather.temperature.roundToInt() - 1 ->
                        "Feels cooler at ${weather.feelsLike.roundToInt()}° with a light breeze"
                    else -> "Feels like ${weather.feelsLike.roundToInt()}° · UV index ${weather.uvIndex}"
                }
                Text(
                    text = "Today's temperature",
                    color = Color.White.copy(alpha = 0.78f),
                    fontSize = 11.5.sp
                )
                Text(
                    text = tempDetail,
                    color = Color.White,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 18.sp
                )

                Spacer(Modifier.height(10.dp))

                // Insight 2: Sunset / Sunrise (matches 00:20 "Don't miss the sunset / The sun will set at 5:28 PM")
                val sunLabel = if (weather.nextSunEvent.startsWith("Sunrise", ignoreCase = true)) {
                    "Tomorrow's sunrise"
                } else {
                    "Don't miss the sunset"
                }
                val sunBody = when {
                    weather.nextSunEvent.startsWith("Sunset at ", ignoreCase = true) ->
                        "The sun will set at ${weather.nextSunEvent.removePrefix("Sunset at ")}"
                    weather.nextSunEvent.startsWith("Sunrise at ", ignoreCase = true) ->
                        "The sun will rise at ${weather.nextSunEvent.removePrefix("Sunrise at ")}"
                    weather.sunset.isNotBlank() -> "The sun will set at ${weather.sunset}"
                    else -> "Tap to view full hourly forecast"
                }
                Text(
                    text = sunLabel,
                    color = Color.White.copy(alpha = 0.78f),
                    fontSize = 11.5.sp
                )
                Text(
                    text = sunBody,
                    color = Color.White,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 18.sp
                )
            }
        }
    }
}

// ═════════════════════════════════════════════════════════════════════════════
// 3. SAMSUNG EVENTS SCHEDULE CARD (00:23)
// ═════════════════════════════════════════════════════════════════════════════

@Composable
internal fun SamsungEventsScheduleCard(
    agenda: Agenda,
    palette: SamsungBriefPalette,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val items = agenda.events
    val barColors = listOf(Color(0xFFFF7A3D), Color(0xFF3E95F5), Color(0xFF8C6EF0), Color(0xFF2DC36F))
    val dayNumber = agenda.date.dayOfMonth

    Column(modifier.fillMaxWidth()) {
        when {
            !agenda.granted -> {
                SamsungNarrativeCaption("See your ", "events schedule", " for the day.", palette, "cal_connect")
                SamsungBriefCard(palette = palette, onClick = agenda.connect) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MiniCalendarBadge(dayNumber, palette.accent)
                        Text(
                            text = if (agenda.denied) "Allow calendar access in Settings" else "Connect calendar to see today's schedule",
                            color = palette.ink,
                            fontSize = 14.5.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
            agenda.failed -> {
                SamsungNarrativeCaption("See your ", "events schedule", " for the day.", palette, "cal_err")
                SamsungBriefCard(palette = palette, onClick = agenda.retry) {
                    Text(
                        "Calendar unavailable. Tap to retry.",
                        color = palette.ink,
                        fontSize = 14.5.sp,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
            items == null -> {
                SamsungNarrativeCaption("Checking your ", "events schedule", "…", palette, "cal_load")
            }
            items.isEmpty() -> {
                SamsungNarrativeCaption("Your ", "events schedule", " is clear for today.", palette, "cal_empty")
                SamsungBriefCard(palette = palette) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(Modifier.size(3.5.dp, 20.dp).background(palette.accent.copy(alpha = 0.5f), CircleShape))
                        Text(
                            "No scheduled events today",
                            color = palette.inkMuted,
                            fontSize = 14.5.sp,
                            modifier = Modifier.weight(1f)
                        )
                        MiniCalendarBadge(dayNumber, palette.accent)
                    }
                }
            }
            else -> {
                SamsungNarrativeCaption("See your ", "events schedule", " for the day.", palette, "cal_${items.size}")
                SamsungBriefCard(palette = palette) {
                    val shown = if (compact) items.take(2) else items.take(6)
                    shown.forEachIndexed { idx, event ->
                        if (idx > 0) {
                            HorizontalDivider(
                                Modifier.padding(horizontal = 18.dp),
                                thickness = 0.6.dp,
                                color = palette.ink.copy(alpha = 0.08f)
                            )
                        }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { context.openCalendarEvent(event) }
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier
                                    .size(width = 3.5.dp, height = 20.dp)
                                    .background(barColors[idx % barColors.size], CircleShape)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = event.time ?: "All day",
                                color = palette.ink,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = event.title,
                                color = palette.ink,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(10.dp))
                            if (idx == 0) MiniCalendarBadge(dayNumber, barColors[0])
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniCalendarBadge(day: Int, accent: Color) {
    Column(
        modifier = Modifier
            .size(26.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(Color.White)
            .then(Modifier.background(accent.copy(alpha = 0.08f))),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(7.dp)
                .background(accent)
        )
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = day.toString(),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1E2430),
                lineHeight = 11.sp
            )
        }
    }
}

// ═════════════════════════════════════════════════════════════════════════════
// 4. DRIVING ROUTINE SUGGESTION CARD + ONE UI SAVE SHEET + DARK TOAST (02:16-02:36)
// ═════════════════════════════════════════════════════════════════════════════

@Composable
internal fun SamsungDrivingRoutineCard(
    saved: Boolean,
    palette: SamsungBriefPalette,
    onTryIt: () -> Unit,
    onOpenDetails: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    SamsungBriefCard(palette = palette, modifier = modifier) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(38.dp)
                        .background(Color(0xFFF39C3D), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.DirectionsCar, null, tint = Color.White, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = "When you're driving",
                    color = palette.ink,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(Modifier.height(10.dp))

            Text(
                text = "You often use these features while driving. You can make them run automatically when you get in your car.",
                color = palette.inkMuted,
                fontSize = 13.5.sp,
                lineHeight = 19.sp
            )

            HorizontalDivider(
                Modifier.padding(vertical = 14.dp),
                thickness = 0.75.dp,
                color = palette.ink.copy(alpha = 0.08f)
            )

            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        try {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0")))
                        } catch (_: ActivityNotFoundException) {
                            Toast.makeText(context, "No maps app installed", Toast.LENGTH_SHORT).show()
                        }
                    }
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Apps, null, tint = palette.ink, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(14.dp))
                Text("Open Maps", color = palette.ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }

            Spacer(Modifier.height(6.dp))

            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MUSIC)
                        try {
                            context.startActivity(intent)
                        } catch (_: ActivityNotFoundException) {
                            Toast.makeText(context, "No media app installed", Toast.LENGTH_SHORT).show()
                        }
                    }
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.PlayArrow, null, tint = palette.ink, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(12.dp))
                Text("Play media", color = palette.ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }

            Spacer(Modifier.height(16.dp))

            val pillBg = if (palette.isDark) Color.White.copy(alpha = 0.12f) else Color(0xFFF0F2F5)
            Surface(
                onClick = if (saved) onOpenDetails else onTryIt,
                shape = CircleShape,
                color = pillBg,
                modifier = Modifier.fillMaxWidth().height(44.dp)
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = if (saved) "Driving routine saved · Details" else "Try it",
                        color = palette.ink,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

/**
 * Exact Samsung One UI 7 floating bottom dialog ("Save Driving routine?" at 02:32).
 */
@Composable
internal fun SaveDrivingRoutineDialog(
    palette: SamsungBriefPalette,
    onDismiss: () -> Unit,
    onSave: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = if (palette.isDark) Color(0xFF1F2330) else Color(0xFFFCFCFE),
                contentColor = palette.ink,
                shadowElevation = 12.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = false) {}
            ) {
                Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 14.dp)) {
                    Text(
                        text = "Save Driving routine?",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.ink
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "This routine will start when you get in your car.",
                        fontSize = 14.sp,
                        color = palette.inkMuted
                    )

                    Spacer(Modifier.height(22.dp))

                    // Exact visual flow: [Car] -> [Apps/Maps] [Play]
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier
                                .size(48.dp)
                                .background(Color(0xFFF39C3D), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.DirectionsCar, null, tint = Color.White, modifier = Modifier.size(26.dp))
                        }
                        Spacer(Modifier.width(18.dp))
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowForward,
                            null,
                            tint = palette.inkMuted,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(18.dp))
                        Box(
                            Modifier
                                .size(44.dp)
                                .background(palette.ink.copy(alpha = 0.08f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Apps, null, tint = palette.ink, modifier = Modifier.size(22.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                        Box(
                            Modifier
                                .size(44.dp)
                                .background(palette.ink.copy(alpha = 0.08f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null, tint = palette.ink, modifier = Modifier.size(24.dp))
                        }
                    }

                    Spacer(Modifier.height(22.dp))

                    Text(
                        text = "You can find saved routines in Settings > Routines & commute.",
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = palette.inkMuted
                    )

                    Spacer(Modifier.height(18.dp))

                    Row(
                        Modifier.fillMaxWidth().height(46.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .clickable(onClick = onDismiss),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Cancel", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = palette.ink)
                        }
                        Box(
                            Modifier
                                .width(1.dp)
                                .height(20.dp)
                                .background(palette.ink.copy(alpha = 0.14f))
                        )
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .clickable(onClick = onSave),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Save", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = palette.ink)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Exact One UI 7 dark floating pill toast ("Driving routine saved.  [Details]", 02:36).
 */
@Composable
internal fun SamsungSavedToast(
    message: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = CircleShape,
        color = Color(0xFF32353D),
        shadowElevation = 6.dp,
        modifier = modifier
    ) {
        Row(
            Modifier.padding(start = 20.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = message,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Normal
            )
            Surface(
                onClick = onAction,
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.16f)
            ) {
                Text(
                    text = actionLabel,
                    color = Color.White,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }
    }
}

// ═════════════════════════════════════════════════════════════════════════════
// 5. COUPON EXPIRATION CARD (02:52)
// ═════════════════════════════════════════════════════════════════════════════

@Composable
internal fun SamsungCouponBriefCard(
    coupon: BriefCoupon,
    today: LocalDate,
    palette: SamsungBriefPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val days = coupon.daysUntil(today)
    val timingPhrase = when {
        days < 0 -> "expired recently."
        days == 0L -> "today."
        days == 1L -> "tomorrow."
        else -> "in $days days."
    }

    Column(modifier.fillMaxWidth()) {
        SamsungNarrativeCaption(
            prefix = "This ",
            highlight = "coupon expires",
            suffix = " $timingPhrase\nDon't forget to use it.",
            palette = palette,
            shimmerKey = "coupon_${coupon.id}"
        )
        SamsungBriefCard(palette = palette, onClick = onClick) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = coupon.merchant,
                        color = palette.inkMuted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = coupon.title,
                        color = palette.ink,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Expires ${coupon.formattedExpiry()}",
                        color = palette.inkMuted,
                        fontSize = 12.sp
                    )
                }
                Spacer(Modifier.width(14.dp))
                CouponThumbnailArt(Modifier.size(66.dp).clip(RoundedCornerShape(16.dp)))
            }
        }
    }
}

@Composable
private fun CouponThumbnailArt(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        drawRect(Brush.linearGradient(listOf(Color(0xFF9C7852), Color(0xFF6B4C30))))
        drawCircle(Color(0x381E1208), w * 0.40f, Offset(w * 0.54f, h * 0.55f))
        drawCircle(Color(0xFFF6EFE6), w * 0.38f, Offset(w * 0.50f, h * 0.50f))
        drawCircle(
            Brush.radialGradient(listOf(Color(0xFFD59B5D), Color(0xFF9A612E)), Offset(w * 0.5f, h * 0.5f), w * 0.29f),
            w * 0.29f,
            Offset(w * 0.50f, h * 0.50f)
        )
        val cx = w * 0.50f
        val cy = h * 0.50f
        val s = w * 0.14f
        val foam = Path().apply {
            moveTo(cx, cy + s * 0.9f)
            cubicTo(cx - s * 1.4f, cy, cx - s * 1.1f, cy - s * 1.0f, cx, cy - s * 0.32f)
            cubicTo(cx + s * 1.1f, cy - s * 1.0f, cx + s * 1.4f, cy, cx, cy + s * 0.9f)
            close()
        }
        drawPath(foam, Color(0xFFFFF8EE))
    }
}

@Composable
internal fun CouponManagerDialog(
    coupons: List<BriefCoupon>,
    today: LocalDate,
    onDismiss: () -> Unit,
    onSave: (List<BriefCoupon>) -> Unit
) {
    var merchant by remember { mutableStateOf("") }
    var offer by remember { mutableStateOf("") }
    var days by remember { mutableStateOf("3") }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = { Text("Coupons & offers", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                coupons.filterNot { it.used }.forEach { item ->
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(item.title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text("${item.merchant} · Expires ${item.formattedExpiry()}", fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = {
                            onSave(coupons.map { if (it.id == item.id) it.copy(used = true) else it })
                        }) { Text("Used") }
                    }
                }
                HorizontalDivider()
                Text("Add a coupon reminder", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = merchant,
                    onValueChange = { merchant = it.take(40) },
                    label = { Text("Store or cafe") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = offer,
                    onValueChange = { offer = it.take(60) },
                    label = { Text("Offer title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = days,
                    onValueChange = { days = it.filter(Char::isDigit).take(3) },
                    label = { Text("Expires in (days)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (offer.isNotBlank()) {
                    val d = (days.toLongOrNull() ?: 3L).coerceIn(0L, 365L)
                    val added = BriefCoupon(
                        id = "c_${System.currentTimeMillis()}",
                        merchant = merchant.trim().ifBlank { "Wallet offer" },
                        title = offer.trim(),
                        expiresOn = today.plusDays(d),
                        used = false
                    )
                    onSave(coupons.filterNot { it.used } + added)
                }
                onDismiss()
            }) { Text(if (offer.isNotBlank()) "Add" else "Done") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

// ═════════════════════════════════════════════════════════════════════════════
// 6. SAMSUNG DAILY ACTIVITY HEART TARGET CARD (03:18 - 03:20)
// ═════════════════════════════════════════════════════════════════════════════

internal const val SAMSUNG_STEPS_GOAL = 6000
internal const val SAMSUNG_MINS_GOAL = 90
internal const val SAMSUNG_CAL_GOAL = 500

private data class ActivityRing(val active: Color, val track: Color)

private val stepsRing = ActivityRing(Color(0xFF79C500), Color(0xFFC8EBB0))
private val minutesRing = ActivityRing(Color(0xFF17BFE8), Color(0xFFAFE6FA))
private val caloriesRing = ActivityRing(Color(0xFFBC62FF), Color(0xFFE4C5F8))
private val activityRings = listOf(stepsRing, minutesRing, caloriesRing)

internal fun reachedActivityTargets(activity: DailyActivity): Int {
    var count = 0
    if ((activity.steps ?: 0) >= SAMSUNG_STEPS_GOAL) count++
    if ((activity.minutes ?: 0) >= SAMSUNG_MINS_GOAL) count++
    if ((activity.calories ?: 0) >= SAMSUNG_CAL_GOAL) count++
    return count
}

@Composable
internal fun SamsungDailyActivityCard(
    activity: DailyActivity,
    palette: SamsungBriefPalette,
    entrance: BriefEntrance,
    modifier: Modifier = Modifier,
    onOpenVitals: () -> Unit
) {
    val reached = reachedActivityTargets(activity)
    val syncStamp = remember {
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())
    }

    val (prefix, suffix) = when (reached) {
        3 -> "Awesome! You reached all 3 of your " to " today!"
        1, 2 -> "Nice! You reached $reached of your " to " today. Can you reach all 3 tomorrow?"
        else -> "Check your " to " to see your progress today."
    }

    Column(modifier.fillMaxWidth()) {
        SamsungNarrativeCaption(
            prefix = prefix,
            highlight = "daily activity targets",
            suffix = suffix,
            palette = palette,
            shimmerKey = "act_${activity.steps}_${reached}"
        )

        SamsungBriefCard(palette = palette, onClick = onOpenVitals) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SamsungActivityMetricRow(
                        badgeColor = stepsRing.active,
                        icon = Icons.AutoMirrored.Rounded.DirectionsWalk,
                        value = activity.steps?.let { "%,d".format(it) } ?: "0",
                        goal = "/%,d".format(SAMSUNG_STEPS_GOAL),
                        palette = palette
                    )
                    SamsungActivityMetricRow(
                        badgeColor = minutesRing.active,
                        icon = Icons.Rounded.Timer,
                        value = activity.minutes?.toString() ?: "0",
                        goal = "/$SAMSUNG_MINS_GOAL mins",
                        palette = palette
                    )
                    SamsungActivityMetricRow(
                        badgeColor = caloriesRing.active,
                        icon = Icons.Rounded.LocalFireDepartment,
                        value = activity.calories?.toString() ?: "0",
                        goal = "/$SAMSUNG_CAL_GOAL Cal",
                        palette = palette
                    )
                }

                Spacer(Modifier.width(12.dp))

                SamsungTripleHeartRings(
                    activity = activity,
                    entrance = entrance,
                    modifier = Modifier.size(96.dp)
                )
            }
        }

        Text(
            text = "Last synced: $syncStamp",
            color = palette.inkMuted.copy(alpha = 0.85f),
            fontSize = 11.sp,
            modifier = Modifier
                .align(Alignment.End)
                .padding(top = 6.dp, end = 6.dp)
        )
    }
}

@Composable
private fun SamsungActivityMetricRow(
    badgeColor: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    value: String,
    goal: String,
    palette: SamsungBriefPalette
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(26.dp)
                .background(badgeColor, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(15.dp))
        }
        Spacer(Modifier.width(10.dp))
        Row {
            Text(
                text = value,
                color = palette.ink,
                fontSize = 17.5.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.alignByBaseline()
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = goal,
                color = palette.inkMuted,
                fontSize = 12.5.sp,
                modifier = Modifier.alignByBaseline()
            )
        }
    }
}

// In a 330-unit square, keep the lobe centers fixed as each track moves inward.
// The smaller arcs meet at a deeper notch, with progress starting at that join.
private fun activityHeart(inset: Float): Path {
    val radius = 114f - inset
    val sweep = 90f + Math.toDegrees(kotlin.math.asin(39.0 / radius)).toFloat()
    val right = 318f - inset
    val left = 330f - right
    val tip = 72f - inset
    val dx = tip * 0.56f
    val y = 229f + tip * 0.83f
    val handle = 57f - inset * 0.34f
    fun lobe(x: Float) = androidx.compose.ui.geometry.Rect(Offset(x, 141f), radius)

    return Path().apply {
        arcTo(lobe(204f), -sweep, sweep, true)
        cubicTo(right, 141f + handle, 165f + dx + handle, y - handle * 0.675f, 165f + dx, y)
        cubicTo(165f + dx * 0.39f, 229f + tip * 1.057f,
            165f - dx * 0.39f, 229f + tip * 1.057f, 165f - dx, y)
        cubicTo(165f - dx - handle, y - handle * 0.675f, left, 141f + handle, left, 141f)
        arcTo(lobe(126f), 180f, sweep, false)
        close()
    }
}

@Composable
internal fun SamsungTripleHeartRings(
    activity: DailyActivity,
    entrance: BriefEntrance,
    modifier: Modifier = Modifier
) {
    val motion = LocalBriefMotion.current
    val reveal = remember { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(motion) {
        if (motion) reveal.animateTo(1f,tween(BriefControls.duration(680))) else reveal.snapTo(1f)
    }
    val targets = listOf(
        ((activity.steps ?: 0) / SAMSUNG_STEPS_GOAL.toFloat()).coerceIn(0f, 1f),
        ((activity.minutes ?: 0) / SAMSUNG_MINS_GOAL.toFloat()).coerceIn(0f, 1f),
        ((activity.calories ?: 0) / SAMSUNG_CAL_GOAL.toFloat()).coerceIn(0f, 1f)
    )
    val animated = targets.mapIndexed { idx, target ->
        animateFloatAsState(
            targetValue = target,
            animationSpec = if (motion) tween(720 + idx * 120, easing = FastOutSlowInEasing) else snap(),
            label = "heartRing$idx"
        )
    }
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    Spacer(modifier.drawWithCache {
        val unit = size.minDimension / 330f
        val stroke = Stroke(width = 22f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val tracks = List(activityRings.size) { ring ->
            activityHeart(ring * 27.5f).apply {
                transform(Matrix().apply { scale(unit, unit) })
            }
        }
        val measures = tracks.map { path -> PathMeasure().apply { setPath(path, true) } }
        val segments = List(tracks.size) { Path() }
        onDrawBehind {
            val progress = minOf(entrance.ringProgress(),reveal.value)
            activityRings.forEachIndexed { ring, colors ->
                val track = if (dark) colors.active.copy(alpha = .28f) else colors.track
                drawPath(tracks[ring], track, style = stroke)
                val p = (animated[ring].value * progress).coerceIn(0f, 1f)
                val measure = measures[ring]
                val segment = segments[ring]
                segment.rewind()
                if (measure.getSegment(0f, measure.length * p, segment)) {
                    drawPath(segment, colors.active, style = stroke)
                }
            }
        }
    })
}
