// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi.ui.settings

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kakao.taxi.BuildConfig
import com.kakao.taxi.R
import com.kakao.taxi.ui.theme.BriefTheme
import com.kakao.taxi.ui.theme.BriefSwitch
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch

class SettingsActivity : ComponentActivity() {
    private val viewModel by viewModels<SettingsViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val isOledTheme by viewModel.isOledThemeEnabled.collectAsState(initial = false)
            val overrideDark by viewModel.darkOverride.collectAsState(initial = null)
            val dark = overrideDark ?: androidx.compose.foundation.isSystemInDarkTheme()
            BriefTheme(dark, isOledTheme) {
                SettingsScreen()
            }
        }
    }

    @Composable
    fun SettingsScreen() {
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        DisposableEffect(lifecycle) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    viewModel.refreshOverlaySettings()
                }
            }
            lifecycle.addObserver(observer)
            onDispose {
                lifecycle.removeObserver(observer)
            }
        }

        Scaffold(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
            topBar = {
                TopAppBar(
                    title = {
                        Text(stringResource(R.string.title_settings), fontSize = 30.sp,
                            fontWeight = FontWeight.SemiBold, letterSpacing = (-0.9).sp)
                    },
                    navigationIcon = {
                        IconButton(onClick = { finish() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                )
            }
        ) { padding ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    SettingsCard(stringResource(R.string.settings_category_general), Icons.Rounded.Tune,
                        Color(0xFFDCEAFF), Color(0xFF2254AE)) {
                        GeneralSection(viewModel)
                    }
                }
                item {
                    SettingsCard("AI & personalization", Icons.Rounded.AutoAwesome,
                        Color(0xFFEDE5FF), Color(0xFF6741A6)) {
                        com.kakao.taxi.GeminiSettings()
                    }
                }
                item { com.kakao.taxi.HomeWidgetSettings() }
                item {
                    SettingsCard("Routines & commute", Icons.Rounded.Schedule,
                        Color(0xFFE2EDFF), Color(0xFF2457A0)) {
                        com.kakao.taxi.RoutineSettings()
                    }
                }
                item {
                    SettingsCard("Health Data Source", Icons.Rounded.Favorite,
                        Color(0xFFFFE0EA), Color(0xFFB02754)) {
                        HealthSourceSection(viewModel)
                    }
                }
                item {
                    SettingsCard(stringResource(R.string.settings_category_background), Icons.Rounded.BatteryChargingFull,
                        Color(0xFFCCF4E6), Color(0xFF126B53)) {
                        BackgroundSection(viewModel)
                    }
                }
                item {
                    SettingsCard("Software update", Icons.Rounded.SystemUpdate,
                        Color(0xFFDCEAFF), Color(0xFF2254AE)) {
                        com.kakao.taxi.updates.SoftwareUpdate()
                    }
                }
                item {
                    SettingsCard(stringResource(R.string.settings_category_about), Icons.Rounded.Info,
                        Color(0xFFEBE2FF), Color(0xFF7145BA)) {
                        AboutSection()
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(title: String, icon: ImageVector, badge: Color, tint: Color, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(icon, null, Modifier.background(badge, CircleShape)
                .padding(7.dp).size(19.dp), tint = tint)
            Text(title, Modifier.semantics { heading() }, fontSize = 19.sp,
                fontWeight = FontWeight.SemiBold, letterSpacing = (-0.4).sp)
        }
        content()
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun SettingRow(
    title: @Composable () -> Unit,
    summary: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    val row = if (onClick == null) modifier else modifier.clickable(onClick = onClick)
    Row(
        row.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            ProvideTextStyle(MaterialTheme.typography.titleMedium.copy(letterSpacing = 0.sp), title)
            CompositionLocalProvider(LocalContentColor provides colors.onSurfaceVariant) {
                ProvideTextStyle(MaterialTheme.typography.bodyMedium.copy(letterSpacing = 0.sp), summary)
            }
        }
        if (trailing != null) trailing()
        else if (onClick != null) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null,
            Modifier.size(20.dp), tint = colors.onSurfaceVariant)
    }
}

@Composable
private fun SettingSwitch(
    value: Boolean,
    onValueChange: (Boolean) -> Unit,
    title: @Composable () -> Unit,
    summary: @Composable () -> Unit
) {
    SettingRow(title, summary, Modifier.toggleable(value, role = Role.Switch, onValueChange = onValueChange)) {
        BriefSwitch(value, null)
    }
}

@Composable
private fun SectionDivider() {
    HorizontalDivider(Modifier.padding(horizontal = 18.dp),
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.09f))
}

@Composable
private fun SettingsLink(label: String, onClick: () -> Unit) {
    FilledTonalButton(onClick, Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp, 10.dp)) {
        Text(label, Modifier.weight(1f))
        Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(17.dp))
    }
}

@Composable
fun HealthSourceSection(viewModel: SettingsViewModel) {
    val view = LocalView.current
    val context = LocalContext.current
    val mode by viewModel.healthSourceMode.collectAsState(initial = "auto")
    var showDialog by remember { mutableStateOf(false) }
    var diagnostics by remember { mutableStateOf<com.kakao.taxi.data.repository.HealthDiagnostics?>(null) }
    val coroutineScope = rememberCoroutineScope()
    val hcRepo: com.kakao.taxi.data.repository.HealthConnectRepository =
        org.koin.java.KoinJavaComponent.get(com.kakao.taxi.data.repository.HealthConnectRepository::class.java)
    val dataStoreRepo: com.kakao.taxi.data.repository.DataStoreRepository =
        org.koin.java.KoinJavaComponent.get(com.kakao.taxi.data.repository.DataStoreRepository::class.java)
    val aggregator = remember { com.kakao.taxi.data.repository.HealthAggregator(context, hcRepo, dataStoreRepo) }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, mode) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { diagnostics = aggregator.diagnostics() }
    }
    var details by rememberSaveable { mutableStateOf(false) }

    val options = listOf(
        "auto" to "Auto (Recommended)",
        "health_connect" to "Health Connect",
        "device_sensors" to "Device Sensors",
    )

    SettingRow(
        title = { Text("Health source") },
        summary = { Text(options.firstOrNull { it.first == mode }?.second ?: "Auto (Recommended)") },
        onClick = {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            showDialog = true
        }
    )

    diagnostics?.let { d ->
        SectionDivider()
        Column(Modifier.padding(horizontal = 18.dp)) {
            Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (d.permissionsGranted) Icons.Rounded.CheckCircle else Icons.Rounded.Info, null,
                    Modifier.size(18.dp), tint = if (d.permissionsGranted) Color(0xFF20AC74)
                    else MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(d.activeSourceLabel, style = MaterialTheme.typography.bodyMedium)
            }
            Row(Modifier.fillMaxWidth().toggleable(details, role = Role.Button) {
                details = it
                if (it) coroutineScope.launch { diagnostics = aggregator.diagnostics() }
            }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Advanced details", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary)
                Icon(if (details) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null)
            }
            AnimatedVisibility(details) {
                Column(Modifier.padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    CompositionLocalProvider(LocalTextStyle provides MaterialTheme.typography.bodyMedium,
                        LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) {
                        Text("Health Connect: ${if (d.healthConnectAvailable) "available" else "unavailable"} · permissions: ${if (d.permissionsGranted) "granted" else "not granted"}")
                        Text("Steps: ${if (d.stepRecordsAvailable) "yes" else "no"} · Sleep: ${if (d.sleepRecordsAvailable) "yes" else "no"} · Heart rate: ${if (d.heartRateRecordsAvailable) "yes" else "no"}")
                        Text("Samsung Health installed: ${if (d.samsungHealthInstalled) "yes" else "no"} · Google Fit installed: ${if (d.googleFitInstalled) "yes" else "no"}")
                        d.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
    }

    Column(Modifier.padding(horizontal = 18.dp, vertical = 6.dp)) {
        SettingsLink("Open Health Connect") {
            try { context.startActivity(com.kakao.taxi.data.repository.HealthAggregator.openHealthConnectIntent()) }
            catch (_: Exception) {}
        }

        SettingsLink("Open Samsung Health") {
            try { context.startActivity(com.kakao.taxi.data.repository.HealthAggregator.openSamsungHealthIntent()) }
            catch (_: Exception) {}
        }

        SettingsLink("Open Google Fit") {
            try { context.startActivity(com.kakao.taxi.data.repository.HealthAggregator.openGoogleFitIntent()) }
            catch (_: Exception) {}
        }
    }

    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text("Health data source") },
            text = {
                Column {
                    options.forEach { (key, label) ->
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    viewModel.setHealthSourceMode(key)
                                    showDialog = false
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = mode == key, onClick = {
                                viewModel.setHealthSourceMode(key)
                                showDialog = false
                            })
                            Spacer(Modifier.width(8.dp))
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDialog = false }) { Text("Close") }
            }
        )
    }
}

@Composable
fun GeneralSection(viewModel: SettingsViewModel) {
    val view = LocalView.current
    val context = LocalContext.current
    val isOledThemeEnabled by viewModel.isOledThemeEnabled.collectAsState(initial = false)
    val hasOverlayPermission by viewModel.canOverlay.collectAsState()
    val hasNotificationPermission by viewModel.hasNotificationPermission.collectAsState()

    val overrideDark by viewModel.darkOverride.collectAsState(initial = null)
    Column(Modifier.padding(horizontal = 18.dp, vertical = 8.dp)) {
        Text("Appearance", style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("System" to null, "Light" to false, "Dark" to true).forEach { (name, dark) ->
                FilterChip(selected = overrideDark == dark, onClick = { viewModel.setDarkOverride(dark) },
                    label = { Text(name) })
            }
        }
    }
    SettingSwitch(
        value = isOledThemeEnabled,
        onValueChange = { isChecked ->
            performToggleHaptic(view, isChecked)
            viewModel.setOledThemeEnabled(isChecked)
        },
        title = { Text(stringResource(R.string.settings_oled_theme_title)) },
        summary = { Text(stringResource(R.string.settings_oled_theme_desc)) }
    )

    val prefs = remember(context) { context.getSharedPreferences("brief", 0) }
    var adaptive by remember { mutableStateOf(prefs.getBoolean("adaptive", false)) }
    var reduced by remember { mutableStateOf(prefs.getBoolean("reduceMotion", false)) }
    fun updateAppearance(key: String, enabled: Boolean) {
        prefs.edit().putBoolean(key, enabled).apply()
        com.kakao.taxi.BriefWidget.refresh(context, false)
        com.kakao.taxi.BriefHomeWidget.refresh(context)
    }
    SettingSwitch(adaptive, {
        adaptive = it
        updateAppearance("adaptive", it)
    }, { Text("Wallpaper colors") }, { Text("Tint the brief and widgets with your system palette.") })
    SettingSwitch(reduced, {
        reduced = it
        updateAppearance("reduceMotion", it)
    }, { Text("Reduce motion") }, { Text("Pause sky effects and widget animations. Battery Saver also pauses them.") })

    // ── Stealth mode — hide app icon, access via Quick Settings tile ──────
    val isStealthEnabled by viewModel.isStealthModeEnabled.collectAsState(initial = false)
    var showStealthDialog by remember { mutableStateOf(false) }

    SettingSwitch(
        value = isStealthEnabled,
        onValueChange = { isChecked ->
            if (isChecked) {
                showStealthDialog = true
            } else {
                performToggleHaptic(view, false)
                viewModel.setStealthModeEnabled(false)
                com.kakao.taxi.util.StealthHelper.setIconHidden(context, false)
            }
        },
        title = { Text("Stealth mode") },
        summary = {
            Text(
                if (isStealthEnabled)
                    "App icon hidden. Add the \"Open NowBrief\" tile to Quick Settings to access the app."
                else
                    "Hide the app icon from the home screen & app drawer."
            )
        }
    )

    if (showStealthDialog) {
        AlertDialog(
            onDismissRequest = { showStealthDialog = false },
            title = { Text("Enable stealth mode?") },
            text = {
                Text(
                    "The NowBrief icon will disappear from your home screen and app drawer. " +
                    "To open the app afterwards, add the \"Open NowBrief\" tile to your " +
                    "Quick Settings panel (swipe down → edit tiles).\n\n" +
                    "You can turn this off again from this same Settings screen — " +
                    "use the Quick Settings tile to get back here."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    performToggleHaptic(view, true)
                    viewModel.setStealthModeEnabled(true)
                    com.kakao.taxi.util.StealthHelper.setIconHidden(context, true)
                    showStealthDialog = false
                }) { Text("Enable") }
            },
            dismissButton = {
                TextButton(onClick = { showStealthDialog = false }) { Text("Cancel") }
            }
        )
    }

    SectionDivider()

    // Permission Indicators
    val overlayPermissionSummary = if (hasOverlayPermission) {
        stringResource(R.string.settings_permission_granted)
    } else {
        stringResource(R.string.settings_permission_denied)
    }
    SettingRow(
        title = { Text(stringResource(R.string.settings_permission_overlay)) },
        summary = { Text(overlayPermissionSummary) },
        onClick = {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
            intent.data = "package:${context.packageName}".toUri()
            context.startActivity(intent)
        }
    )

    val notificationPermissionSummary = if (hasNotificationPermission) {
        stringResource(R.string.settings_permission_granted)
    } else {
        stringResource(R.string.settings_permission_denied)
    }
    SettingRow(
        title = { Text(stringResource(R.string.settings_permission_notification)) },
        summary = { Text(notificationPermissionSummary) },
        onClick = {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            intent.putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            context.startActivity(intent)
        }
    )
}

@Composable
fun BackgroundSection(viewModel: SettingsViewModel) {
    val view = LocalView.current
    val context = LocalContext.current
    val isIgnoringBatteryOptimizations by viewModel.isIgnoringBatteryOptimizations.collectAsState()
    val isHideFromRecents by viewModel.isHideFromRecents.collectAsState(initial = false)

    SettingRow(
        title = { Text(stringResource(R.string.settings_ignore_battery_optimizations_title)) },
        summary = {
            Text(
                if (isIgnoringBatteryOptimizations) stringResource(R.string.settings_ignore_battery_optimizations_on)
                else stringResource(R.string.settings_ignore_battery_optimizations_off)
            )
        },
        onClick = {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
            intent.data = "package:${context.packageName}".toUri()
            context.startActivity(intent)
        }
    )

    SettingSwitch(
        value = isHideFromRecents,
        onValueChange = { isChecked ->
            performToggleHaptic(view, isChecked)
            viewModel.setHideFromRecents(isChecked)
        },
        title = { Text(stringResource(R.string.settings_hide_from_recents_title)) },
        summary = { Text(stringResource(R.string.settings_hide_from_recents_desc)) }
    )

    SettingRow(
        title = { Text(stringResource(R.string.settings_dont_kill_my_app_title)) },
        summary = { Text(stringResource(R.string.settings_dont_kill_my_app_desc)) },
        onClick = {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            val url = "https://dontkillmyapp.com/"
            val customTabsIntent = CustomTabsIntent.Builder()
                .setShowTitle(true)
                .build()
            customTabsIntent.launchUrl(context, url.toUri())
        }
    )
}

@Composable
fun AboutSection() {
    SettingRow(
        title = { Text(stringResource(R.string.app_name)) },
        summary = { Text(stringResource(R.string.personal_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)) }
    )
    SettingRow(
        title = { Text(stringResource(R.string.edition_author)) },
        summary = { Text(stringResource(R.string.edition_description)) }
    )
    SettingRow(
        title = { Text(stringResource(R.string.original_creators)) },
        summary = { Text(stringResource(R.string.personal_credits)) }
    )
    Text(
        stringResource(R.string.personal_license),
        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/**
 * Helper function to perform toggle haptics with API 34+ check.
 */
private fun performToggleHaptic(view: android.view.View, isChecked: Boolean) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        view.performHapticFeedback(
            if (isChecked) HapticFeedbackConstants.TOGGLE_ON
            else HapticFeedbackConstants.TOGGLE_OFF
        )
    } else {
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }
}
