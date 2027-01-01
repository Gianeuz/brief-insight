// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi.ui.settings

import com.kakao.taxi.ui.theme.rememberBriefTheme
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kakao.taxi.BriefAppearance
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
        val initialDest = intent.getStringExtra("settings_dest")
        setContent {
            val (dark, isOledTheme) = rememberBriefTheme(
                viewModel.darkOverride, viewModel.isOledThemeEnabled
            ) ?: return@setContent
            BriefTheme(dark, isOledTheme) {
                BriefAppearance {
                    SettingsScreen(dark = dark, oled = isOledTheme, initialDest = initialDest)
                }
            }
        }
    }

    @Composable
    fun SettingsScreen(dark: Boolean = false, oled: Boolean = false, initialDest: String? = null) {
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

        var showContentToInclude by rememberSaveable { mutableStateOf(initialDest == "content") }
        androidx.activity.compose.BackHandler(showContentToInclude) {
            if (initialDest == "content") finish() else showContentToInclude = false
        }
        if (showContentToInclude) {
            ContentToIncludeScreen(
                dark = dark,
                onBack = {
                    if (initialDest == "content") finish() else showContentToInclude = false
                }
            )
            return
        }

        var query by rememberSaveable { mutableStateOf("") }
        val sections = listOf(
            Section("Brief preferences", Icons.Rounded.Schedule, Color(0xFF2457A0)) {
                com.kakao.taxi.ControlSettings()
            },
            Section(stringResource(R.string.settings_category_general), Icons.Rounded.Tune, Color(0xFF2254AE)) {
                GeneralSection(viewModel)
            },
            Section("AI & personalization", Icons.Rounded.AutoAwesome, Color(0xFF6741A6)) {
                com.kakao.taxi.GeminiSettings()
            },
            Section("Home widget", Icons.Rounded.Widgets, Color(0xFF126B53)) {
                com.kakao.taxi.HomeWidgetOptions()
            },
            Section("Lock screen widget", Icons.Rounded.Lock, Color(0xFF3E63C9)) {
                com.kakao.taxi.LockScreenWidgetOptions()
            },
            Section("Routines & commute", Icons.Rounded.Schedule, Color(0xFF2457A0)) {
                com.kakao.taxi.RoutineSettings()
            },
            Section("Health data", Icons.Rounded.Favorite, Color(0xFFB02754)) {
                HealthSourceSection(viewModel)
            },
            Section(stringResource(R.string.settings_category_background), Icons.Rounded.BatteryChargingFull, Color(0xFF126B53)) {
                BackgroundSection(viewModel)
            },
            Section("Software update", Icons.Rounded.SystemUpdate, Color(0xFF2254AE)) {
                com.kakao.taxi.updates.SoftwareUpdate()
            },
            Section(stringResource(R.string.settings_category_about), Icons.Rounded.Info, Color(0xFF7145BA)) {
                AboutSection()
            }
        )
        val keywords = listOf(
            "times schedule sleep weekend history priority priorities color accent animation speed data offline battery saver backup restore refresh budget haptic spotify weather motion",
            "name language appearance dark theme motion wallpaper location",
            "gemini key usage requests sharing insights personality",
            "home widget rotation interval gradient opacity calendar",
            "lock widget classic height preview customize smart rotation",
            "travel tasks commute departure rain class reminders",
            "health connect sleep steps","battery notification now bar background","update github","developer version license"
        )
        val matches = sections.filterIndexed { i, section ->
            query.trim().split(" ").all { term -> (section.title + " " + keywords.getOrNull(i)).contains(term,true) }
        }
        val showPrimary = query.isBlank() || "content to include preview edition welcome greeting notification service".contains(query.trim(),true)
        val list = rememberLazyListState()
        LaunchedEffect(query) { if (query.isNotBlank()) list.scrollToItem(0) }
        val scope = rememberCoroutineScope()
        val focus = LocalFocusManager.current
        var menu by remember { mutableStateOf(false) }

        LaunchedEffect(initialDest) {
            if (initialDest == "routines") {
                val idx = sections.indexOfFirst { it.title == "Routines & commute" }
                if (idx >= 0) list.scrollToItem(idx + 2)
            }
        }

        val bgColor = when {
            dark && oled -> Color.Black
            dark -> Color(0xFF0E1016)
            else -> Color(0xFFF2F2F5)
        }
        val cardSurface = if (dark) Color(0xFF17181E) else Color.White

        Scaffold(
            containerColor = bgColor,
            contentColor = MaterialTheme.colorScheme.onSurface,
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            "Now brief settings",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = { finish() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        Box(Modifier.padding(end = 6.dp)) {
                            IconButton(onClick = { menu = true }) {
                                Icon(Icons.AutoMirrored.Rounded.FormatListBulleted, "Jump to section",
                                    tint = if (menu) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            SectionMenu(matches, menu, dark, cardSurface, onDismiss = { menu = false }) { index ->
                                menu = false
                                focus.clearFocus()
                                // The introductory settings occupy the first list item.
                                scope.launch { list.scrollToItem(index + if (showPrimary) 2 else 1) }
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = bgColor)
                )
            }
        ) { padding ->
            LazyColumn(
                state = list,
                modifier = Modifier.padding(padding).consumeWindowInsets(padding).imePadding()
                    .fillMaxSize().wrapContentWidth().widthIn(max = 680.dp),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item("search") {
                    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                        placeholder = { Text("Search settings") }, shape = CircleShape,
                        leadingIcon = { Icon(Icons.Rounded.Search,null) },
                        trailingIcon = { if (query.isNotEmpty()) IconButton({ query = "" }) { Icon(Icons.Rounded.Close,"Clear") } })
                }
                if (!showPrimary && matches.isEmpty()) item { Text("No matching settings") }
                if (showPrimary) item("now_brief_primary") {
                    NowBriefPrimarySettingsCards(
                        dark = dark,
                        onOpenContentToInclude = { showContentToInclude = true },
                        onReplayWelcome = {
                            com.kakao.taxi.NowBriefPrefs.setWelcomeDone(this@SettingsActivity, false)
                            finish()
                        }
                    )
                }
                items(matches.size, key = { matches[it].title }) { index ->
                    SettingsCard(matches[index], cardSurface)
                }
            }
        }
    }
}

private class Section(
    val title: String,
    val icon: ImageVector,
    val accent: Color,
    val content: @Composable () -> Unit
)

@Composable
private fun SectionMenu(
    sections: List<Section>,
    expanded: Boolean,
    dark: Boolean,
    surface: Color,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = Modifier.width(268.dp),
        offset = DpOffset((-6).dp, 2.dp),
        shape = RoundedCornerShape(24.dp),
        containerColor = surface,
        tonalElevation = 0.dp,
        shadowElevation = 8.dp
    ) {
        sections.forEachIndexed { index, section ->
            // Group personalization and widgets, daily services, and app information.
            if (index == 4 || index == 7) {
                HorizontalDivider(Modifier.padding(horizontal = 18.dp, vertical = 5.dp),
                    thickness = .6.dp, color = colors.onSurface.copy(alpha = .09f))
            }
            val tint = if (dark) lerp(section.accent, Color.White, .52f) else section.accent
            Row(
                modifier = Modifier.padding(horizontal = 6.dp).fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(role = Role.Button) { onSelect(index) }
                    .heightIn(min = 50.dp)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(Modifier.size(32.dp).background(tint.copy(alpha = if (dark) .18f else .11f), CircleShape),
                    contentAlignment = Alignment.Center) {
                    Icon(section.icon, null, Modifier.size(18.dp), tint = tint)
                }
                Text(section.title, Modifier.weight(1f), color = colors.onSurface,
                    fontSize = 15.sp, lineHeight = 20.sp, letterSpacing = 0.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun SettingsCard(section: Section, containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        Text(section.title, Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp, top = 4.dp)
            .semantics { heading() }, color = colors.onSurfaceVariant, fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold, lineHeight = 19.sp)
        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(26.dp),
            color = containerColor, contentColor = colors.onSurface) {
            Column(Modifier.padding(vertical = 4.dp)) { section.content() }
        }
    }
}

@Composable
internal fun SettingRow(
    title: @Composable () -> Unit,
    summary: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    val row = if (onClick == null) modifier else modifier.clickable(role = Role.Button, onClick = onClick)
    Row(
        row.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 20.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            ProvideTextStyle(MaterialTheme.typography.titleMedium.copy(fontSize = 16.5.sp, lineHeight = 22.sp, letterSpacing = 0.sp), title)
            if (summary != null) CompositionLocalProvider(LocalContentColor provides colors.onSurfaceVariant) {
                ProvideTextStyle(MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp, lineHeight = 19.sp, letterSpacing = 0.sp), summary)
            }
        }
        if (trailing != null) trailing()
        else if (onClick != null) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null,
            Modifier.size(20.dp), tint = colors.onSurfaceVariant)
    }
}

@Composable
internal fun SettingSwitch(
    value: Boolean,
    onValueChange: (Boolean) -> Unit,
    title: @Composable () -> Unit,
    summary: @Composable () -> Unit,
    enabled: Boolean = true
) {
    val modifier = Modifier.toggleable(value, enabled = enabled, role = Role.Switch, onValueChange = onValueChange)
    SettingRow(title, summary, modifier) {
        Box(Modifier.alpha(if (enabled) 1f else 0.45f)) { BriefSwitch(value, null) }
    }
}

@Composable
internal fun SectionDivider() {
    HorizontalDivider(Modifier.padding(horizontal = 20.dp), thickness = 0.6.dp,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
}

@Composable
internal fun SettingsLink(label: String, onClick: () -> Unit) {
    SettingRow(title = { Text(label) }, onClick = onClick, trailing = {
        Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant)
    })
}

@Composable
internal fun ChoiceSetting(
    label: String, options: List<String>, selected: String,
    detail: String? = null, choose: (Int) -> Unit
) {
    var open by rememberSaveable { mutableStateOf(false) }
    SettingRow(title = { Text(label) }, summary = {
        Text(selected, color = MaterialTheme.colorScheme.primary)
    }, onClick = { open = true })
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(label) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
                if (detail != null) Text(detail, Modifier.padding(bottom = 12.dp),
                    style = MaterialTheme.typography.bodyMedium)
                options.forEachIndexed { index, option ->
                    Row(Modifier.fillMaxWidth().selectable(option == selected, role = Role.RadioButton) {
                        open = false
                        choose(index)
                    }.heightIn(min = 50.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(option == selected, onClick = null)
                        Text(option, Modifier.padding(start = 14.dp), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = { TextButton({ open = false }) { Text("Cancel") } }
    )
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
        summary = { Text(options.firstOrNull { it.first == mode }?.second ?: "Auto (Recommended)", color = MaterialTheme.colorScheme.primary) },
        onClick = {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            showDialog = true
        }
    )

    diagnostics?.let { d ->
        SectionDivider()
        SettingRow(
            title = { Text("Connection details") },
            summary = { Text(d.activeSourceLabel) },
            onClick = {
                details = !details
                if (details) coroutineScope.launch { diagnostics = aggregator.diagnostics() }
            },
            trailing = {
                Icon(if (details) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    if (details) "Collapse" else "Expand", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        )
        Column(Modifier.padding(horizontal = 20.dp)) {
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

    Column {
        SectionDivider()
        SettingsLink("Open Health Connect") {
            try { context.startActivity(com.kakao.taxi.data.repository.HealthAggregator.openHealthConnectIntent()) }
            catch (_: Exception) {}
        }

        SectionDivider()
        SettingsLink("Open Samsung Health") {
            try { context.startActivity(com.kakao.taxi.data.repository.HealthAggregator.openSamsungHealthIntent()) }
            catch (_: Exception) {}
        }

        SectionDivider()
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
                Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
                    options.forEach { (key, label) ->
                        Row(
                            Modifier.fillMaxWidth()
                                .heightIn(min = 48.dp).selectable(mode == key, role = Role.RadioButton) {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    viewModel.setHealthSourceMode(key)
                                    showDialog = false
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = mode == key, onClick = null)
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
        Spacer(Modifier.height(6.dp))
        val modes = listOf(null, false, true)
        val labels = listOf("System", "Light", "Dark")
        com.kakao.taxi.BriefChoices(labels, labels[modes.indexOf(overrideDark)]) {
            viewModel.setDarkOverride(modes[it])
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
    }, { Text("Wallpaper colors") }, { Text("Use wallpaper colors in briefs and widgets.") })
    SettingSwitch(reduced, {
        reduced = it
        updateAppearance("reduceMotion", it)
    }, { Text("Reduce motion") }, { Text("Pause sky and widget animations. Battery Saver does this automatically.") })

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
                    "Hide the icon on the home screen and in the app drawer."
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
                    "use the Quick Settings tile to get back here.",
                    Modifier.verticalScroll(rememberScrollState())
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

    Text("Permissions", Modifier.padding(start = 18.dp, top = 14.dp).semantics { heading() },
        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)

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
    SectionDivider()
    SettingRow(
        title = { Text(stringResource(R.string.edition_author)) },
        summary = { Text(stringResource(R.string.edition_description)) }
    )
    SectionDivider()
    Text(
        stringResource(R.string.personal_license),
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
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
