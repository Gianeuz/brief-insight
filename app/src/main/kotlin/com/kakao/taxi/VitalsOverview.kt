// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import kotlin.math.roundToLong

internal fun vitalDuration(minutes: Long) = when {
    minutes < 60 -> "${minutes}m"
    minutes % 60 == 0L -> "${minutes / 60}h"
    else -> "${minutes / 60}h ${minutes % 60}m"
}

private data class Vital(
    val label: String, val value: String?, val goal: String,
    @get:androidx.annotation.DrawableRes val icon: Int, val color: Color, val progress: Float,
    val action: (() -> Unit)? = null, val napProgress: Float? = null
)

@Composable
internal fun VitalsOverview(
    activity: DailyActivity, screen: Long?, night: Float, nap: Float,
    nightGoal: Float, napGoal: Float, sleeping: Boolean,
    editSleep: () -> Unit, enableSteps: () -> Unit, enableUsage: (() -> Unit)?
) {
    val colors = MaterialTheme.colorScheme
    val steps = activity.steps
    val remaining = steps?.let { (8000 - it).coerceAtLeast(0) }
    val sleepTime = if (night > 0f) night else nap
    val sleepGoal = if (night <= 0f && nap > 0f) napGoal else nightGoal
    val items = listOf(
        Vital("Steps", steps?.let { "%,d".format(it) }, "8,000 goal",
            R.drawable.ic_brief_steps, Color(0xff20ad7b), (steps ?: 0) / 8000f,
            if (steps == null) enableSteps else null),
        Vital("Screen time", screen?.let(::vitalDuration) ?: if (enableUsage == null) "…" else null, "2h limit", R.drawable.ic_brief_screen,
            if ((screen ?: 0) > 120) Color(0xffef685f) else Color(0xff4087ec),
            (screen ?: 0) / 120f, if (screen == null) enableUsage else null),
        Vital(when {
            sleeping -> "Sleeping"
            night <= 0 && nap > 0 -> "Nap"
            else -> "Sleep"
        }, sleepTime.takeIf { it > 0 }?.let { vitalDuration((it * 60).roundToLong()) },
            "${vitalDuration((sleepGoal * 60).roundToLong())} goal", R.drawable.ic_brief_sleep,
            Color(0xff9370ee), sleepTime / sleepGoal.coerceAtLeast(.1f),
            napProgress = if (night > 0 && nap > 0) nap / napGoal.coerceAtLeast(.1f) else null)
    )
    BriefCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp).padding(top = 6.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Daily activity", Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                TextButton(editSleep, contentPadding = PaddingValues(horizontal = 4.dp)) {
                    Icon(Icons.Default.Edit, null, Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Sleep goal", fontSize = 13.sp)
                }
            }
            MetricGroup(items, rings = true)
            if (night > 0 && nap > 0) Text("Nap · ${vitalDuration((nap * 60).roundToLong())}",
                style = MaterialTheme.typography.bodySmall)
            if (remaining != null) {
                HorizontalDivider(color = colors.outlineVariant.copy(alpha = .5f))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (remaining == 0) "Goal reached" else "%,d steps left".format(remaining),
                        Modifier.weight(1f), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text("${steps / 80}%", color = colors.onSurfaceVariant, fontSize = 13.sp)
                }
                LinearProgressIndicator(progress = { items.first().progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(50)),
                    color = items.first().color, trackColor = items.first().color.copy(alpha = .15f),
                    gapSize = 0.dp, drawStopIndicator = {})
            }
        }
    }
}

@Composable
internal fun ActivityDetails(activity: DailyActivity) {
    val values = listOf(
        Vital("Active time", activity.minutes?.toString(), "min", R.drawable.ic_brief_active, Color(0xff3283de), 0f),
        Vital("Calories", activity.calories?.toString(), "kcal", R.drawable.ic_brief_calories, Color(0xffeb7442), 0f),
        Vital("Distance", activity.steps?.let { "%.2f".format(it * .00078) }, "km",
            R.drawable.ic_brief_distance, Color(0xff27a786), 0f)
    )
    BriefCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            MetricGroup(values, rings = false)
            if (activity.steps != null) {
                val estimates = buildList {
                    if (activity.exerciseMinutes == null) add("active time")
                    if (activity.activeKcal == null) add("calories")
                    add("distance")
                }
                Text("Estimated from steps · " + estimates.joinToString(", "),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun MetricGroup(items: List<Vital>, rings: Boolean) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stacked = maxWidth < 276.dp * LocalDensity.current.fontScale
        if (stacked) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                items.forEach { item ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        VitalIcon(item, rings, 52.dp)
                        Column(Modifier.weight(1f)) {
                            Text(item.label, fontWeight = FontWeight.Medium)
                            VitalReading(item, rings)
                        }
                    }
                }
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items.forEach { item ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        VitalIcon(item, rings, 72.dp)
                        Text(item.label, fontSize = 13.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
                        VitalReading(item, rings)
                    }
                }
            }
        }
    }
}

@Composable
private fun VitalReading(item: Vital, rings: Boolean) {
    if (item.action != null) {
        TextButton(item.action, contentPadding = PaddingValues(0.dp)) { Text("Enable") }
    } else {
        Text(item.value ?: "—", fontSize = 18.sp, lineHeight = 23.sp, fontWeight = FontWeight.Bold)
        Text(if (rings && item.value == null) "No record" else item.goal,
            fontSize = 12.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun VitalIcon(item: Vital, rings: Boolean, diameter: Dp) {
    val motion = LocalBriefMotion.current
    val progress by animateFloatAsState(item.progress.coerceIn(0f, 1f),
        if (motion) tween(600) else snap(), label = item.label)
    Box(Modifier.size(if (rings) diameter else 28.dp), contentAlignment = Alignment.Center) {
        if (rings) Canvas(Modifier.fillMaxSize()) {
            val width = size.minDimension * .09f
            val radius = (size.minDimension - width) / 2
            drawCircle(item.color.copy(alpha = .15f), radius, style = Stroke(width))
            if (progress > 0f) drawArc(item.color, -90f, 360f * progress, false,
                topLeft = androidx.compose.ui.geometry.Offset(width / 2, width / 2),
                size = androidx.compose.ui.geometry.Size(radius * 2, radius * 2),
                style = Stroke(width, cap = StrokeCap.Round))
            item.napProgress?.let {
                val inset = width * 1.8f
                drawArc(Color(0xffecad41), -90f, it.coerceIn(0f, 1f) * 360f, false,
                    topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                    size = androidx.compose.ui.geometry.Size(size.width - 2 * inset, size.height - 2 * inset),
                    style = Stroke(width * .6f, cap = StrokeCap.Round))
            }
        }
        Icon(painterResource(item.icon), null, Modifier.size(if (rings) diameter * .4f else 24.dp), tint = item.color)
    }
}

internal data class HealthMetric(
    @get:androidx.annotation.DrawableRes val icon: Int,
    val label: String,
    val color: Color,
    val value: String?
)

@Composable
internal fun HealthMetricGrid(metrics: List<HealthMetric>) {
    val colors = MaterialTheme.colorScheme
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = when {
            maxWidth / fontScale >= 300.dp -> 3
            maxWidth / fontScale >= 190.dp -> 2
            else -> 1
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            metrics.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { metric ->
                        Column(
                            Modifier.weight(1f).fillMaxHeight()
                                .background(colors.primary.copy(alpha = 0.06f), RoundedCornerShape(14.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(painterResource(metric.icon), null, Modifier.size(22.dp), tint = metric.color)
                            Text(metric.label, fontSize = 12.sp, lineHeight = 16.sp, color = colors.onSurfaceVariant)
                            Text(metric.value ?: "—", fontSize = 14.sp, lineHeight = 18.sp,
                                fontWeight = FontWeight.Bold, color = colors.onSurface)
                        }
                    }
                }
            }
        }
    }
}
