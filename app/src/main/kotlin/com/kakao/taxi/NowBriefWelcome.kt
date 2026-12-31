// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import android.os.Build
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit

/**
 * Exact recreation of Samsung Now Brief's first-run Welcome screen (00:46 - 00:51):
 * - Pastel sky-blue ambient gradient backdrop
 * - Shimmering gold -> sage-teal -> charcoal animated greeting ("Good morning, [Name]! ☀️")
 * - Subtitle: "Get a personalized briefing that changes throughout the day."
 * - Bottom centered iridescent frosted pill button: "Start Now brief"
 */
@Composable
internal fun NowBriefWelcomeScreen(
    edition: Edition,
    dark: Boolean,
    oled: Boolean,
    onStart: () -> Unit
) {
    val context = LocalContext.current
    val palette = rememberSamsungPalette(
        edition = if (edition == Edition.Night) Edition.Morning else edition,
        dark = dark,
        oled = oled
    )
    val motion = LocalBriefMotion.current
    var preferredName by remember {
        mutableStateOf(context.routinePrefs.getString("preferredName", null).orEmpty().trim())
    }
    var editingName by remember { mutableStateOf(false) }

    val progress = remember(motion) { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(motion) {
        if (motion) {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(durationMillis = 1900, easing = FastOutSlowInEasing))
        } else {
            progress.snapTo(1f)
        }
    }

    val p = progress.value
    // Phase 1 (0..0.45): warm luminous gold/mint sweep -> Phase 2 (0.45..0.82): sage-teal -> crisp charcoal ink
    val titleAlpha = if (!motion) 1f else (p / 0.28f).coerceIn(0f, 1f)
    val sagePhase = if (!motion) 1f else ((p - 0.18f) / 0.32f).coerceIn(0f, 1f)
    val inkPhase = if (!motion) 1f else ((p - 0.50f) / 0.32f).coerceIn(0f, 1f)
    val titleBlur = if (!motion || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) 0.dp
        else ((1f - (p / 0.50f).coerceIn(0f, 1f)) * 5f).dp
    val subAlpha = if (!motion) 1f else ((p - 0.48f) / 0.35f).coerceIn(0f, 1f)
    val btnAlpha = if (!motion) 1f else ((p - 0.62f) / 0.32f).coerceIn(0f, 1f)

    val greetingWord = when (edition) {
        Edition.Morning -> "morning"
        Edition.Midday -> "afternoon"
        Edition.Evening -> "evening"
        Edition.Night -> "evening"
    }

    val goldColor = Color(0xFFFFD666)
    val sageColor = if (dark) Color(0xFF7FD9B8) else Color(0xFF4F7567)
    val tealColor = if (dark) Color(0xFF7BB3FF) else Color(0xFF5D8980)

    val textBrush = remember(sagePhase, inkPhase, dark) {
        if (inkPhase >= 0.99f) {
            SolidColor(palette.ink)
        } else {
            val mid1 = lerp(goldColor, sageColor, sagePhase)
            val mid2 = lerp(Color(0xFFA2E2CE), tealColor, sagePhase)
            val c1 = lerp(mid1, palette.ink, inkPhase)
            val c2 = lerp(mid2, palette.ink, inkPhase)
            Brush.linearGradient(
                colors = listOf(c1, c2, c1),
                start = Offset(0f, 0f),
                end = Offset(520f, 260f)
            )
        }
    }

    val titleStyle = TextStyle(
        brush = textBrush,
        fontSize = 36.sp,
        lineHeight = 44.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.7).sp
    )

    Box(
        Modifier
            .fillMaxSize()
            .samsungBriefBackdrop(palette)
            .systemBarsPadding()
            .displayCutoutPadding()
            .padding(horizontal = 32.dp)
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset(y = (-68).dp)
        ) {
            Column(
                modifier = Modifier
                    .graphicsLayer {
                        alpha = titleAlpha
                        translationY = if (motion) (1f - titleAlpha) * 14.dp.toPx() else 0f
                    }
                    .then(if (titleBlur > 0.2.dp) Modifier.blur(titleBlur) else Modifier)
            ) {
                Text("Good", style = titleStyle)
                if (preferredName.isNotBlank()) {
                    Text("$greetingWord,", style = titleStyle)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "${preferredName.trimEnd('!', '.')}!",
                            style = titleStyle
                        )
                        Spacer(Modifier.width(10.dp))
                        WelcomeSunBadge(
                            isEvening = edition == Edition.Evening || edition == Edition.Night,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("$greetingWord!", style = titleStyle)
                        Spacer(Modifier.width(10.dp))
                        WelcomeSunBadge(
                            isEvening = edition == Edition.Evening || edition == Edition.Night,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            Text(
                text = "Get a personalized briefing that changes throughout the day.",
                color = palette.inkSecondary,
                fontSize = 18.sp,
                lineHeight = 25.sp,
                letterSpacing = (-0.15).sp,
                modifier = Modifier.graphicsLayer {
                    alpha = subAlpha
                    translationY = if (motion) (1f - subAlpha) * 10.dp.toPx() else 0f
                }
            )

            Spacer(Modifier.height(14.dp))

            Text(
                text = if (preferredName.isBlank()) "Personalize with your name" else "Change name ($preferredName)",
                color = palette.accent,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .graphicsLayer { alpha = btnAlpha }
                    .clip(CircleShape)
                    .clickable { editingName = true }
                    .padding(vertical = 6.dp, horizontal = 2.dp)
            )
        }

        // Exact One UI 7 bottom iridescent frosted pill button ("Start Now brief")
        val pillBrush = if (dark) {
            Brush.horizontalGradient(
                listOf(Color(0xFF2B3554), Color(0xFF273B5E), Color(0xFF233F59))
            )
        } else {
            Brush.horizontalGradient(
                listOf(Color(0xFFECE9FF), Color(0xFFF6F9FF), Color(0xFFE4F6FF))
            )
        }
        Surface(
            onClick = {
                NowBriefPrefs.setWelcomeDone(context, true)
                onStart()
            },
            shape = CircleShape,
            color = if (dark) Color(0xFF273554) else Color(0xFFF3F6FF),
            border = BorderStroke(
                1.dp,
                if (dark) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.95f)
            ),
            shadowElevation = 0.dp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 36.dp)
                .graphicsLayer {
                    alpha = btnAlpha
                    translationY = if (motion) (1f - btnAlpha) * 12.dp.toPx() else 0f
                }
        ) {
            Box(
                modifier = Modifier
                    .background(pillBrush, CircleShape)
                    .padding(horizontal = 32.dp, vertical = 15.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Start Now brief",
                    color = palette.ink,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.1).sp
                )
            }
        }
    }

    if (editingName) {
        var draft by remember(preferredName) { mutableStateOf(preferredName) }
        AlertDialog(
            onDismissRequest = { editingName = false },
            shape = RoundedCornerShape(28.dp),
            title = { Text("Your name", fontWeight = FontWeight.SemiBold) },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { if (it.length <= 30) draft = it.filterNot { c -> c.isISOControl() } },
                    singleLine = true,
                    placeholder = { Text("e.g. Christina") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val clean = draft.trim()
                    preferredName = clean
                    context.routinePrefs.edit {
                        if (clean.isBlank()) remove("preferredName") else putString("preferredName", clean)
                    }
                    editingName = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingName = false }) { Text("Cancel") }
            }
        )
    }
}

/** Glowing warm golden sun disc (or lavender crescent at evening) shown beside the welcome greeting. */
@Composable
private fun WelcomeSunBadge(isEvening: Boolean, modifier: Modifier = Modifier) {
    val motion = LocalBriefMotion.current
    val pulse by if (motion) {
        rememberInfiniteTransition(label = "welcomeSun").animateFloat(
            initialValue = 0.94f,
            targetValue = 1.05f,
            animationSpec = infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "sunPulse"
        )
    } else remember { mutableFloatStateOf(1f) }

    Canvas(modifier) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val r = size.minDimension * 0.36f
        if (isEvening) {
            drawCircle(
                Brush.radialGradient(listOf(Color(0x55B29BFF), Color.Transparent), c, r * 1.9f),
                r * 1.9f * pulse,
                c
            )
            val crescent = Path.combine(
                PathOperation.Difference,
                Path().apply { addOval(Rect(c, r)) },
                Path().apply { addOval(Rect(Offset(c.x + r * 0.36f, c.y - r * 0.22f), r * 0.76f)) }
            )
            drawPath(
                crescent,
                Brush.linearGradient(listOf(Color(0xFF9E8CFF), Color(0xFF6B85F5)))
            )
        } else {
            drawCircle(
                Brush.radialGradient(listOf(Color(0x66FFD447), Color.Transparent), c, r * 1.9f),
                r * 1.9f * pulse,
                c
            )
            drawCircle(
                Brush.radialGradient(
                    colors = listOf(Color(0xFFFFEE8A), Color(0xFFFFCB3B), Color(0xFFF6A61F)),
                    center = Offset(c.x - r * 0.2f, c.y - r * 0.2f),
                    radius = r * 1.3f
                ),
                r,
                c
            )
            drawCircle(
                color = Color(0x40D97F00),
                radius = r,
                center = c,
                style = Stroke(width = 1.5f)
            )
        }
    }
}
