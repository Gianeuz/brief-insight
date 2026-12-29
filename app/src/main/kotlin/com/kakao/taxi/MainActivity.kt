// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import androidx.compose.material.icons.automirrored.filled.OpenInNew
import com.kakao.taxi.ui.theme.BriefTheme
import com.kakao.taxi.ui.theme.BriefSwitch
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.kakao.taxi.data.repository.DataStoreRepository
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kakao.taxi.service.NowBriefService
import com.kakao.taxi.service.BriefOverlay
import com.kakao.taxi.ui.settings.SettingsActivity
import com.kakao.taxi.util.isServiceRunning

class MainActivity : ComponentActivity() {
    private val preferences: DataStoreRepository by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val isOledTheme by preferences.isOledThemeEnabled.collectAsState(initial = false)
            val overrideDark by preferences.darkOverride.collectAsState(initial = null)
            val isDarkTheme = overrideDark ?: androidx.compose.foundation.isSystemInDarkTheme()
            BriefTheme(isDarkTheme, isOledTheme) {
                HomeScreen(isDarkTheme)
                com.kakao.taxi.updates.AutomaticUpdate()
            }
        }
    }

    @Composable
    private fun HomeScreen(dark: Boolean) {
        val context = LocalContext.current
        val view = LocalView.current
        val scope = rememberCoroutineScope()
        var overlayEnabled by remember { mutableStateOf(BriefOverlay.enabled(context)) }
        var overlayAllowed by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
        var isBriefRunning by remember {
            mutableStateOf(isServiceRunning(context, NowBriefService::class.java))
        }

        val lifecycleOwner = LocalLifecycleOwner.current
        DisposableEffect(lifecycleOwner) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    isBriefRunning = isServiceRunning(context, NowBriefService::class.java)
                    val allowed = Settings.canDrawOverlays(context)
                    if (isBriefRunning && overlayEnabled && allowed != overlayAllowed) {
                        context.startForegroundService(Intent(context, NowBriefService::class.java))
                    }
                    overlayAllowed = allowed
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }

        val powerManager = remember { context.getSystemService(Context.POWER_SERVICE) as PowerManager }
        var isIgnoringBattery by remember {
            mutableStateOf(powerManager.isIgnoringBatteryOptimizations(context.packageName))
        }
        DisposableEffect(lifecycleOwner) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    isIgnoringBattery = powerManager.isIgnoringBatteryOptimizations(context.packageName)
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }

        Scaffold(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    title = {
                        Text(stringResource(R.string.app_name), fontSize = 30.sp,
                            fontWeight = FontWeight.SemiBold, letterSpacing = (-0.9).sp)
                    },
                    actions = {
                        IconButton(onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            scope.launch { preferences.setDarkOverride(!dark) }
                        }) {
                            Icon(
                                if (dark) Icons.Default.WbSunny else Icons.Default.NightsStay,
                                contentDescription = if (dark) "Switch to Day" else "Switch to Night"
                            )
                        }
                        IconButton(onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            startActivity(Intent(context, SettingsActivity::class.java))
                        }) {
                            Icon(Icons.Default.Settings, contentDescription = "Settings")
                        }
                    }
                )
            }
        ) { padding ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item { HomeWidgetSettings() }
                item {
                    BriefAppearance { SlideSettings() }
                }
                // ── NowBrief Control Card ──────────────────────────────
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(11.dp).background(
                                    if (isBriefRunning) Color(0xFF22BA79) else MaterialTheme.colorScheme.outline,
                                    CircleShape))
                                Spacer(Modifier.width(10.dp))
                                Text(if (isBriefRunning) "Active" else "Inactive", Modifier.weight(1f),
                                    style = MaterialTheme.typography.titleMedium)
                                Button(
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                                        val service = Intent(context, NowBriefService::class.java)
                                        if (isBriefRunning) {
                                            context.stopService(service)
                                            isBriefRunning = false
                                        } else if (overlayEnabled && !Settings.canDrawOverlays(context)) {
                                            context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                                "package:${context.packageName}".toUri()))
                                        } else {
                                            context.startForegroundService(service)
                                            isBriefRunning = true
                                        }
                                    },
                                    colors = if (isBriefRunning) ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                                        contentColor = MaterialTheme.colorScheme.error
                                    ) else ButtonDefaults.buttonColors()
                                ) {
                                    AnimatedContent(isBriefRunning, label = "Service action") {
                                        Text(if (it) "Stop" else "Start")
                                    }
                                }
                            }
                            HorizontalDivider(Modifier.padding(vertical = 8.dp),
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))
                            Row(Modifier.fillMaxWidth().toggleable(overlayEnabled, role = Role.Switch,
                                onValueChange = { enabled ->
                                    overlayEnabled = enabled
                                    BriefOverlay.setEnabled(context, enabled)
                                    if (isBriefRunning && (!enabled || overlayAllowed)) {
                                        context.startForegroundService(Intent(context, NowBriefService::class.java))
                                    } else if (enabled && !overlayAllowed) {
                                        context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                            "package:${context.packageName}".toUri()))
                                    }
                                }), verticalAlignment = Alignment.CenterVertically) {
                                Text("Lock-screen overlay", Modifier.weight(1f))
                                BriefSwitch(overlayEnabled, null)
                            }
                            Text(
                                when {
                                    !overlayEnabled && Build.MANUFACTURER.equals("samsung", true) ->
                                        "Show the top chip while unlocked. The lock screen keeps your Gradient widget."
                                    !overlayEnabled -> "Use the native live notification."
                                    !overlayAllowed -> "Allow display over other apps to show the overlay."
                                    else -> "Lock your phone and wake the screen. If the pill is hidden, turn this off to use the native bar."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(16.dp))
                            FilledTonalButton(
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    startActivity(Intent(context, NowBriefActivity::class.java))
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Open NowBrief")
                            }
                        }
                    }
                }

                // ── Battery Warning ──────────────────────────────────
                if (!isIgnoringBattery) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                    data = "package:${context.packageName}".toUri()
                                })
                            }
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(stringResource(R.string.battery_optimization_warning_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer)
                                Text(stringResource(R.string.battery_optimization_warning_subtitle),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer)
                            }
                        }
                    }
                }
            }
        }
    }
}
