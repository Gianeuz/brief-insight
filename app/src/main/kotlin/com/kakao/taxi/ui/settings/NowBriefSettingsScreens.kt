// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi.ui.settings

import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import com.kakao.taxi.*
import com.kakao.taxi.service.BriefOverlay
import com.kakao.taxi.service.NowBriefService
import com.kakao.taxi.ui.theme.BriefSwitch
import com.kakao.taxi.util.isServiceRunning

/**
 * Exact animated Galaxy S25 phone preview header card shown at the top of
 * Samsung's "< Now brief settings" screen (00:56 - 00:58):
 * Cycles smoothly between the blue Weather card and the white Energy score card
 * (with the cute blue cloud blob) plus a popping blue Galaxy AI sparkle!
 */
@Composable
internal fun NowBriefSettingsHeroPreview(dark: Boolean) {
    val motion = LocalBriefMotion.current
    val cycle = if (motion) {
        rememberInfiniteTransition(label = "settingsHero").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(4600, easing = LinearEasing)),
            label = "heroPhase"
        )
    } else remember { mutableFloatStateOf(0.55f) }

    // 0.0..0.42: weather card visible & sliding up; 0.42..0.92: energy score card + popping sparkle
    val cardShift by remember(cycle) {
        derivedStateOf {
            val phase = cycle.value
            when {
                !motion -> 1f
                phase < .30f -> 0f
                phase < .48f -> FastOutSlowInEasing.transform((phase - .30f) / .18f)
                phase < .86f -> 1f
                else -> 1f - FastOutSlowInEasing.transform((phase - .86f) / .14f)
            }
        }
    }
    val sparklePop by remember(cycle) {
        derivedStateOf {
            val phase = cycle.value
            when {
                !motion -> 1f
                phase in 0.50f..0.62f -> FastOutSlowInEasing.transform((phase - .50f) / .12f)
                phase in 0.62f..0.82f -> 1f
                phase in 0.82f..0.90f -> 1f - (phase - .82f) / .08f
                else -> 0f
            }
        }
    }

    val cardBg = if (dark) Color(0xFF1A1C23) else Color.White
    val phoneStroke = if (dark) Color(0xFF474C5C) else Color(0xFF8C93A3)

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = cardBg,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(176.dp)
                .padding(top = 18.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            // Stylized Galaxy S25 upper phone frame clipped cleanly at bottom
            Box(
                Modifier
                    .width(178.dp)
                    .height(158.dp)
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .background(
                        Brush.verticalGradient(
                            if (dark) listOf(Color(0xFF1C2E4C), Color(0xFF151C2B))
                            else listOf(Color(0xFFCDE5FF), Color(0xFFEAF5FF))
                        )
                    )
                    .border(
                        width = 3.dp,
                        color = phoneStroke,
                        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
                    )
            ) {
                // Punch-hole selfie camera
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 9.dp)
                        .size(7.dp)
                        .background(phoneStroke, CircleShape)
                )

                // Animated sliding mini cards inside the phone viewport
                Column(
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp, vertical = 22.dp)
                        .graphicsLayer {
                            translationY = -cardShift * 68.dp.toPx()
                        },
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Mini blue Weather card
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(62.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Brush.linearGradient(listOf(Color(0xFF66B2F7), Color(0xFF4B92E6))))
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier
                                    .size(20.dp)
                                    .background(Color(0xFFFFD84D), CircleShape)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Box(Modifier.width(34.dp).height(6.dp).background(Color.White.copy(alpha = 0.9f), CircleShape))
                                Box(Modifier.width(54.dp).height(4.dp).background(Color.White.copy(alpha = 0.55f), CircleShape))
                            }
                        }
                    }

                    // Mini white Energy Score card with cute blue cloud blob
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(82.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (dark) Color(0xFF232838) else Color.White)
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(
                                    Modifier
                                        .width(36.dp)
                                        .height(10.dp)
                                        .background(if (dark) Color.White.copy(0.85f) else Color(0xFF222630), CircleShape)
                                )
                                Box(
                                    Modifier
                                        .width(56.dp)
                                        .height(5.dp)
                                        .background(if (dark) Color.White.copy(0.35f) else Color(0xFFB5BDCB), CircleShape)
                                )
                                Box(
                                    Modifier
                                        .width(44.dp)
                                        .height(5.dp)
                                        .background(if (dark) Color.White.copy(0.25f) else Color(0xFFD0D6E0), CircleShape)
                                )
                            }
                            SamsungEnergyBlobMascot(score = 92, modifier = Modifier.size(32.dp))
                        }
                    }
                }
            }

            // Popping Galaxy AI 4-point blue sparkle on top-right corner of preview card (00:58!)
            GalaxyAiSparkleIcon(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(x = 64.dp, y = 26.dp)
                    .size(28.dp)
                    .graphicsLayer {
                        alpha = if (sparklePop > .02f) sparklePop else 0f
                        scaleX = 0.55f + 0.55f * sparklePop
                        scaleY = scaleX
                    },
                primaryColor = Color(0xFF2D7BF6),
                secondaryColor = Color(0xFF67BDFF)
            )
        }
    }
}

/**
 * Exact recreation of Samsung's "< Content to include" screen (01:00 - 01:06)
 * with all 9 colorful One UI circular category icons and Samsung blue toggle switches.
 */
@Composable
internal fun ContentToIncludeScreen(
    dark: Boolean,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val bgColor = if (dark) Color(0xFF000000) else Color(0xFFF2F2F5)
    val cardColor = if (dark) Color(0xFF17181E) else Color.White
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    var enabledMap by remember {
        mutableStateOf(
            BriefContentCategory.entries.associateWith {
                NowBriefPrefs.isCategoryEnabled(context, it)
            }
        )
    }

    Scaffold(
        containerColor = bgColor,
        contentColor = ink,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "Content to include",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = bgColor)
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text(
                    text = "Choose which types of content to show in your Now brief. Even if a type of content is turned on, it may not be shown if there's nothing to show or if the app doesn't have the necessary permissions.",
                    color = muted,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
            item {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = cardColor,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        BriefContentCategory.entries.forEachIndexed { index, category ->
                            val checked = enabledMap[category] ?: true
                            if (index > 0) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 68.dp, end = 20.dp),
                                    thickness = 0.6.dp,
                                    color = ink.copy(alpha = 0.08f)
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .toggleable(
                                        value = checked,
                                        role = Role.Switch,
                                        onValueChange = { next ->
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                                view.performHapticFeedback(
                                                    if (next) HapticFeedbackConstants.TOGGLE_ON
                                                    else HapticFeedbackConstants.TOGGLE_OFF
                                                )
                                            } else {
                                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                            }
                                            enabledMap = enabledMap + (category to next)
                                            NowBriefPrefs.setCategoryEnabled(context, category, next)
                                        }
                                    )
                                    .padding(horizontal = 18.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    Modifier
                                        .size(36.dp)
                                        .background(category.badgeColor, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = categoryIcon(category),
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = category.title,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = ink
                                    )
                                    Text(
                                        text = category.subtitle,
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp,
                                        color = muted
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                BriefSwitch(checked = checked, onCheckedChange = null)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun categoryIcon(category: BriefContentCategory): ImageVector = when (category) {
    BriefContentCategory.HealthAndWellness -> Icons.AutoMirrored.Rounded.DirectionsRun
    BriefContentCategory.Finance -> Icons.AutoMirrored.Rounded.TrendingUp
    BriefContentCategory.Travel -> Icons.Rounded.Flight
    BriefContentCategory.EventsAndTasks -> Icons.Rounded.EventAvailable
    BriefContentCategory.Routine -> Icons.Rounded.AutoAwesomeMotion
    BriefContentCategory.DigitalWellbeing -> Icons.Rounded.SelfImprovement
    BriefContentCategory.Communication -> Icons.Rounded.ChatBubble
    BriefContentCategory.Moments -> Icons.Rounded.PhotoCameraBack
    BriefContentCategory.GalleryStories -> Icons.Rounded.AutoStories
}

/**
 * Primary One UI 7 Now brief settings group (00:58):
 * - Animated phone preview + Samsung explanation + Terms link
 * - "Content to include" -> opens ContentToIncludeScreen
 * - "Expand Now brief without unlocking" -> wired to BriefOverlay + NowBriefService
 * - Edition preview switcher & Replay Welcome Screen
 */
@Composable
internal fun NowBriefPrimarySettingsCards(
    dark: Boolean,
    onOpenContentToInclude: () -> Unit,
    onReplayWelcome: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val cardColor = if (dark) Color(0xFF17181E) else Color.White

    var expandWithoutUnlock by remember { mutableStateOf(BriefOverlay.enabled(context)) }
    var serviceRunning by remember { mutableStateOf(isServiceRunning(context, NowBriefService::class.java)) }
    var showTerms by remember { mutableStateOf(false) }
    val currentOverride = rememberEditionOverride()

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // 1. Animated Phone Preview Card (00:56 - 00:58)
        NowBriefSettingsHeroPreview(dark)

        // 2. Samsung explanatory copy & Terms link (00:58)
        Column(
            Modifier.padding(horizontal = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Get a personalized briefing with suggested content and actions that change throughout the day. Your Now brief is tailored to your interests and preferences based on your personal data and how you use your phone.",
                color = muted,
                fontSize = 13.5.sp,
                lineHeight = 19.sp
            )
            Text(
                text = buildAnnotatedString {
                    append("Check the ")
                    withStyle(
                        SpanStyle(
                            color = MaterialTheme.colorScheme.primary,
                            textDecoration = TextDecoration.Underline,
                            fontWeight = FontWeight.Medium
                        )
                    ) {
                        append("Terms and Conditions")
                    }
                    append(" for more information.")
                },
                color = muted,
                fontSize = 13.5.sp,
                lineHeight = 19.sp,
                modifier = Modifier.clickable { showTerms = true }
            )
        }

        // 3. Exact 2-row Primary Settings Card from 00:58
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = cardColor,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.fillMaxWidth()) {
                // Row 1: Content to include
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button, onClick = onOpenContentToInclude)
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Content to include",
                        fontSize = 16.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = ink,
                        modifier = Modifier.weight(1f)
                    )
                    val activeCount = rememberEnabledCategories().size
                    Text(
                        text = "$activeCount of ${BriefContentCategory.entries.size}",
                        fontSize = 13.sp,
                        color = muted
                    )
                }

                HorizontalDivider(
                    Modifier.padding(horizontal = 20.dp),
                    thickness = 0.6.dp,
                    color = ink.copy(alpha = 0.08f)
                )

                // Row 2: Expand Now brief without unlocking
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(
                            value = expandWithoutUnlock,
                            role = Role.Switch,
                            onValueChange = { enabled ->
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                expandWithoutUnlock = enabled
                                BriefOverlay.setEnabled(context, enabled)
                                val allowed = Settings.canDrawOverlays(context)
                                if (enabled && !allowed) {
                                    context.startActivity(
                                        Intent(
                                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                            "package:${context.packageName}".toUri()
                                        )
                                    )
                                } else if (serviceRunning) {
                                    context.startForegroundService(Intent(context, NowBriefService::class.java))
                                }
                            }
                        )
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "Expand Now brief without unlocking",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                            color = ink
                        )
                        Text(
                            text = "See your Now brief from the Now bar without unlocking your phone.",
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            color = muted
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    BriefSwitch(checked = expandWithoutUnlock, onCheckedChange = null)
                }
            }
        }

        // 4. Live Now Bar Service + Edition Preview + Welcome Replay
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = cardColor,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(10.dp)
                            .background(if (serviceRunning) Color(0xFF28C35D) else muted, CircleShape)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (serviceRunning) "Now bar active" else "Now bar off",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ink
                        )
                        Text(
                            "Live Morning, Midday & Evening brief pill on lock screen and status bar.",
                            fontSize = 12.5.sp,
                            color = muted
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val svc = Intent(context, NowBriefService::class.java)
                            if (serviceRunning) {
                                context.stopService(svc)
                                serviceRunning = false
                            } else if (expandWithoutUnlock && !Settings.canDrawOverlays(context)) {
                                context.startActivity(
                                    Intent(
                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        "package:${context.packageName}".toUri()
                                    )
                                )
                            } else {
                                context.startForegroundService(svc)
                                serviceRunning = true
                            }
                        },
                        shape = CircleShape
                    ) {
                        Text(if (serviceRunning) "Stop" else "Start")
                    }
                }

                HorizontalDivider(thickness = 0.6.dp, color = ink.copy(alpha = 0.08f))

                Text("Preview edition", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = ink)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "Auto" to null,
                        "Morning" to Edition.Morning,
                        "Midday" to Edition.Midday,
                        "Evening" to Edition.Evening
                    ).forEach { (label, ed) ->
                        val selected = currentOverride == ed
                        Surface(
                            onClick = { NowBriefPrefs.setEditionOverride(context, ed) },
                            shape = CircleShape,
                            color = if (selected) Color(0xFF3478F6) else ink.copy(alpha = 0.07f),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(Modifier.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    label,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) Color.White else ink,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(thickness = 0.6.dp, color = ink.copy(alpha = 0.08f))

                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onReplayWelcome() }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = Color(0xFF3478F6), modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Preview welcome greeting", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = ink)
                        Text("Replay the \"Good morning\" intro animation", fontSize = 12.5.sp, color = muted)
                    }
                }
            }
        }
    }

    if (showTerms) {
        AlertDialog(
            onDismissRequest = { showTerms = false },
            shape = RoundedCornerShape(28.dp),
            title = { Text("Privacy & terms", fontWeight = FontWeight.SemiBold) },
            text = {
                Text(
                    "Brief Insight processes your calendar, health, tasks, routines, coupons, and photo moments locally on your device. " +
                    "Weather and news are fetched only when enabled. Gemini AI personal insights are completely optional and controlled in AI & personalization.",
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
            },
            confirmButton = {
                TextButton(onClick = { showTerms = false }) { Text("Got it") }
            }
        )
    }
}
