// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import com.kakao.taxi.ui.theme.rememberBriefTheme
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Assignment
import android.Manifest
import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.core.content.ContextCompat
import com.kakao.taxi.data.model.*
import com.kakao.taxi.data.repository.NowBriefRepository
import com.kakao.taxi.data.repository.manualCity
import com.kakao.taxi.data.repository.canShowForecast
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.kakao.taxi.ui.theme.PixelPulseTheme
import kotlinx.coroutines.launch
import kotlinx.coroutines.ensureActive
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalDensity
import com.kakao.taxi.data.repository.DataStoreRepository
import com.kakao.taxi.data.repository.dataStore
import org.koin.android.ext.android.inject
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import com.kakao.taxi.ui.theme.briefBackground
import com.kakao.taxi.ui.theme.briefColors
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.*


// ─── Time of day helpers ───────────────────────────────────────────────
private fun currentHour(): Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)

private enum class TimeOfDay { DAWN, DAY, DUSK, NIGHT }

private fun getTimeOfDay(): TimeOfDay {
    val h = currentHour()
    return when {
        h in 4..7   -> TimeOfDay.DAWN
        h in 8..17  -> TimeOfDay.DAY
        h in 18..20 -> TimeOfDay.DUSK
        else        -> TimeOfDay.NIGHT
    }
}

// ─────────────────────────────────────────────────────────────────────
open class NowBriefActivity : ComponentActivity() {
    private var launchId by mutableIntStateOf(0)
    private var widgetRequest by mutableStateOf<Pair<Int, Int>?>(null)

    private fun acceptWidget(intent: android.content.Intent) {
        val page = intent.getIntExtra(WIDGET_PAGE, -1)
        if (page in widgetPages.indices) widgetRequest = page to ((widgetRequest?.second ?: 0) + 1)
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        launchId++
        acceptWidget(intent)
    }

    private val briefRepository: NowBriefRepository by inject()
    private val preferences: DataStoreRepository by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) acceptWidget(intent)
        setContent {
            val (isDark, isOled) = rememberBriefTheme(
                preferences.darkOverride, preferences.isOledThemeEnabled
            ) ?: return@setContent
            val isNeo  by preferences.isNeoThemeEnabled.collectAsState(initial = false)
            PixelPulseTheme(darkTheme = isDark, isOledTheme = isOled, isNeoTheme = isNeo) {
                BriefAppearance { NowBriefScreen(briefRepository, preferences, isOled, isDark, widgetRequest, launchId) }
                com.kakao.taxi.updates.AutomaticUpdate()
            }
        }
    }
}

@Composable
internal fun BriefCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() < 0.5f
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        color = colors.surfaceContainerHighest,
        contentColor = colors.onSurface,
        border = BorderStroke(0.75.dp, Color.White.copy(alpha = if (dark) 0.10f else 0.90f)),
        shadowElevation = 0.dp,
        content = content
    )
}

@Composable
private fun DetailTitle(title: String, subtitle: String? = null) {
    Column(Modifier.padding(horizontal = 5.dp, vertical = 5.dp)) {
        Text(title, fontSize = 33.sp, lineHeight = 38.sp, letterSpacing = (-0.7).sp,
            fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        if (subtitle != null) Text(subtitle, Modifier.padding(top = 4.dp),
            fontSize = 18.sp, lineHeight = 24.sp, color = MaterialTheme.colorScheme.onSurface)
    }
}

// ─── MAIN SCREEN ──────────────────────────────────────────────────────
internal object BriefPager {
    private val count = widgetPages.size
    val size = 3 * count

    fun page(position: Int) = position % count
    fun middle(page: Int) = count + page
    fun nearest(position: Int, page: Int) =
        (page until size step count).minBy { abs(it - position) }

    // Only the edge-to-edge Today feed pushes the shared header offscreen.
    fun headerOffset(position: Int, fraction: Float): Float {
        val neighbor = if (fraction < 0f) -1 else 1
        return when {
            page(position) == 0 -> neighbor - fraction
            page(position + neighbor) == 0 -> -fraction
            else -> 0f
        }
    }

    // Keep a neighbor on either side without jumping during a drag.
    fun recenter(position: Int) =
        if (position == 0 || position == size - 1) middle(page(position)) else position
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NowBriefScreen(repo: NowBriefRepository, preferences: DataStoreRepository, isOled: Boolean, appDark: Boolean, widgetRequest: Pair<Int, Int>? = null, launchId: Int = 0) {
    val state   by repo.briefState.collectAsState()
    val scope   = rememberCoroutineScope()
    // Start in the middle copy so both ends of the brief have a neighbor.
    val pager = rememberPagerState(initialPage = BriefPager.middle(widgetRequest?.first ?: 0)) { BriefPager.size }
    val currentPage = BriefPager.page(pager.currentPage)
    val saved = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    val context = LocalContext.current
    val isNeo        by preferences.isNeoThemeEnabled.collectAsState(initial = false)
    var articleUrl   by remember { mutableStateOf<String?>(null) }
    var articleTitle by remember { mutableStateOf("") }
    var vitalsAt by remember { mutableLongStateOf(0L) }
    var personalRefresh by remember { mutableIntStateOf(0) }
    fun refreshBrief() {
        if (state.isLoading) return
        personalRefresh++
        scope.launch { repo.refreshAll() }
    }

    var locationPicker by rememberSaveable { mutableStateOf(false) }
    var selectedCity by remember { mutableStateOf(context.manualCity()) }
    var weatherEnabled by remember { mutableStateOf(context.canShowForecast()) }
    if (locationPicker) {
        MaterialTheme(colorScheme = briefColors(appDark, isOled)) {
            WeatherLocationPicker(selectedCity, close = { locationPicker = false }) { city ->
                repo.chooseCity(city)
                selectedCity = city
                weatherEnabled = context.canShowForecast()
                locationPicker = false
                personalRefresh++
                scope.launch { repo.refreshAll() }
            }
        }
    }
    // Never prompt on launch or on return from Settings. Only the explicit device button requests access.
    LifecycleResumeEffect(repo) {
        val enabled = context.canShowForecast()
        val changed = enabled != weatherEnabled
        weatherEnabled = enabled
        val current = repo.briefState.value
        val stale = System.currentTimeMillis() - current.lastUpdated !in 0L until 5 * 60_000L
        val missingOrRevoked = enabled != (current.weatherAt > 0)
        val refresh = current.error != null || stale || missingOrRevoked
        if (changed || (!current.isLoading && refresh && (!locationPicker || current.lastUpdated == 0L))) {
            scope.launch { repo.refreshAll(force = changed || missingOrRevoked) }
        }
        onPauseOrDispose {}
    }
    val locationLabel = selectedCity?.name ?: when {
        !weatherEnabled -> "Choose location"
        state.weather.forecast.isEmpty() -> "Device location"
        state.weather.lastKnown -> "Last known · ${state.weather.cityName}"
        else -> state.weather.cityName
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, repo) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) { kotlinx.coroutines.delay(5 * 60 * 1000L); repo.refreshAll(force = false); repo.refreshQuoteAndMusic() }
        }
    }

    var summary by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var showWelcome by remember { mutableStateOf(!NowBriefPrefs.isWelcomeDone(context)) }
    LaunchedEffect(widgetRequest) {
        widgetRequest?.let { (page, _) ->
            articleUrl = null
            locationPicker = false
            summary = false
            editing = false
            showWelcome = false
            pager.scrollToPage(BriefPager.middle(page))
        }
    }
    LifecycleResumeEffect(context) {
        if (!NowBriefPrefs.isWelcomeDone(context)) {
            showWelcome = true
        }
        onPauseOrDispose {}
    }
    val edition = briefEdition()
    val palette = rememberSamsungPalette(edition, appDark, isOled)
    val layouts = context.getSharedPreferences("feed_layouts", 0)
    var layoutVersion by remember { mutableIntStateOf(0) }
    DisposableEffect(layouts) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> layoutVersion++ }
        layouts.registerOnSharedPreferenceChangeListener(listener)
        onDispose { layouts.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val layout = remember(layoutVersion, edition) { FeedLayout.decode(layouts.getString(edition.name, null), edition) }
    if (editing) MaterialTheme(colorScheme = briefColors(appDark, isOled)) {
        FeedEditor(edition, appDark, isOled, state) { editing = false }
    }
    val view = LocalView.current
    SideEffect {
        val window = (view.context as android.app.Activity).window
        androidx.core.view.WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !appDark
            isAppearanceLightNavigationBars = !appDark
        }
    }
    val motion = LocalBriefMotion.current
    fun navigateTo(index: Int) {
        if (index == 0) summary = false
        scope.launch {
            val target = BriefPager.nearest(pager.currentPage, index)
            if (motion && abs(target - pager.currentPage) == 1) pager.animateScrollToPage(target, animationSpec = tween(BriefControls.duration(260)))
            else pager.scrollToPage(target)
        }
    }
    fun openSettings(destination: String? = null) {
        val intent = Intent(context, com.kakao.taxi.ui.settings.SettingsActivity::class.java)
        if (destination != null) intent.putExtra("settings_dest", destination)
        context.startActivity(intent)
    }
    androidx.activity.compose.BackHandler((summary || currentPage != 0) && articleUrl == null && !editing && !showWelcome) {
        navigateTo(0)
    }
    var previousPage by remember { mutableIntStateOf(currentPage) }
    LaunchedEffect(pager.settledPage) {
        val settled = pager.settledPage
        if (BriefPager.page(settled) != previousPage) view.briefTick()
        previousPage = BriefPager.page(settled)
        if (previousPage != 0) summary = false
        val target = BriefPager.recenter(settled)
        if (target != settled) pager.scrollToPage(target)
    }
    val colors = briefColors(appDark, isOled)
    MaterialTheme(colorScheme = colors) {
        CompositionLocalProvider(LocalContentColor provides colors.onSurface) {
            AnimatedContent(
                targetState = showWelcome,
                transitionSpec = {
                    if (motion) fadeIn(tween(380)) togetherWith fadeOut(tween(260))
                    else EnterTransition.None togetherWith ExitTransition.None
                },
                label = "WelcomeToBrief"
            ) { welcomeVisible ->
                if (welcomeVisible) {
                    NowBriefWelcomeScreen(
                        edition = edition,
                        dark = appDark,
                        oled = isOled,
                        onStart = { showWelcome = false }
                    )
                } else {
                    val opening = rememberBriefOpening(edition, launchId)
                    Scaffold(
                        modifier = Modifier.fillMaxSize().samsungBriefBackdrop(palette, opening),
                        containerColor = Color.Transparent,
                        contentColor = colors.onSurface,
                        contentWindowInsets = WindowInsets(0),
                        topBar = {
                            // Keep the header measured while Today is visible so neighboring
                            // pages get their final top padding even during pager prefetch.
                            Column(
                                Modifier.fillMaxWidth().layout { measurable, constraints ->
                                    val header = measurable.measure(constraints)
                                    layout(header.width, header.height) {
                                        val shift = if (summary) 0f else BriefPager.headerOffset(
                                            pager.currentPage, pager.currentPageOffsetFraction
                                        )
                                        if (abs(shift) < 1f) {
                                            header.placeRelative((shift * header.width).roundToInt(), 0)
                                        }
                                    }
                                }.windowInsetsPadding(
                                    WindowInsets.systemBars.union(WindowInsets.displayCutout)
                                        .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                                )
                            ) {
                                TopHeader(
                                    state.isLoading,
                                    locationLabel,
                                    appDark,
                                    chooseLocation = { locationPicker = true },
                                    onBack = { navigateTo(0) },
                                    onRefresh = ::refreshBrief,
                                    onThemeToggle = { scope.launch { preferences.setDarkOverride(!appDark) } }
                                )
                                val settled = BriefPager.page(pager.settledPage)
                                val detail = if (settled == 0) BriefPager.page(pager.targetPage) else settled
                                val updated = when (detail) {
                                    1 -> state.weatherAt
                                    2 -> state.newsAt
                                    3 -> vitalsAt
                                    else -> 0L
                                }
                                if (!summary || detail != 0) Box(Modifier.padding(horizontal = 18.dp)) {
                                    UpdatedAt(updated, reserveLine = true)
                                }
                            }
                        }
                    ) { headerPadding ->
                        HorizontalPager(
                            state = pager,
                            userScrollEnabled = articleUrl == null && !editing && !locationPicker,
                            modifier = Modifier.fillMaxSize()
                        ) { position ->
                            val page = BriefPager.page(position)
                            val isEdgeToEdgeFeed = page == 0 && !summary
                            Column(
                                Modifier
                                    .fillMaxSize()
                                    .then(
                                        if (isEdgeToEdgeFeed) Modifier
                                        // The header already includes the top inset. Prefetched pages
                                        // must not add it again when the header appears during a swipe.
                                        else Modifier.padding(headerPadding).windowInsetsPadding(
                                            WindowInsets.systemBars.union(WindowInsets.displayCutout)
                                                .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
                                        )
                                    )
                            ) {
                                when (page) {
                                    0 -> {
                                        val content = rememberBriefContent(state, personalRefresh, edition)
                                        if (summary) SummaryTab(state, content, onRefresh = ::refreshBrief, onDetail = ::navigateTo)
                                        else saved.SaveableStateProvider("today") {
                                            DailyBriefFeed(
                                                opening = opening,
                                                state = state,
                                                content = content,
                                                onRefresh = ::refreshBrief,
                                                dark = appDark,
                                                oled = isOled,
                                                weatherEnabled = weatherEnabled,
                                                locationLabel = locationLabel,
                                                chooseLocation = { locationPicker = true },
                                                layout = layout,
                                                edit = { editing = true },
                                                onDetail = { if (it == 0) summary = true else navigateTo(it) },
                                                onArticle = { articleTitle = it.title; articleUrl = it.url },
                                                onOpenSettings = ::openSettings
                                            )
                                        }
                                    }
                                    1 -> WeatherTab(state.weather, state.isLoading && weatherEnabled, weatherEnabled) { locationPicker = true }
                                    2 -> NewsTab(state.news, state.isLoading, onRefresh = ::refreshBrief, onArticleClick = { url ->
                                        articleTitle = state.news.firstOrNull { it.url == url }?.title ?: "Article"
                                        articleUrl = url
                                    })
                                    3 -> VitalsTab(active = currentPage == 3, refresh = personalRefresh) { vitalsAt = it }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    articleUrl?.let { url ->
        ArticleViewer(url, articleTitle, isNeo) { articleUrl = null }
    }
}

// ─── ARTICLE VIEWER ───────────────────────────────────────────────────
@Composable
fun ArticleViewer(url: String, title: String, isNeo: Boolean, onClose: () -> Unit) {
    val context = LocalContext.current
    var loadProgress by remember { mutableStateOf(0f) }
    var isPageLoading by remember { mutableStateOf(true) }
    var pageTitle by remember { mutableStateOf(title) }

    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    DisposableEffect(backDispatcher) {
        val cb = object : OnBackPressedCallback(true) { override fun handleOnBackPressed() { onClose() } }
        backDispatcher?.addCallback(cb); onDispose { cb.remove() }
    }

    Box(Modifier.fillMaxSize().background(Color.Black.copy(0.72f)).clickable { onClose() }) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.82f)
                .align(Alignment.Center)
                .offset(y = (-28).dp)
                .clickable(enabled = false) {}
                .clip(RoundedCornerShape(28.dp))
                .background(
                    if (isNeo) Brush.verticalGradient(listOf(Color(0xFF080E1C), Color(0xFF050A14)))
                    else Brush.verticalGradient(listOf(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.surface))
                )
                .border(
                    1.dp,
                    if (isNeo) Brush.linearGradient(listOf(Color(0xFF22D3EE).copy(0.6f), Color(0xFFA855F7).copy(0.4f)))
                    else Brush.linearGradient(listOf(MaterialTheme.colorScheme.outline.copy(0.35f), MaterialTheme.colorScheme.outline.copy(0.15f))),
                    RoundedCornerShape(28.dp)
                )
        ) {
            Column(Modifier.fillMaxSize()) {
                // Drag handle
                Box(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp), Alignment.Center) {
                    Box(Modifier.width(38.dp).height(4.dp).background(
                        if (isNeo) Color(0xFF22D3EE).copy(0.5f) else MaterialTheme.colorScheme.outline.copy(0.4f),
                        RoundedCornerShape(2.dp)))
                }
                // Header
                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Close btn
                    Box(Modifier.size(34.dp).clip(CircleShape)
                        .background(if (isNeo) Color(0xFF22D3EE).copy(0.12f) else MaterialTheme.colorScheme.surfaceVariant)
                        .border(0.8.dp, if (isNeo) Color(0xFF22D3EE).copy(0.5f) else MaterialTheme.colorScheme.outline.copy(0.3f), CircleShape)
                        .clickable { onClose() }, Alignment.Center) {
                        Icon(Icons.Default.Close, "Close", Modifier.size(18.dp), tint = if (isNeo) Color(0xFF22D3EE) else MaterialTheme.colorScheme.onSurface)
                    }
                    Text(pageTitle.ifBlank { title }, Modifier.weight(1f), fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        color = if (isNeo) Color(0xFFE2E8F0) else MaterialTheme.colorScheme.onSurface, lineHeight = 18.sp)
                    // Open in browser btn
                    Box(Modifier.size(34.dp).clip(CircleShape)
                        .background(if (isNeo) Brush.linearGradient(listOf(Color(0xFF22D3EE).copy(0.2f), Color(0xFFA855F7).copy(0.15f)))
                                    else Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary.copy(0.1f), MaterialTheme.colorScheme.primary.copy(0.1f))))
                        .border(0.8.dp, if (isNeo) Color(0xFF22D3EE).copy(0.6f) else MaterialTheme.colorScheme.outline.copy(0.4f), CircleShape)
                        .clickable { try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: Exception) {} },
                        Alignment.Center) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, "Open in browser", Modifier.size(18.dp), tint = if (isNeo) Color(0xFF22D3EE) else MaterialTheme.colorScheme.primary)
                    }
                }
                // Progress bar
                if (isPageLoading) {
                    Box(Modifier.fillMaxWidth().height(2.dp)
                        .background(if (isNeo) Color(0xFF0F172A) else MaterialTheme.colorScheme.surfaceVariant)) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(loadProgress.coerceIn(0f,1f))
                            .background(if (isNeo) Brush.horizontalGradient(listOf(Color(0xFF22D3EE), Color(0xFFA855F7)))
                                        else Brush.horizontalGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primary))))
                    }
                } else {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(
                        if (isNeo) Brush.horizontalGradient(listOf(Color.Transparent, Color(0xFF22D3EE).copy(0.35f), Color.Transparent))
                        else Brush.horizontalGradient(listOf(Color.Transparent, MaterialTheme.colorScheme.outline.copy(0.25f), Color.Transparent))))
                }
                // WebView
                AndroidView(factory = { ctx ->
                    android.webkit.WebView(ctx).apply {
                        settings.blockNetworkLoads = BriefControls.offline
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.loadWithOverviewMode = true
                        settings.useWideViewPort = true
                        settings.setSupportZoom(true)
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false
                        webViewClient = object : android.webkit.WebViewClient() {
                            override fun onPageStarted(v: android.webkit.WebView, u: String, f: android.graphics.Bitmap?) { isPageLoading = true }
                            override fun onPageFinished(v: android.webkit.WebView, u: String) {
                                isPageLoading = false; pageTitle = v.title?.takeIf { it.isNotBlank() } ?: title
                            }
                            override fun shouldOverrideUrlLoading(v: android.webkit.WebView, r: android.webkit.WebResourceRequest) = false
                        }
                        webChromeClient = object : android.webkit.WebChromeClient() {
                            override fun onProgressChanged(v: android.webkit.WebView, p: Int) {
                                loadProgress = p / 100f; if (p >= 100) isPageLoading = false
                            }
                            override fun onReceivedTitle(v: android.webkit.WebView, t: String?) {
                                pageTitle = t?.takeIf { it.isNotBlank() } ?: title
                            }
                        }
                        loadUrl(url)
                    }
                }, modifier = Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
private fun rememberMinute(): Long {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    return produceState(System.currentTimeMillis(), lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                value = System.currentTimeMillis()
                kotlinx.coroutines.delay(60_000L - value % 60_000L)
            }
        }
    }.value
}

// ─── TOP HEADER ───────────────────────────────────────────────────────
@Composable
private fun TopHeader(isLoading: Boolean, cityName: String, isDark: Boolean, chooseLocation: () -> Unit, onBack: () -> Unit,
                      onRefresh: () -> Unit, onThemeToggle: () -> Unit) {
    val now = Date(rememberMinute())
    val colors = MaterialTheme.colorScheme
    val locale = Locale.getDefault()
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back to brief", tint = colors.onSurface)
        }
        Column(Modifier.weight(1f).clickable(onClickLabel = "Change weather location", onClick = chooseLocation)) {
            Text(SimpleDateFormat("EEE, MMM d  ·  h:mm a", locale).format(now),
                style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.LocationOn, null, Modifier.size(14.dp), tint = colors.onSurfaceVariant)
                Spacer(Modifier.width(3.dp))
                Text(cityName.ifBlank { "Your Location" }, style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        IconButton(onClick = onThemeToggle) {
            Icon(
                painter = painterResource(if (isDark) R.drawable.ic_brief_sun else R.drawable.ic_brief_moon),
                contentDescription = if (isDark) "Switch to light mode" else "Switch to dark mode",
                tint = colors.onSurface
            )
        }
        IconButton(onClick = onRefresh, enabled = !isLoading) {
            if (isLoading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            else Icon(Icons.Default.Refresh, "Refresh", tint = colors.onSurface)
        }
    }
}

@Composable
private fun BriefNavigation(tabs: List<String>, pager: PagerState, select: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val icons = listOf(Icons.Default.Home, Icons.Default.WbSunny, Icons.Default.Newspaper, Icons.Default.Favorite, Icons.Default.MoreHoriz)
    val motion = LocalBriefMotion.current
    val dragging by pager.interactionSource.collectIsDraggedAsState()
    var barPosition by remember(pager) { mutableStateOf<Float?>(null) }
    val onSelect by rememberUpdatedState(select)
    val direction = androidx.compose.ui.platform.LocalLayoutDirection.current
    // Follow the finger directly. On a tap or release, glide to the pager's destination.
    val position by animateFloatAsState(
        targetValue = when {
            !motion -> pager.currentPage.toFloat()
            barPosition != null -> barPosition ?: pager.currentPage.toFloat()
            dragging -> pager.currentPage + pager.currentPageOffsetFraction
            else -> pager.targetPage.toFloat()
        },
        animationSpec = if (!motion || dragging || barPosition != null) snap() else tween(280, easing = FastOutSlowInEasing),
        label = "Navigation pill"
    )
    Box(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
        GlassNavigationTrack(position, tabs.size, motion && (dragging || barPosition != null),
            Modifier.matchParentSize())
        Row(Modifier.fillMaxWidth().padding(5.dp).selectableGroup().pointerInput(pager, tabs.size, direction) {
            detectHorizontalDragGestures(
                onDragCancel = { barPosition = null },
                onDragEnd = {
                    barPosition?.let { onSelect(it.roundToInt()) }
                    barPosition = null
                }
            ) { change, _ ->
                change.consume()
                val index = change.position.x * tabs.size / size.width - .5f
                val logical = if (direction == LayoutDirection.Rtl) tabs.lastIndex - index else index
                barPosition = logical.coerceIn(0f, tabs.lastIndex.toFloat())
            }
        }, verticalAlignment = Alignment.CenterVertically) {
            tabs.forEachIndexed { index, label ->
                val selected = pager.currentPage == index
                val amount = (1f - abs(position - index)).coerceIn(0f, 1f)
                val ink = androidx.compose.ui.graphics.lerp(colors.onSurfaceVariant, colors.onSecondaryContainer, amount)
                Column(Modifier.weight(1f).clip(RoundedCornerShape(28.dp))
                    .selectable(selected, interactionSource = null, indication = null, role = Role.Tab) { select(index) }
                    .padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(icons[index], null, Modifier.size(22.dp).graphicsLayer {
                        scaleX = 1f + .08f * amount
                        scaleY = scaleX
                        translationY = -1.dp.toPx() * amount
                    }, tint = ink)
                    Text(label, fontSize = 12.sp, lineHeight = 17.sp, letterSpacing = 0.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, color = ink)
                }
            }
        }
    }
}

// ─── TAB 1: SUMMARY ───────────────────────────────────────────────────
@Composable
private fun SummaryTab(state: BriefState, content: BriefContent,
                       onRefresh: () -> Unit, onDetail: (Int) -> Unit) {
    if (state.isLoading && state.lastUpdated == 0L && content.personal == null) {
        WarmLoadingScreen("Crafting your brief...")
        return
    }
    val colors = MaterialTheme.colorScheme
    val summary = state.summary
    val entrance = rememberBriefEntrance(content.edition, content.ready)
    LazyColumn(Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 22.dp, end = 22.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(27.dp)) {
        item {
            Column { BriefOpening(state, content, entrance, onDetail) }
        }
        if (summary.daySummary.isNotBlank()) item {
            Column(entrance.card(360)) {
                UpdatedAt(state.summaryAt, colors.onSurface)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (summary.generated != null) GeminiSparkle(colors.primary, 21.dp)
                    SummaryCaption("Your ", "daily summary")
                }
                BriefCard(Modifier.fillMaxWidth()) {
                    Box(Modifier.padding(18.dp)) { SummaryText(summary.daySummary) }
                }
            }
        }
        if (state.weather.forecast.isNotEmpty())
            item { Column(entrance.card(460)) { SummaryWeatherInsightCard(state.weather) { onDetail(1) } } }
        if (summary.newsSummary.isNotBlank()) item {
            Column(entrance.card(550)) {
                SummaryCaption("Catch up on ", "today’s news")
                Card(
                    onClick = { onDetail(2) },
                    shape = RoundedCornerShape(24.dp),
                    elevation = CardDefaults.cardElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        val stories = summary.newsSummary.split(" Also: ", limit = 2)
                        stories.forEachIndexed { i, story ->
                            if (i > 0) HorizontalDivider(color = colors.onSurface.copy(alpha = 0.1f))
                            val headline = story.removePrefix("Today's top story: ")
                            val source = state.news.firstOrNull { it.title.startsWith(headline.trimEnd('.')) }
                            if (source != null) {
                                Text(source.source, style = MaterialTheme.typography.labelMedium,
                                    color = colors.primary, fontWeight = FontWeight.SemiBold)
                            }
                            Text(if (source != null) source.title else story, fontSize = 16.sp,
                                lineHeight = 22.sp, letterSpacing = 0.sp, color = colors.onSurface,
                                fontWeight = if (i == 0) FontWeight.Medium else FontWeight.Normal)
                        }
                    }
                }
            }
        }
        item { Column(entrance.card(640)) { SummaryVitalsDigestCard { onDetail(3) } } }
        if (state.summary.quote.isNotBlank())
            item { Column(entrance.card(730)) { QuoteCard(state.summary.quote) } }

        val focus = state.summary.focus
        if (focus != null && focus.goal.isNotBlank()) item {
            Card(
                shape = RoundedCornerShape(24.dp),
                elevation = CardDefaults.cardElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Today’s focus", fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.sp, color = MaterialTheme.colorScheme.primary)
                    Text(focus.goal, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface)
                    if (focus.steps.isNotBlank()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                        focus.steps.split(".").map { it.trim() }.filter { it.isNotBlank() }
                            .forEachIndexed { i, step ->
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("${i+1}.", fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
                                    Text(step, fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f))
                                }
                            }
                    }
                }
            }
        }

        if (state.weather.airQualityLabel.isNotBlank()) item {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(50.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AirQualityDot(state.weather.airQualityLabel)
                Text("Air: ${state.weather.airQualityLabel}  |  Rise ${state.weather.sunrise}  Set ${state.weather.sunset}",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            }
        }
        if (state.summary.music != null) item { MusicCard(state.summary.music) }
        if (state.summary.tips.isNotEmpty()) item { DailyTipsSection(state.summary.tips) }
        if (state.error != null) item { ErrorCard(state.error, onRefresh) }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun SummaryCaption(start: String, emphasis: String) {
    val primary = MaterialTheme.colorScheme.primary
    Text(androidx.compose.ui.text.buildAnnotatedString {
        append(start)
        pushStyle(androidx.compose.ui.text.SpanStyle(color = primary, fontWeight = FontWeight.Medium))
        append(emphasis)
        pop()
    }, Modifier.padding(start = 5.dp, end = 5.dp, bottom = 11.dp),
        fontSize = 18.sp, lineHeight = 23.sp, letterSpacing = 0.sp,
        color = MaterialTheme.colorScheme.onSurface)
}

@Composable
private fun SummaryText(text: String) {
    Text(text, fontSize = 15.sp, lineHeight = 22.sp, letterSpacing = 0.sp,
        color = MaterialTheme.colorScheme.onSurface)
}

// ── Summary tab: Weather Insight card ────────────────────────────────────────
@Composable
private fun SummaryWeatherInsightCard(weather: WeatherData, open: () -> Unit) {
    val insight by produceState("", weather) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            buildWeatherInsight(weather)
        }
    }
    Column {
        SummaryCaption("Weather in ", weather.cityName)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF3179CC), Color(0xFF2667AF))))
            .clickable(onClick = open).padding(vertical = 16.dp)) {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                WeatherAnimIcon(weather.condition, Modifier.size(48.dp))
                Spacer(Modifier.width(8.dp))
                Text("${weather.temperature.roundToInt()}°", Modifier.weight(1f), color = Color.White,
                    fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Medium)
                Column(Modifier.weight(1.4f), horizontalAlignment = Alignment.End) {
                    Text(weather.condition, color = Color.White, fontSize = 15.sp, textAlign = TextAlign.End)
                    if (weather.high != null && weather.low != null)
                        Text("↑${weather.high}°   ↓${weather.low}°", fontSize = 14.sp, color = Color.White)
                }
            }
            if (weather.forecast.isNotEmpty()) {
                Spacer(Modifier.height(15.dp))
                HourlyStrip(weather)
            }
            if (insight.isNotBlank()) {
                HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 13.dp), color = Color.White.copy(.3f))
                Text(insight, Modifier.padding(horizontal = 17.dp),
                    color = Color.White, fontSize = 14.sp, lineHeight = 20.sp)
            }
        }
    }
}

// ── Summary tab: Vitals digest card ──────────────────────────────────────────
@Composable
private fun SummaryVitalsDigestCard(open: () -> Unit) {
    val context = LocalContext.current
    val hasActivity = remember {
        androidx.core.content.ContextCompat.checkSelfPermission(
            context, android.Manifest.permission.ACTIVITY_RECOGNITION
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }
    val stepCount = if (hasActivity) rememberStepCount() else -1
    val (totalScreenMin, _) = remember {
        if (hasUsageAccess(context)) getScreenTimeToday(context) else Pair(0L, emptyList<AppUsage>())
    }
    val caloriesBurned = if (stepCount > 0) (stepCount * 0.04f).toInt() else 0
    val distanceKm     = if (stepCount > 0) "%.1f".format(stepCount * 0.00078f) else "--"
    val scrH = totalScreenMin / 60; val scrM = totalScreenMin % 60
    val screenStr = if (totalScreenMin > 0)
        (if (scrH > 0) "${scrH}h ${scrM}m" else "${scrM}m") else "--"

    Column {
        SummaryCaption("Your ", "vitals at a glance")
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(onClick = open).padding(horizontal = 10.dp, vertical = 19.dp)) {
            val stats = listOf(
                Triple(Icons.AutoMirrored.Filled.DirectionsWalk, if (stepCount > 0) "$stepCount" else "--", "steps"),
                Triple(Icons.Default.LocalFireDepartment, if (stepCount > 0) "$caloriesBurned" else "--", "kcal"),
                Triple(Icons.Default.LocationOn, distanceKm, "km"),
                Triple(Icons.Default.PhoneAndroid, screenStr, "screen")
            )
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val columns = if (maxWidth < 280.dp || LocalDensity.current.fontScale > 1.1f) 2 else 4
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    stats.chunked(columns).forEach { group ->
                        Row(Modifier.fillMaxWidth()) {
                            group.forEach { (icon, value, label) ->
                                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Icon(icon, null, Modifier.size(21.dp), tint = MaterialTheme.colorScheme.primary)
                                    Text(value, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
                                    Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun QuoteCard(quote: String) {
    val parts = quote.split(" \u2014 ", " - ", "\u2014", "\u2013").map { it.trim() }
    val quoteText   = if (parts.size >= 2) "\"${parts[0]}\"" else "\"$quote\""
    val attribution = if (parts.size >= 2) "\u2014 ${parts[1]}" else ""
    Card(shape = RoundedCornerShape(26.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text(quoteText, fontSize = 16.sp, fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 24.sp,
                textAlign = TextAlign.Center, fontStyle = FontStyle.Italic)
            if (attribution.isNotBlank())
                Text(attribution, fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun MusicCard(music: MusicRecommendation) {
    val tags = music.mood.split(" \u00b7 ", " / ", ", ").map { it.trim() }.filter { it.isNotBlank() }
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Music for your mood", fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary, letterSpacing = 0.sp)
        Card(shape = RoundedCornerShape(26.dp), modifier = Modifier.fillMaxWidth().clickable {
                val q = Uri.encode("${music.title} ${music.artist}")
                try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://open.spotify.com/search/$q"))) } catch (_: Exception) {}
            }) {
            Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(52.dp).background(
                    Brush.radialGradient(listOf(MaterialTheme.colorScheme.tertiary, MaterialTheme.colorScheme.primary)),
                    RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.MusicNote, null, tint = Color.White, modifier = Modifier.size(24.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(music.title, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(music.artist, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (music.reason.isNotBlank())
                        Text(music.reason, fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        tags.take(2).forEach { tag ->
                            Box(Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), RoundedCornerShape(50))
                                .padding(horizontal = 10.dp, vertical = 3.dp)) {
                                Text(tag, fontSize = 11.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                Icon(Icons.Filled.PlayArrow, "Open in Spotify",
                    tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
            }
        }
    }
}

@Composable
fun DailyTipsSection(tips: List<String>) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
        .background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Daily tips", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
        tips.forEachIndexed { index, tip ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(0.1f))
            SummaryText(tip)
        }
    }
}

@Composable
fun ErrorCard(error: String, onRetry: () -> Unit) {
    Card(shape = RoundedCornerShape(26.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Couldn't load data", fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.error)
            Text(error, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onRetry) { Text("Retry", color = MaterialTheme.colorScheme.primary) }
        }
    }
}

// WEATHER ANIMATED ICON
// ═══════════════════════════════════════════════════════════════════════

private fun weatherIconType(condition: String): String {
    val c = condition.lowercase()
    return when {
        "thunder" in c || "storm" in c -> "storm"
        "snow" in c -> "snow"
        "fog" in c || "mist" in c || "haze" in c -> "fog"
        "rain" in c || "drizzle" in c || "shower" in c -> "rain"
        "cloud" in c || "overcast" in c -> "cloudy"
        else -> "clear"
    }
}

@Composable
fun WeatherAnimIcon(condition: String, modifier: Modifier = Modifier) {
    val type = remember(condition) { weatherIconType(condition) }
    val tod  = remember { getTimeOfDay() }
    // At night, "clear" becomes a moon scene, "cloudy" becomes night-cloud
    val effectiveType = when {
        type == "clear"  && (tod == TimeOfDay.NIGHT || tod == TimeOfDay.DUSK) -> "clear_night"
        type == "cloudy" && (tod == TimeOfDay.NIGHT || tod == TimeOfDay.DUSK) -> "cloudy_night"
        else -> type
    }
    val inf = if (LocalBriefMotion.current) rememberInfiniteTransition(label = "wicon") else null

    // shared timers
    val rot     by (inf?.animateFloat(0f, 360f,   infiniteRepeatable(tween(8000,  easing = LinearEasing)),            "rot") ?: remember { mutableFloatStateOf(0f) })
    val pulse   by (inf?.animateFloat(0.92f, 1f,  infiniteRepeatable(tween(1200,  easing = FastOutSlowInEasing), RepeatMode.Reverse), "pulse") ?: remember { mutableFloatStateOf(0.92f) })
    val drop    by (inf?.animateFloat(0f, 1f,     infiniteRepeatable(tween(1100,  easing = LinearEasing)),            "drop") ?: remember { mutableFloatStateOf(0f) })
    val flash   by (inf?.animateFloat(0f, 1f,     infiniteRepeatable(tween(2400,  easing = LinearEasing)),            "flash") ?: remember { mutableFloatStateOf(0f) })
    val drift   by (inf?.animateFloat(0f, 1f,     infiniteRepeatable(tween(3000,  easing = LinearEasing)),            "drift") ?: remember { mutableFloatStateOf(0f) })
    val twinkle by (inf?.animateFloat(0f, 1f,     infiniteRepeatable(tween(900,   easing = FastOutSlowInEasing), RepeatMode.Reverse), "twinkle") ?: remember { mutableFloatStateOf(0f) })

    // Stable random star positions for clear_night — must be outside Canvas
    val nightStars = remember { (0..18).map { Triple((Math.random()).toFloat(), (Math.random()).toFloat(), Math.random().toFloat()) } }

    // One vector viewport keeps the 46/48 dp versions and their fine strokes
    // proportional at any display density. The canvas draws at device resolution.
    val w = 120f
    val h = w
    val cx = w / 2f
    val cy = h / 2f
    val r = w * .28f
    val moon = if (effectiveType == "clear_night" || effectiveType == "cloudy_night") {
        remember(effectiveType) {
            val clear = effectiveType == "clear_night"
            val center = if (clear) Offset(cx, cy) else Offset(cx - r * .25f, cy - r * .35f)
            val radius = if (clear) r * .85f else r * .55f
            val inset = center + Offset(if (clear) .34f else .32f, -.16f) * radius
            Path.combine(
                PathOperation.Difference,
                Path().apply { addOval(Rect(center, radius)) },
                Path().apply { addOval(Rect(inset, radius * .8f)) }
            )
        }
    } else null
    val drawIcon: DrawScope.() -> Unit = {
        when (effectiveType) {

            // ── CLEAR NIGHT: crescent moon + twinkling stars ───────────
            "clear_night" -> {
                nightStars.forEachIndexed { i, (sx, sy, ph) ->
                    val alpha = ((sin(twinkle * PI * 2 + ph * PI * 2) + 1) / 2 * 0.85f + 0.15f).toFloat()
                    drawCircle(Color.White.copy(alpha), if (i % 5 == 0) 2.8f else 1.4f, Offset(sx * w, sy * h))
                    if (i % 5 == 0) {
                        val fa = alpha * 0.3f
                        drawLine(Color.White.copy(fa), Offset(sx*w-5f, sy*h), Offset(sx*w+5f, sy*h), 1f)
                        drawLine(Color.White.copy(fa), Offset(sx*w, sy*h-5f), Offset(sx*w, sy*h+5f), 1f)
                    }
                }
                val moonR = r * 0.85f
                drawCircle(Brush.radialGradient(listOf(Color(0x50D0D8FF), Color.Transparent),
                    Offset(cx,cy), moonR*2.2f), moonR*2.2f, Offset(cx, cy))
                drawPath(
                    requireNotNull(moon),
                    Brush.linearGradient(
                        listOf(Color(0xFFEEF2FF), Color(0xFFCDD5F8)),
                        Offset(cx - moonR, cy - moonR),
                        Offset(cx + moonR, cy + moonR)
                    )
                )
                drawCircle(Color(0xFFB8C4EE).copy(alpha=0.38f), moonR*0.13f, Offset(cx - moonR*0.32f, cy + moonR*0.20f))
                drawCircle(Color(0xFFB8C4EE).copy(alpha=0.22f), moonR*0.08f, Offset(cx - moonR*0.18f, cy - moonR*0.34f))
            }

            // ── CLOUDY NIGHT ──────────────────────────────────────────
            "cloudy_night" -> {
                val moonCx = cx - r*0.25f; val moonCy = cy - r*0.35f; val mr = r*0.55f
                drawCircle(Color(0xFFD0D8FF).copy(0.15f), mr*2f, Offset(moonCx, moonCy))
                drawPath(requireNotNull(moon), Color(0xFFDCE2FA))
                val cldCx = cx+r*0.18f; val cldCy = cy+r*0.22f; val cr = r*0.52f
                val nc = Color(0xFF6B7A8D)
                drawCircle(nc, cr,         Offset(cldCx, cldCy))
                drawCircle(nc, cr*0.75f,   Offset(cldCx-cr*1.1f, cldCy+cr*0.3f))
                drawCircle(nc, cr*0.65f,   Offset(cldCx+cr*0.9f, cldCy+cr*0.3f))
                drawCircle(nc, cr*0.85f,   Offset(cldCx+cr*0.4f, cldCy-cr*0.2f))
            }

            // ── CLEAR: pulsing sun + 8 rotating rays + two glow rings ─────
            "clear" -> {
                val glowR = r * 2.2f * pulse
                // outer glow ring
                drawCircle(Brush.radialGradient(listOf(Color(0x40FFC107), Color.Transparent),
                    Offset(cx,cy), glowR), glowR, Offset(cx, cy))
                // inner glow
                drawCircle(Brush.radialGradient(listOf(Color(0x80FFD54F), Color.Transparent),
                    Offset(cx,cy), r*1.4f), r*1.4f, Offset(cx, cy))
                // 8 rays
                rotate(rot, Offset(cx, cy)) {
                    repeat(8) { i ->
                        val a = (i * 45.0) * PI / 180.0
                        val r1 = r * 1.25f; val r2 = r * 1.75f
                        val sx = (cx + r1 * cos(a)).toFloat(); val sy = (cy + r1 * sin(a)).toFloat()
                        val ex = (cx + r2 * cos(a)).toFloat(); val ey = (cy + r2 * sin(a)).toFloat()
                        drawLine(Color(0xFFFFC107), Offset(sx,sy), Offset(ex,ey),
                            strokeWidth = if (i % 2 == 0) 4f else 2.5f, cap = StrokeCap.Round)
                    }
                }
                // disc
                drawCircle(Color(0xFFFFC107), r * pulse, Offset(cx, cy))
                drawCircle(Color(0xFFFFE082), r * 0.6f * pulse, Offset(cx, cy))
            }

            // ── PARTLY CLOUDY: slow sun behind a cloud ─────────────────
            "cloudy" -> {
                val sunCx = cx - r * 0.3f; val sunCy = cy - r * 0.3f
                rotate(rot * 0.3f, Offset(sunCx, sunCy)) {
                    repeat(6) { i ->
                        val a = (i * 60.0) * PI / 180.0
                        val r1 = r * 0.9f; val r2 = r * 1.3f
                        drawLine(Color(0xAAFFC107),
                            Offset((sunCx + r1*cos(a)).toFloat(), (sunCy + r1*sin(a)).toFloat()),
                            Offset((sunCx + r2*cos(a)).toFloat(), (sunCy + r2*sin(a)).toFloat()),
                            strokeWidth = 3f, cap = StrokeCap.Round)
                    }
                }
                drawCircle(Color(0xFFFFC107), r * 0.7f, Offset(sunCx, sunCy))
                // cloud body
                val cldCx = cx + r * 0.15f; val cldCy = cy + r * 0.2f; val cr = r * 0.55f
                drawCircle(Color(0xFFE0E0E0), cr,        Offset(cldCx,           cldCy))
                drawCircle(Color(0xFFE0E0E0), cr * 0.75f, Offset(cldCx - cr*1.1f, cldCy + cr*0.3f))
                drawCircle(Color(0xFFE0E0E0), cr * 0.65f, Offset(cldCx + cr*0.9f, cldCy + cr*0.3f))
                drawCircle(Color(0xFFE0E0E0), cr * 0.85f, Offset(cldCx + cr*0.4f, cldCy - cr*0.2f))
            }

            // ── RAIN: grey cloud + 5 staggered falling drops ──────────
            "rain" -> {
                val cr = r * 0.52f; val cldCx = cx; val cldCy = cy - r * 0.3f
                drawCircle(Color(0xFF90A4AE), cr,         Offset(cldCx,            cldCy))
                drawCircle(Color(0xFF90A4AE), cr * 0.75f, Offset(cldCx - cr*1.1f,  cldCy + cr*0.3f))
                drawCircle(Color(0xFF90A4AE), cr * 0.65f, Offset(cldCx + cr*0.9f,  cldCy + cr*0.3f))
                drawCircle(Color(0xFF90A4AE), cr * 0.80f, Offset(cldCx + cr*0.35f, cldCy - cr*0.2f))
                // 5 rain drops with offset phases
                val drops = listOf(
                    Pair(-cr*1.0f, 0.00f), Pair(-cr*0.4f, 0.20f), Pair(cr*0.2f, 0.45f),
                    Pair(cr*0.8f,  0.65f), Pair(-cr*0.7f, 0.80f)
                )
                drops.forEach { (dx, phase) ->
                    val t = ((drop + phase) % 1f)
                    val startY = cldCy + cr * 0.8f
                    val endY   = cldCy + cr * 0.8f + r * 1.1f
                    val dropY  = startY + (endY - startY) * t
                    val alpha  = if (t < 0.8f) 1f else (1f - t) / 0.2f
                    drawLine(Color(0xFF42A5F5).copy(alpha = alpha * 0.9f),
                        Offset(cx + dx, dropY - r * 0.15f), Offset(cx + dx, dropY),
                        strokeWidth = 3.5f, cap = StrokeCap.Round)
                }
            }

            // ── STORM: menacing dark cloud + thick forked bolt + rain ──
            "storm" -> {
                val cr = r * 0.54f; val cldCx = cx; val cldCy = cy - r * 0.22f

                // Dark threatening cloud with depth layers
                drawCircle(Color(0xFF37474F), cr * 1.05f, Offset(cldCx, cldCy))
                drawCircle(Color(0xFF455A64), cr * 0.80f, Offset(cldCx - cr*1.05f, cldCy + cr*0.28f))
                drawCircle(Color(0xFF37474F), cr * 0.70f, Offset(cldCx + cr*0.90f, cldCy + cr*0.28f))
                drawCircle(Color(0xFF546E7A), cr * 0.88f, Offset(cldCx + cr*0.38f, cldCy - cr*0.22f))
                // inner dark highlight
                drawCircle(Color(0xFF263238), cr * 0.55f, Offset(cldCx - cr*0.1f, cldCy + cr*0.05f))

                // Screen flash glow when bolt fires
                val boltOn = flash < 0.12f || (flash > 0.18f && flash < 0.26f)

                // Main bolt path — define early so flash glow can use bBot position
                val bTop  = Offset(cx + r*0.08f,  cldCy + cr * 0.55f)
                val bMid1 = Offset(cx - r*0.28f,  cldCy + cr * 0.55f + r * 0.38f)
                val bMid2 = Offset(cx + r*0.18f,  cldCy + cr * 0.55f + r * 0.60f)
                val bBot  = Offset(cx - r*0.12f,  cldCy + cr * 0.55f + r * 1.05f)
                val forkEnd = Offset(cx + r*0.55f, cldCy + cr * 0.55f + r * 0.95f)
                val boltMidY = (bTop.y + bBot.y) / 2f

                if (boltOn) {
                    // Atmospheric radial glow centered on bolt midpoint — NO rectangle
                    val flashCenter = Offset(cx, boltMidY)
                    drawCircle(
                        Brush.radialGradient(
                            listOf(Color(0x55FFFF88), Color(0x22FFEE44), Color.Transparent),
                            center = flashCenter,
                            radius = w * 0.75f
                        ),
                        radius = w * 0.75f,
                        center = flashCenter
                    )
                    // Bright core flash right at bolt
                    drawCircle(Color(0x30FFFFFF), w * 0.35f, flashCenter)
                }

                val boltAlpha = if (boltOn) 1f else 0.08f

                // Outer glow (wide, soft)
                if (boltOn) {
                    val glowPaint = Color(0x80FFEE00)
                    listOf(
                        bTop to bMid1, bMid1 to bMid2, bMid2 to bBot
                    ).forEach { (a, b) -> drawLine(glowPaint, a, b, strokeWidth = 22f, cap = StrokeCap.Round) }
                    drawLine(Color(0x50FFEE00), bMid2, forkEnd, strokeWidth = 14f, cap = StrokeCap.Round)
                }

                // Mid glow (medium)
                if (boltOn) {
                    val mgPaint = Color(0xAAFFFF55)
                    listOf(bTop to bMid1, bMid1 to bMid2, bMid2 to bBot).forEach { (a, b) ->
                        drawLine(mgPaint, a, b, strokeWidth = 12f, cap = StrokeCap.Round)
                    }
                }

                // Core bright bolt
                val coreColor = Color(0xFFFFEE00).copy(alpha = boltAlpha)
                listOf(bTop to bMid1, bMid1 to bMid2, bMid2 to bBot).forEach { (a, b) ->
                    drawLine(coreColor, a, b, strokeWidth = 6f, cap = StrokeCap.Round)
                }
                // White hot center
                val hotColor = Color.White.copy(alpha = boltAlpha * 0.9f)
                listOf(bTop to bMid1, bMid1 to bMid2, bMid2 to bBot).forEach { (a, b) ->
                    drawLine(hotColor, a, b, strokeWidth = 2.5f, cap = StrokeCap.Round)
                }
                // Fork branch (slightly thinner)
                drawLine(Color(0xFFFFEE00).copy(alpha = boltAlpha * 0.8f), bMid2, forkEnd, strokeWidth = 4f, cap = StrokeCap.Round)
                drawLine(Color.White.copy(alpha = boltAlpha * 0.7f), bMid2, forkEnd, strokeWidth = 1.8f, cap = StrokeCap.Round)

                // Rain drops under cloud
                val rainDrops = listOf(
                    Pair(-cr*1.0f, 0.00f), Pair(-cr*0.4f, 0.18f), Pair(cr*0.6f, 0.40f),
                    Pair(cr*1.0f,  0.60f), Pair(-cr*0.65f, 0.78f), Pair(cr*0.25f, 0.88f)
                )
                rainDrops.forEach { (dx, phase) ->
                    val t     = ((drop + phase) % 1f)
                    val startY = cldCy + cr * 0.75f
                    val dropY  = startY + (r * 1.2f) * t
                    val alpha  = if (t < 0.75f) 0.75f else (1f - t) / 0.25f * 0.75f
                    drawLine(Color(0xFF78C0E0).copy(alpha = alpha),
                        Offset(cx + dx, dropY - r * 0.16f), Offset(cx + dx, dropY),
                        strokeWidth = 3f, cap = StrokeCap.Round)
                }
            }

            // ── SNOW: blue-grey cloud + 5 drifting snowflakes ──────────
            "snow" -> {
                val cr = r * 0.50f; val cldCx = cx; val cldCy = cy - r * 0.30f
                drawCircle(Color(0xFFB0BEC5), cr,         Offset(cldCx,            cldCy))
                drawCircle(Color(0xFFB0BEC5), cr * 0.75f, Offset(cldCx - cr*1.1f,  cldCy + cr*0.3f))
                drawCircle(Color(0xFFB0BEC5), cr * 0.65f, Offset(cldCx + cr*0.9f,  cldCy + cr*0.3f))
                drawCircle(Color(0xFFB0BEC5), cr * 0.80f, Offset(cldCx + cr*0.35f, cldCy - cr*0.2f))
                // snowflakes
                val flakes = listOf(
                    Triple(-cr*0.9f, 0.00f, 0.0f), Triple(-cr*0.2f, 0.22f, 30f),
                    Triple(cr*0.5f,  0.45f, 60f),  Triple(cr*1.0f,  0.68f, 15f),
                    Triple(-cr*0.5f, 0.80f, 45f)
                )
                flakes.forEach { (dx, phase, extraRot) ->
                    val t     = ((drift + phase) % 1f)
                    val startY = cldCy + cr * 0.9f
                    val flakeY = startY + (r * 1.2f) * t
                    val flakeX = cx + dx + sin(t * PI * 2 + phase * PI).toFloat() * r * 0.15f
                    val alpha  = if (t < 0.75f) 1f else (1f - t) / 0.25f
                    rotate(rot * 0.5f + extraRot, Offset(flakeX, flakeY)) {
                        repeat(3) { arm ->
                            val a = (arm * 60.0) * PI / 180.0
                            val sr = r * 0.13f
                            drawLine(Color(0xFFB3E5FC).copy(alpha = alpha),
                                Offset((flakeX - sr*cos(a)).toFloat(), (flakeY - sr*sin(a)).toFloat()),
                                Offset((flakeX + sr*cos(a)).toFloat(), (flakeY + sr*sin(a)).toFloat()),
                                strokeWidth = 3f, cap = StrokeCap.Round)
                        }
                        drawCircle(Color(0xFFE1F5FE).copy(alpha = alpha), r*0.055f, Offset(flakeX, flakeY))
                    }
                }
            }

            // ── FOG: 4 drifting horizontal bands ───────────────────────
            "fog" -> {
                val bands = listOf(
                    Triple(0.25f, 0.00f, 0.80f), Triple(0.42f, 0.25f, 0.90f),
                    Triple(0.58f, 0.50f, 0.75f), Triple(0.73f, 0.75f, 0.85f)
                )
                bands.forEach { (relY, phase, widthFrac) ->
                    val t      = ((drift + phase) % 1f)
                    val shiftX = (t - 0.5f) * w * 0.35f
                    val bandY  = h * relY
                    val bw     = w * widthFrac
                    val alpha  = 0.55f + 0.25f * sin(t * PI * 2 + phase * PI * 2).toFloat()
                    drawRoundRect(
                        color     = Color(0xFFB0BEC5).copy(alpha = alpha),
                        topLeft   = Offset(cx - bw/2f + shiftX, bandY - h*0.035f),
                        size      = Size(bw, h * 0.07f),
                        cornerRadius = CornerRadius(100f)
                    )
                }
            }
        }

        // subtle twinkle sparkles for clear sky
        if (type == "clear") {
            val sparkles = listOf(Pair(r*1.6f, -r*0.8f), Pair(-r*1.5f, r*0.4f), Pair(r*0.2f, -r*1.4f))
            sparkles.forEachIndexed { i, (dx, dy) ->
                val alpha = ((sin(twinkle * PI * 2 + i * 1.2) + 1) / 2 * 0.8f).toFloat().coerceIn(0f, 1f)
                drawCircle(Color.White.copy(alpha = alpha), 3f, Offset(cx + dx, cy + dy))
            }
        }
    }
    Canvas(modifier) {
        if (size.isEmpty()) return@Canvas
        val factor = size.minDimension / w
        withTransform({
            translate((size.width - w * factor) / 2, (size.height - h * factor) / 2)
            scale(factor, factor, Offset.Zero)
        }, drawIcon)
    }
}

// ═══════════════════════════════════════════════════════════════════════
// SUN ARC CARD  (full replacement)
// ═══════════════════════════════════════════════════════════════════════

@Composable
private fun SunArcCard(weather: WeatherData) {
    val sunrise = weather.sunrise
    val sunset = weather.sunset
    val position = weather.sunPosition(rememberMinute()) ?: run {
        Text("Sunrise $sunrise · Sunset $sunset")
        return
    }
    val isNight = position.night
    val label = position.label
    val animProg by animateFloatAsState(position.progress,
        if (LocalBriefMotion.current) tween(1400, easing = FastOutSlowInEasing) else snap(), label = "arcP")

    val inf = if (LocalBriefMotion.current) rememberInfiniteTransition(label = "arcInf") else null
    val sparkle by (inf?.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing)), "sparkle") ?: remember { mutableFloatStateOf(0f) })
    val glowPulse by (inf?.animateFloat(0.85f, 1f, infiniteRepeatable(tween(1200, easing = FastOutSlowInEasing), RepeatMode.Reverse), "glow") ?: remember { mutableFloatStateOf(0.85f) })
    val starTwink by (inf?.animateFloat(0f, 1f, infiniteRepeatable(tween(800,  easing = FastOutSlowInEasing), RepeatMode.Reverse), "st") ?: remember { mutableFloatStateOf(0f) })

    // Night sky stars (stable random positions)
    val stars = remember { (0..18).map { Triple((Math.random()).toFloat(), (Math.random()*0.7f).toFloat(), Math.random().toFloat()) } }

    val bgTop    = if (isNight) Color(0xFF000008) else Color(0xFFE3F2FD)
    val bgBot    = if (isNight) Color(0xFF060F2A) else Color(0xFFFFF8E1)
    val bodyCol  = if (isNight) Color(0xFFEEF2FF) else Color(0xFFFFC107)
    val glowCol  = if (isNight) Color(0x60B0C8FF) else Color(0x80FFD54F)
    val trackCol = if (isNight) Color(0x40FFFFFF) else Color(0x30FFA726)
    val fillCol  = if (isNight) Color(0x50B0C8FF) else Color(0xAAFFC107)

    val halo = remember(glowCol) {
        Brush.radialGradient(listOf(glowCol, Color.Transparent), Offset.Zero, 1f)
    }

    BriefCard(
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(bgTop, bgBot)), RoundedCornerShape(24.dp))
                .padding(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // ── Arc canvas ───────────────────────────────────────────
                Canvas(modifier = Modifier.fillMaxWidth().height(130.dp)) {
                    val w = size.width; val h = size.height
                    // The 130 dp illustration was drawn on a 390-unit grid.
                    // Fit the halo at noon even on a wide screen or in landscape.
                    if (size.isEmpty()) return@Canvas
                    val unit = h / 390f
                    val arcCx = w / 2f
                    val arcBaseline = h - 12f * unit
                    val arcR = (arcCx - 36f * unit).coerceAtLeast(0f)
                    val radiusY = minOf(arcR, arcBaseline - 28f * 2.2f * unit)
                    val topLeft = Offset(arcCx - arcR, arcBaseline - radiusY)
                    val arcSz = Size(arcR * 2, radiusY * 2)

                    // Night stars
                    if (isNight) {
                        stars.forEach { (sx, sy, ph) ->
                            val a = ((sin(starTwink * PI * 2 + ph * PI * 2) + 1) / 2 * 0.75f + 0.25f).toFloat()
                            drawCircle(Color.White.copy(alpha = a), (if (ph > 0.7f) 2.5f else 1.5f) * unit,
                                Offset(sx * w, sy * h * 0.85f))
                        }
                    }

                    // Track arc
                    drawArc(trackCol, 180f, 180f, false, topLeft, arcSz,
                        style = Stroke(3f * unit, cap = StrokeCap.Round))

                    // Filled arc up to progress
                    if (animProg > 0f)
                        drawArc(fillCol, 180f, animProg * 180f, false, topLeft, arcSz,
                            style = Stroke(5f * unit, cap = StrokeCap.Round))

                    // Sun/moon body position on arc
                    val arcAngle = PI + animProg * PI
                    val bx = (arcCx + arcR * cos(arcAngle)).toFloat()
                    val by = (arcBaseline + radiusY * sin(arcAngle)).toFloat()

                    // Outer glow halo
                    val gr = 28f * unit * glowPulse
                    withTransform({
                        translate(bx, by)
                        scale(gr * 2.2f, gr * 2.2f, Offset.Zero)
                    }) {
                        drawCircle(halo, 1f, Offset.Zero)
                    }

                    // Body
                    drawCircle(bodyCol, gr * 0.72f, Offset(bx, by))
                    if (!isNight) {
                        // inner bright spot
                        drawCircle(Color(0xFFFFECB3), gr * 0.38f, Offset(bx, by))
                    } else {
                        // crescent shadow
                        drawCircle(Color(0xFF000008), gr * 0.70f, Offset(bx + gr*0.28f, by - gr*0.14f))
                    }

                    // Shimmer sparkles around sun (day only)
                    if (!isNight) {
                        repeat(5) { i ->
                            val sp = (sparkle + i * 0.2f) % 1f
                            val sa = (sp * PI * 2 + i * 0.8).toFloat()
                            val sd = gr * (1.4f + sp * 0.8f)
                            val sx2 = bx + sd * cos(sa.toDouble()).toFloat()
                            val sy2 = by + sd * sin(sa.toDouble()).toFloat()
                            val salpha = (1f - sp).coerceIn(0f, 1f) * 0.7f
                            drawCircle(Color(0xFFFFEE58).copy(alpha = salpha), 3.5f * unit, Offset(sx2, sy2))
                        }
                    }

                    // Horizon baseline
                    drawLine(trackCol, Offset(arcCx - arcR, arcBaseline), Offset(arcCx + arcR, arcBaseline),
                        strokeWidth = 2f * unit)

                    // Sunrise dot (left end)
                    drawCircle(Color(0xFFFFA726), 6f * unit, Offset(arcCx - arcR, arcBaseline))
                    // Sunset dot (right end)
                    drawCircle(Color(0xFFEF5350), 6f * unit, Offset(arcCx + arcR, arcBaseline))
                }

                // ── Sunrise / Sunset labels ───────────────────────────
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(horizontalAlignment = Alignment.Start) {
                        Text("SUNRISE", fontSize = 9.sp, fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            color = if (isNight) Color.White.copy(0.5f) else Color(0xFFFFA726))
                        Text(sunrise, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                            color = if (isNight) Color.White.copy(0.9f) else Color(0xFF5D4037))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(label, fontSize = 11.sp, textAlign = TextAlign.Center,
                            color = if (isNight) Color.White.copy(0.65f) else Color(0xFF795548),
                            lineHeight = 15.sp)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("SUNSET", fontSize = 9.sp, fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            color = if (isNight) Color.White.copy(0.5f) else Color(0xFFEF5350))
                        Text(sunset, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                            color = if (isNight) Color.White.copy(0.9f) else Color(0xFF5D4037))
                    }
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════
// TAB 2: WEATHER
// ═══════════════════════════════════════════════════════════════════════

@Composable
private fun AirQualityDot(label: String) {
    val color = when (label.lowercase()) {
        "good" -> Color(0xFF43A047)
        "fair" -> Color(0xFFFDD835)
        "moderate" -> Color(0xFFFF9800)
        "poor" -> Color(0xFFD32F2F)
        "very poor" -> Color(0xFF8E24AA)
        "hazardous" -> Color(0xFF37474F)
        else -> MaterialTheme.colorScheme.outline
    }
    Icon(Icons.Default.Circle, null, Modifier.size(16.dp), tint = color)
}

@Composable
fun WeatherTab(weather: WeatherData, isLoading: Boolean, enabled: Boolean, chooseLocation: () -> Unit) {
    val hasData = weather.forecast.isNotEmpty()
    if (!hasData) {
        if (isLoading) { WarmLoadingScreen("Fetching weather..."); return }
        Box(Modifier.fillMaxSize(), Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(32.dp)) {
                Icon(painterResource(R.drawable.ic_brief_cloud), null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
                Text(if (enabled) "Weather unavailable" else "Set up your forecast",
                    style = MaterialTheme.typography.titleLarge)
                Text(if (enabled) "Check your connection and refresh, or choose another location."
                    else "Choose a city or use your approximate location.", textAlign = TextAlign.Center)
                Button(onClick = chooseLocation) { Text("Choose location") }
            }
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 21.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)) {
        item {
            DetailTitle("Weather", weather.cityName)
            TextButton(onClick = chooseLocation) { Text("Change location") }
        }
        item { ForecastScene(weather, rememberLandscape(weather)) }
        item {
            val insight by produceState("", weather) {
                value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { buildWeatherInsight(weather) }
            }
            if (insight.isNotBlank()) Column {
                SummaryCaption("Today’s ", "weather insight")
                BriefCard(Modifier.fillMaxWidth()) {
                    Text(insight, Modifier.padding(18.dp),
                        fontSize = 15.sp, lineHeight = 22.sp, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
        // ── Detail grid: all 6 cards ───────────────────────────────────
        item { Column { SummaryCaption("Local ", "conditions"); WeatherGrid(weather) } }

        // ── Full SunArcCard (replaces old sunrise/sunset row) ──────────
        item { Column { SummaryCaption("Sunrise and ", "sunset"); SunArcCard(weather) } }

        // ── Air quality ────────────────────────────────────────────────
        if (weather.airQualityLabel.isNotBlank()) item {
            BriefCard(modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(20.dp).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    // AQI dot
                    AirQualityDot(weather.airQualityLabel)
                    Column(Modifier.weight(1f)) {
                        Text("Air Quality", fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(0.7f))
                        Text(weather.airQualityLabel, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface)
                    }
                    Text("AQI ${weather.airQualityIndex}", fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

// ─── WEATHER GRID (6 cards: humidity, wind, rain, uv, visibility, feels like) ──
@Composable
fun WeatherGrid(weather: WeatherData) {
    val details = listOf(
        Triple("Humidity", "${weather.humidity}%", Icons.Default.WaterDrop),
        Triple("Wind", "${weather.windSpeed.toInt()} km/h", Icons.Default.Air),
        Triple("Rain chance", "${weather.rainChance}%", Icons.Default.Umbrella),
        Triple("UV index", uvLabel(weather.uvIndex), Icons.Default.WbSunny),
        Triple("Visibility", "${weather.visibility.toInt()} km", Icons.Default.Visibility),
        Triple("Feels like", "${weather.feelsLike.toInt()}°C", Icons.Default.Thermostat)
    )
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        details.chunked(2).forEach { pair ->
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { (label, value, icon) ->
                    BriefCard(Modifier.weight(1f).fillMaxHeight()) {
                        Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Icon(icon, null, Modifier.size(23.dp), tint = MaterialTheme.colorScheme.primary)
                            Text(label, style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(value, fontSize = 19.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

fun uvLabel(uv: Int) = when {
    uv <= 2  -> "$uv \u00b7 Low"
    uv <= 5  -> "$uv \u00b7 Moderate"
    uv <= 7  -> "$uv \u00b7 High"
    uv <= 10 -> "$uv \u00b7 Very High"
    else     -> "$uv \u00b7 Extreme"
}

// ─── TAB 3: NEWS ──────────────────────────────────────────────────────
@Composable
private fun NewsTab(news: List<NewsArticle>, isLoading: Boolean, onRefresh: () -> Unit = {}, onArticleClick: (String) -> Unit) {
    val ai = rememberAiOptions()
    if (isLoading && news.isEmpty()) { WarmLoadingScreen("Loading latest news..."); return }
    val isError = news.isNotEmpty() && news.all { it.category == "System" }
    if (news.isEmpty() || isError) {
        Box(Modifier.fillMaxSize(), Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(horizontal = 32.dp)) {
                Icon(Icons.Default.Newspaper, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
                Text(if (isError) "News unavailable" else "No news loaded yet",
                    fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                Text(if (isError) "Check your internet connection and try again."
                     else "Tap below to load today's top stories.",
                    fontSize = 14.sp, textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 20.sp)
                Spacer(Modifier.height(4.dp))
                Button(onRefresh) {
                    Icon(Icons.Default.Refresh, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp)); Text("Retry")
                }
            }
        }
        return
    }

    // AI state
    var searchQuery    by remember { mutableStateOf("") }
    var aiAnswer       by remember { mutableStateOf("") }
    var aiLoading      by remember { mutableStateOf(false) }
    var answerJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val scope          = rememberCoroutineScope()

    val grouped = news.drop(1).groupBy { it.category }

    // Smart trending topics derived from headlines
    val trendingTopics: List<String> = remember(news) {
        extractTrendingTopics(news)
    }
    var trendingQuery by remember { mutableStateOf("") }

    val colors = MaterialTheme.colorScheme
    val list = rememberLazyListState()
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    fun ask(query: String) {
        if (query.isBlank() || aiLoading) return
        keyboard?.hide()
        searchQuery = query
        aiLoading = true
        aiAnswer = ""
        scope.launch { list.animateScrollToItem(0) }
        answerJob = scope.launch {
            try {
                val response = smartNewsAnswer(query, news)
                ensureActive()
                aiAnswer = response
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                ensureActive()
                aiAnswer = ruleBasedNewsAnswer(query, news)
            } finally {
                if (coroutineContext[kotlinx.coroutines.Job]?.isActive == true) aiLoading = false
            }
        }
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list,
            contentPadding = PaddingValues(horizontal = 21.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)) {
            item { DetailTitle("Philippine news") }
            if (aiAnswer.isNotBlank() || aiLoading) item {
                BriefCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(if (aiLoading) "Thinking…" else "Smart answer", Modifier.weight(1f),
                                color = colors.primary, style = MaterialTheme.typography.titleMedium)
                            IconButton(onClick = {
                                answerJob?.cancel()
                                aiAnswer = ""
                                aiLoading = false
                                trendingQuery = ""
                            }) {
                                Icon(Icons.Default.Close, "Dismiss answer")
                            }
                        }
                        if (aiLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                        else SummaryText(aiAnswer)
                    }
                }
            }
            item {
                val lead = news.first()
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF467BC1), Color(0xFF21355A))))
                    .clickable { onArticleClick(lead.url) }) {
                    NewsPhoto(lead.imageUrl, Modifier.matchParentSize())
                    Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(
                        listOf(Color(0x3309162C), Color(0xED09162C)))).padding(18.dp)) {
                        Icon(Icons.Default.Newspaper, null, Modifier.size(26.dp), tint = Color.White)
                        Spacer(Modifier.height(30.dp))
                        Text(listOf(lead.category, lead.source, lead.publishedAt).filter { it.isNotBlank() }.joinToString("  ·  "),
                            color = Color.White, style = MaterialTheme.typography.labelLarge)
                        Text(lead.title, Modifier.padding(top = 6.dp), fontSize = 20.sp, lineHeight = 25.sp,
                            color = Color.White, fontWeight = FontWeight.SemiBold)
                        if (lead.description.isNotBlank()) Text(lead.description, Modifier.padding(top = 7.dp),
                            color = Color.White, fontSize = 14.sp, lineHeight = 19.sp,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (trendingTopics.isNotEmpty()) item {
                Column {
                    SummaryCaption("Trending ", "today")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(trendingTopics) { topic ->
                            val selected = trendingQuery == topic
                            FilterChip(selected, onClick = {
                                if (selected) trendingQuery = ""
                                else { trendingQuery = topic; ask(topic) }
                            }, enabled = !aiLoading, label = { Text(topic) }, shape = CircleShape,
                                border = null, colors = FilterChipDefaults.filterChipColors(
                                    containerColor = colors.surfaceContainerHighest,
                                    selectedContainerColor = colors.primary,
                                    selectedLabelColor = colors.onPrimary))
                        }
                    }
                }
            }
            grouped.forEach { (category, articles) ->
                item {
                    Column {
                        SummaryCaption("$category  ·  ", if (articles.size == 1) "1 story" else "${articles.size} stories")
                        BriefCard(Modifier.fillMaxWidth()) {
                            Column {
                                articles.forEachIndexed { index, article ->
                                    if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 17.dp),
                                        color = colors.onSurface.copy(.1f))
                                    NewsCard(article, ai) { onArticleClick(article.url) }
                                }
                            }
                        }
                    }
                }
            }
        }
        Surface(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            shape = CircleShape, color = colors.surface, shadowElevation = 2.dp) {
            Row(Modifier.padding(start = 16.dp, end = 5.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Default.Search, null, tint = colors.onSurfaceVariant)
                androidx.compose.foundation.text.BasicTextField(
                    value = searchQuery, onValueChange = { searchQuery = it },
                    modifier = Modifier.weight(1f), singleLine = true,
                    cursorBrush = SolidColor(colors.primary),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface),
                    decorationBox = { inner ->
                        Box {
                            if (searchQuery.isEmpty()) Text("Ask about today's news...",
                                style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                            inner()
                        }
                    },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { ask(searchQuery) })
                )
                FilledIconButton(onClick = { ask(searchQuery) }, enabled = searchQuery.isNotBlank() && !aiLoading) {
                    Icon(Icons.Default.ArrowUpward, "Ask about news")
                }
            }
        }
    }
}

@Composable
private fun NewsCard(article: NewsArticle, ai: AiOptions?, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(17.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(article.source, color = colors.primary, style = MaterialTheme.typography.labelLarge)
        Text(article.title, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium)
        if (article.description.isNotBlank()) Text(article.description, fontSize = 14.sp,
            maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 19.sp, color = colors.onSurfaceVariant)
        if (article.publishedAt.isNotBlank())
            Text(article.publishedAt, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        if (ai != null) ExplainNews(article, ai)
    }
}

// ─── SMART NEWS AI: DuckDuckGo Instant + Wikipedia + Rule-based ─────────
// ─── SMART AI: DuckDuckGo + Wikipedia Search + Wikipedia Summary + News ──
//
// Pipeline (all free, no API key):
//  1. DuckDuckGo Instant Answer  → direct facts, calculator, conversions
//  2. Wikipedia OpenSearch       → find the canonical page title for the query
//  3. Wikipedia REST summary     → fetch intro paragraph of that page
//  4. DuckDuckGo Related Topics  → fallback entity info
//  5. Loaded news headlines      → match & cite today's articles
//  Offline fallback: rule-based scoring over loaded news
// ─────────────────────────────────────────────────────────────────────────
suspend fun smartNewsAnswer(query: String, news: List<NewsArticle>): String =
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {

        fun fetch(url: String): String? {
            ensureActive()
            val connection = java.net.URL(url).also { com.kakao.taxi.BriefControls.checkNetwork() }.openConnection() as java.net.HttpURLConnection
            return try {
                connection.connectTimeout = 5000
                connection.readTimeout = 5000
                connection.setRequestProperty("User-Agent", "NowBriefApp/1.0 (Android; educational)")
                connection.setRequestProperty("Accept-Language", "en")
                if (connection.responseCode == 200)
                    connection.inputStream.bufferedReader().use { it.readText() }
                else null
            } catch (_: java.io.IOException) {
                null
            } finally {
                connection.disconnect()
            }
        }
        fun get(url: String) = fetch(url)?.let { runCatching { org.json.JSONObject(it) }.getOrNull() }
        fun getArr(url: String) = fetch(url)?.let { runCatching { org.json.JSONArray(it) }.getOrNull() }

        fun encode(s: String) = java.net.URLEncoder.encode(s, "UTF-8")

        val newsHit   = ruleBasedNewsAnswer(query, news)
        val hasNews   = !newsHit.startsWith("No matches") && !newsHit.startsWith("No articles")
        val newsSnip  = if (hasNews) "\n\nFrom today's news: $newsHit" else ""

        // ── Step 1: DuckDuckGo Instant Answer ─────────────────────────────
        val ddgJson = get("https://api.duckduckgo.com/?q=${encode(query)}&format=json&no_html=1&skip_disambig=1")
        if (ddgJson != null) {
            val answer     = ddgJson.optString("Answer", "").trim()
            val abstract_  = ddgJson.optString("AbstractText", "").trim()
            val definition = ddgJson.optString("Definition", "").trim()
            val infobox    = ddgJson.optJSONObject("Infobox")

            // Direct answer (calc, conversion, time, etc.)
            if (answer.isNotBlank() && answer.length < 300) {
                return@withContext "$answer$newsSnip"
            }

            // Infobox — structured entity data (person, place, film…)
            if (infobox != null) {
                val content = infobox.optJSONArray("content")
                if (content != null && content.length() > 0) {
                    val fields = (0 until minOf(content.length(), 5)).mapNotNull { i ->
                        val obj = content.optJSONObject(i) ?: return@mapNotNull null
                        val lbl = obj.optString("label", "").trim()
                        val val_ = obj.optString("value", "").trim()
                        if (lbl.isNotBlank() && val_.isNotBlank()) "$lbl: $val_" else null
                    }
                    if (fields.isNotEmpty()) {
                        val entity = ddgJson.optString("Heading", query)
                        val box    = fields.joinToString(" · ")
                        val abs    = if (abstract_.length > 60) "\n" + abstract_.take(220) + if (abstract_.length > 220) "…" else "" else ""
                        return@withContext "$entity — $box$abs$newsSnip"
                    }
                }
            }

            // Abstract paragraph
            if (abstract_.length > 60) {
                val src   = ddgJson.optString("AbstractSource", "")
                val snip  = abstract_.take(300) + if (abstract_.length > 300) "…" else ""
                val srcLbl = if (src.isNotBlank()) " (via $src)" else ""
                return@withContext "$snip$srcLbl$newsSnip"
            }

            // Definition
            if (definition.length > 30) {
                val src   = ddgJson.optString("DefinitionSource", "")
                val srcLbl = if (src.isNotBlank()) " (via $src)" else ""
                return@withContext "${definition.take(260)}$srcLbl$newsSnip"
            }

            // Related topics fallback
            val related = ddgJson.optJSONArray("RelatedTopics")
            if (related != null && related.length() > 0) {
                val tips = (0 until minOf(related.length(), 3)).mapNotNull { i ->
                    related.optJSONObject(i)?.optString("Text", "")?.trim()
                        ?.takeIf { it.length > 20 }?.take(120)
                }.joinToString("\n• ", prefix = "• ")
                if (tips.isNotBlank()) return@withContext "Related to \"$query\":\n$tips$newsSnip"
            }
        }

        // ── Step 2: Wikipedia OpenSearch → find canonical title ────────────
        val searchArr = getArr("https://en.wikipedia.org/w/api.php?action=opensearch&search=${encode(query)}&limit=1&namespace=0&format=json")
        val wikiTitle = if (searchArr != null && searchArr.length() > 1) {
            val titles = searchArr.optJSONArray(1)
            if (titles != null && titles.length() > 0) titles.optString(0, "") else ""
        } else ""

        // ── Step 3: Wikipedia REST summary using resolved title ────────────
        val titleToFetch = wikiTitle.ifBlank { query }
        val wikiJson = get("https://en.wikipedia.org/api/rest_v1/page/summary/${encode(titleToFetch)}")
        if (wikiJson != null) {
            val type    = wikiJson.optString("type", "")
            if (type != "disambiguation") {
                val extract = wikiJson.optString("extract", "").trim()
                val title   = wikiJson.optString("title", "").trim()
                val desc    = wikiJson.optString("description", "").trim()

                if (extract.length > 80) {
                    // Trim to 2 sentences max for readability
                    val sentences = extract.split(Regex("(?<=[.!?])\\s+"))
                    val twoSent   = sentences.take(3).joinToString(" ").take(340)
                    val suffix    = if (extract.length > 340) "…" else ""
                    val descPart  = if (desc.isNotBlank() && !extract.startsWith(desc)) " ($desc)" else ""
                    return@withContext "$title$descPart — $twoSent$suffix$newsSnip"
                }
            }
        }

        // ── Step 4: Wikipedia search API (broader fallback) ────────────────
        val searchJson = get("https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch=${encode(query)}&srlimit=1&srprop=snippet&format=json")
        if (searchJson != null) {
            val searchItems = searchJson.optJSONObject("query")?.optJSONArray("search")
            if (searchItems != null && searchItems.length() > 0) {
                val item    = searchItems.getJSONObject(0)
                val title   = item.optString("title", "").trim()
                val snippet = item.optString("snippet", "").trim()
                    .replace(Regex("<[^>]+>"), "")   // strip HTML tags
                if (snippet.length > 30) {
                    return@withContext "$title — $snippet…$newsSnip"
                }
            }
        }

        // ── Step 5: Offline news only ──────────────────────────────────────
        newsHit
    }


// ─── WEATHER INSIGHT (no API key) ─────────────────────────────────────────
fun buildWeatherInsight(weather: com.kakao.taxi.data.model.WeatherData): String {
    val sb = StringBuilder()
    val temp   = weather.temperature.toInt()
    val feels  = weather.feelsLike.toInt()
    val uv     = weather.uvIndex
    val rain   = weather.rainChance
    val humid  = weather.humidity
    val wind   = weather.windSpeed.toInt()
    val cond   = weather.condition.lowercase()
    val hour   = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)

    // Temperature feel
    sb.append(when {
        temp >= 38 -> "Dangerously hot — stay indoors and hydrate heavily."
        temp >= 32 -> "Very hot today. Limit outdoor activity, especially midday."
        temp >= 26 -> "Warm and pleasant. Good for outdoor activities with sunscreen."
        temp >= 18 -> "Comfortable temperature today."
        temp >= 10 -> "Cool out there — a light jacket is recommended."
        temp >= 0  -> "Cold day. Dress in warm layers."
        else       -> "Freezing conditions — minimize outdoor exposure."
    })

    // Feels-like gap
    if (kotlin.math.abs(feels - temp) >= 4) {
        sb.append(" Feels ${if (feels < temp) "$feels°C with wind chill" else "$feels°C due to humidity"}.")
    }

    // Rain advice
    if (rain >= 70) sb.append(" High rain chance ($rain%) — carry an umbrella.")
    else if (rain >= 40) sb.append(" Possible showers ($rain%) — keep an umbrella handy.")

    // UV advice
    if (hour in 9..17) {
        when {
            uv >= 8 -> sb.append(" Very high UV ($uv) — wear SPF 50+, hat, and sunglasses.")
            uv >= 6 -> sb.append(" High UV ($uv) — sunscreen recommended.")
            uv >= 3 -> sb.append(" Moderate UV — sunscreen if outdoors for long.")
        }
    }

    // Wind advice
    if (wind >= 50) sb.append(" Strong winds ($wind km/h) — secure loose items.")
    else if (wind >= 30) sb.append(" Breezy ($wind km/h) — good for a walk.")

    // Humidity comfort
    if (humid >= 80 && temp >= 25) sb.append(" High humidity makes it feel muggy — stay hydrated.")
    else if (humid < 30) sb.append(" Low humidity — use moisturiser and drink extra water.")

    // Condition-specific
    when {
        "fog" in cond || "mist" in cond -> sb.append(" Foggy conditions — drive slowly and use fog lights.")
        "snow" in cond || "blizzard" in cond -> sb.append(" Snowy — roads may be slippery.")
        "thunder" in cond || "storm" in cond -> sb.append(" Storm warning — avoid open areas.")
        "clear" in cond && hour in 18..22 -> sb.append(" Clear night ahead — great for stargazing!")
    }

    // Fetch a relevant Wikipedia fact if clear
    val wikiTip = try {
        val query = when {
            uv >= 6 -> "UV index skin protection"
            rain >= 50 -> "rain weather safety tips"
            temp >= 35 -> "heat stroke prevention"
            temp <= 5 -> "hypothermia prevention cold weather"
            "thunder" in cond -> "lightning safety"
            else -> null
        }
        if (query != null) {
            val enc  = java.net.URLEncoder.encode(query, "UTF-8")
            val conn = java.net.URL("https://en.wikipedia.org/api/rest_v1/page/summary/$enc")
                .also { com.kakao.taxi.BriefControls.checkNetwork() }.openConnection() as java.net.HttpURLConnection
            conn.connectTimeout = 3000; conn.readTimeout = 3000
            conn.setRequestProperty("User-Agent", "NowBriefApp/1.0")
            if (conn.responseCode == 200) {
                val j = org.json.JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                val ex = j.optString("extract", "").trim()
                if (ex.length > 60) {
                    val sent = ex.split(Regex("(?<=[.!?])\\s+")).firstOrNull()?.take(140) ?: ""
                    if (sent.isNotBlank()) "\n\n$sent" else ""
                } else ""
            } else ""
        } else ""
    } catch (_: Exception) { "" }

    return sb.toString().trim() + wikiTip
}

// ─── HEALTH TIP (context-aware, no API key) ───────────────────────────────
private fun healthTips(steps: Int, sleepH: Float, water: Int, hour: Int): List<Pair<ImageVector, String>> {
    // Priority order: most urgent issue first
    val tips = mutableListOf<Pair<ImageVector, String>>()

    // Sleep
    when {
        sleepH in 0.1f..4.9f -> tips.add(Icons.Default.Bedtime to "You got ${sleepH.toInt()}h of sleep — less than 5h impairs focus. Try to nap or sleep earlier tonight.")
        sleepH in 5f..6f      -> tips.add(Icons.Default.Bedtime to "${sleepH.toInt()}h sleep detected. Aim for 7–8h tonight for better recovery.")
        sleepH >= 9f          -> tips.add(Icons.Default.Bedtime to "Over 9h of sleep may indicate fatigue. Consistent 7–8h is ideal.")
    }

    // Hydration relative to time of day
    val expectedWater = when {
        hour < 10  -> 2
        hour < 14  -> 4
        hour < 18  -> 6
        else       -> 7
    }
    if (water < expectedWater - 1)
        tips.add(Icons.Default.WaterDrop to "You've had $water glasses but should have ~$expectedWater by now. Drink a glass soon!")

    // Steps
    when {
        steps in 1..2000 && hour >= 12 -> tips.add(Icons.AutoMirrored.Filled.DirectionsWalk to "Only $steps steps so far. A short 10-min walk now adds ~1,000 steps.")
        steps in 2001..5000 && hour >= 15 -> tips.add(Icons.AutoMirrored.Filled.DirectionsWalk to "Halfway to 8k steps. A 20-min walk will get you there!")
        steps >= 8000 -> tips.add(Icons.Default.MilitaryTech to "Goal reached with ${steps} steps! Keep moving — every step counts.")
    }

    // Time-of-day tip
    val timeTip = when (hour) {
        in 6..8   -> Icons.Default.WbSunny to "Morning tip: 10 min of sunlight exposure boosts serotonin and sets your sleep cycle."
        in 12..13 -> Icons.Default.Restaurant to "Lunch time: a protein-rich meal sustains energy better than high-carb options."
        in 14..16 -> Icons.Default.Bedtime to "Afternoon slump? A 20-min nap or brisk walk beats coffee for sustained alertness."
        in 21..23 -> Icons.Default.PhonelinkOff to "Wind-down hour: dim lights and avoid screens 30 min before bed for better sleep quality."
        else -> null
    }
    if (timeTip != null) tips.add(timeTip)
    if (tips.isEmpty()) tips.add(Icons.Default.CheckCircle to "You're on track! Keep up the hydration and movement.")
    return tips.take(2)
}

// ─── TRENDING TOPICS extractor ────────────────────────────────────────────
fun extractTrendingTopics(news: List<com.kakao.taxi.data.model.NewsArticle>): List<String> {
    if (news.isEmpty()) return emptyList()
    val stopWords = setOf(
        "the","a","an","and","or","but","in","on","at","to","for","of","with","as","is","are","was","were",
        "it","its","this","that","these","those","by","from","has","have","had","be","been","will","would",
        "could","should","may","might","than","then","into","out","after","before","over","under","about",
        "up","down","new","say","says","said","also","just","more","most","some","other","their","they",
        "he","she","his","her","him","we","us","our","you","your","i","my","me","now","not","no","so","do"
    )
    val freq = mutableMapOf<String, Int>()
    news.forEach { article ->
        val words = (article.title + " " + article.description)
            .lowercase()
            .split(Regex("[^a-z0-9']+"))
            .filter { it.length >= 4 && it !in stopWords && !it.all { c -> c.isDigit() } }
        // bigrams too (e.g. "elon musk", "climate change")
        words.forEach { w -> freq[w] = (freq[w] ?: 0) + 1 }
        words.zipWithNext { a, b ->
            val bigram = "$a $b"
            if (a !in stopWords && b !in stopWords) freq[bigram] = (freq[bigram] ?: 0) + 2
        }
    }
    // Capitalise and return top 8 by frequency
    return freq.entries
        .filter { it.value >= 2 }
        .sortedByDescending { it.value }
        .take(8)
        .map { it.key.split(" ").joinToString(" ") { w -> w.replaceFirstChar { c -> c.uppercaseChar() } } }
}

// ─── RULE-BASED NEWS AI (works offline, no quota) ─────────────────────
fun ruleBasedNewsAnswer(query: String, news: List<NewsArticle>): String {
    if (news.isEmpty()) return "No articles loaded yet. Pull to refresh."
    val q = query.lowercase().trim()
    if (q.contains("how many") || q.startsWith("count")) {
        val cats = news.groupBy { it.category }
        return "Loaded ${news.size} articles across ${cats.size} categories: " +
            cats.entries.joinToString(", ") { "${it.value.size} ${it.key}" } + "."
    }
    val topKeywords = setOf("latest","top","news","headlines","summary","happening","today","recent","breaking")
    val isTopQuery = q.split(" ").all { w -> topKeywords.any { k -> w.startsWith(k) || k.startsWith(w) } } || q.length < 5
    if (isTopQuery) {
        val top = news.take(5)
        val parts = top.mapIndexed { i, a -> "${i+1}. ${a.title} (${a.source})" }
        return "Top ${top.size} stories:\n" + parts.joinToString("\n")
    }
    val stopWords = setOf("a","an","the","is","are","was","were","in","on","at","to","for",
        "of","and","or","but","with","about","what","who","which","when","where","how","any","tell","me","show","give","find")
    val tokens = q.split(Regex("[^a-z0-9]")).filter { it.length > 2 && it !in stopWords }
    if (tokens.isEmpty()) {
        val top = news.take(2)
        val latest = top.joinToString(" | ") { "${it.title} — ${it.source}" }
        return "Latest: $latest"
    }
    data class Hit(val article: NewsArticle, val score: Int)
    val hits = news.mapNotNull { a ->
        val score = tokens.sumOf { tok ->
            when {
                a.title.lowercase().contains(tok) -> 3
                a.category.lowercase().contains(tok) -> 2
                a.description.lowercase().contains(tok) -> 1
                else -> 0
            }
        }
        if (score > 0) Hit(a, score) else null
    }.sortedByDescending { it.score }
    if (hits.isEmpty()) {
        val catHit = news.filter { it.category.lowercase().contains(tokens.first()) }
        return if (catHit.isNotEmpty())
            "Found ${catHit.size} ${catHit.first().category} stories. Top: ${catHit.first().title} (${catHit.first().source})."
        else "No matches for $query in today's ${news.size} articles. Try a broader keyword."
    }
    return when {
        hits.size == 1 -> {
            val a = hits[0].article
            val desc = if (a.description.isNotBlank()) " — " + a.description.take(110) else ""
            "On $query: ${a.title}$desc (${a.source})."
        }
        hits.size <= 3 -> {
            "Found ${hits.size} results for $query: " +
            hits.mapIndexed { i, h -> "${i+1}. ${h.article.title} (${h.article.source})" }.joinToString("; ") + "."
        }
        else -> {
            val top = hits.take(3)
            "Found ${hits.size} articles about $query. Top: " +
            top.mapIndexed { i, h -> "${i+1}. ${h.article.title} (${h.article.source})" }.joinToString("; ") +
            " and ${hits.size - 3} more."
        }
    }
}

// ─── OLD NEWS CARD (removed - replaced above) ─────────────────────────
// ─── TAB 4: VITALS

// ═══════════════════════════════════════════════════════════════════════
// TAB 4: VITALS  (Steps + Screen Time)
// ═══════════════════════════════════════════════════════════════════════

// ── Helpers ────────────────────────────────────────────────────────────

internal fun hasUsageAccess(context: Context): Boolean {
    return try {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode   = appOps.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            android.os.Process.myUid(), context.packageName
        )
        mode == AppOpsManager.MODE_ALLOWED
    } catch (_: Exception) { false }
}

internal data class AppUsage(val packageName: String, val appName: String, val minutesUsed: Long, val icon: android.graphics.drawable.Drawable?)

// Packages that are NOT real "screen time" — launchers, system UI, input, etc.
private val SYSTEM_PACKAGE_BLOCKLIST = setOf(
    "com.android.systemui",
    "com.android.launcher",
    "com.android.launcher2",
    "com.android.launcher3",
    "com.sec.android.app.launcher",          // Samsung One UI Home
    "com.google.android.apps.nexuslauncher", // Pixel launcher
    "com.oneplus.launcher",
    "com.miui.home",
    "com.huawei.android.launcher",
    "com.oppo.launcher",
    "com.vivo.launcher",
    "com.zte.mifavor.launcher",
    "com.android.inputmethod.latin",
    "com.samsung.android.inputmethod",
    "com.google.android.inputmethod.latin",
    "com.android.phone",
    "com.android.server.telecom",
    "com.samsung.android.dialer",
    "com.android.settings",
    "com.samsung.android.settings",
    "com.android.packageinstaller",
    "com.google.android.packageinstaller",
    "com.android.permissioncontroller",
    "android",
    "com.android.keyguard",
    "com.google.android.gms",               // Play Services (background)
    "com.android.vending",
)

private fun isSystemApp(pm: android.content.pm.PackageManager, pkg: String): Boolean {
    return try {
        val info = pm.getApplicationInfo(pkg, 0)
        // FLAG_SYSTEM = pre-installed system app
        (info.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
    } catch (_: Exception) { false }
}

/**
 * Precise screen time using queryEvents — same method as Digital Wellbeing.
 * Sums ACTIVITY_RESUMED→ACTIVITY_PAUSED pairs per package since midnight.
 * Filters out launchers, system UI, and other non-user apps.
 */
internal fun getScreenTimeMinutesToday(context: Context): Long = getScreenTimeToday(context).first

internal fun getScreenTimeToday(context: Context, day: java.time.LocalDate = java.time.LocalDate.now()): Pair<Long, List<AppUsage>> {
    val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
        ?: return Pair(0L, emptyList())
    val pm = context.packageManager

    val zone = java.time.ZoneId.systemDefault()
    val startMs = day.atStartOfDay(zone).toInstant().toEpochMilli()
    val endMs = minOf(System.currentTimeMillis(),day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli())

    // Collect raw events
    val events  = usm.queryEvents(startMs, endMs)
    val ev      = android.app.usage.UsageEvents.Event()

    // Map: packageName → total foreground ms
    val foregroundMs = mutableMapOf<String, Long>()
    // Map: packageName → last resume timestamp
    val resumeAt     = mutableMapOf<String, Long>()

    while (events.hasNextEvent()) {
        events.getNextEvent(ev)
        val pkg = ev.packageName ?: continue
        when (ev.eventType) {
            android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED -> {
                resumeAt[pkg] = ev.timeStamp
            }
            android.app.usage.UsageEvents.Event.ACTIVITY_PAUSED,
            android.app.usage.UsageEvents.Event.ACTIVITY_STOPPED -> {
                val start = resumeAt.remove(pkg) ?: continue
                val dur   = ev.timeStamp - start
                if (dur > 0) foregroundMs[pkg] = (foregroundMs[pkg] ?: 0L) + dur
            }
        }
    }

    // Close any still-open sessions (app currently in foreground)
    resumeAt.forEach { (pkg, start) ->
        val dur = endMs - start
        if (dur > 0) foregroundMs[pkg] = (foregroundMs[pkg] ?: 0L) + dur
    }

    // Filter: remove blocklisted, system, and self; require >30s
    val userApps = foregroundMs
        .filter { (pkg, ms) ->
            ms >= 30_000L &&
            pkg != context.packageName &&
            pkg !in SYSTEM_PACKAGE_BLOCKLIST &&
            !isSystemApp(pm, pkg)
        }
        .toList()
        .sortedByDescending { it.second }

    // Total = sum of all user app foreground time
    val totalMs  = userApps.sumOf { it.second }
    val totalMin = totalMs / 60_000L

    // Top 8 apps for the bar chart
    val topApps = userApps.take(8).mapNotNull { (pkg, ms) ->
        try {
            val info  = pm.getApplicationInfo(pkg, 0)
            val label = pm.getApplicationLabel(info).toString()
            val icon  = try { pm.getApplicationIcon(pkg) } catch (_: Exception) { null }
            AppUsage(pkg, label, ms / 60_000L, icon)
        } catch (_: Exception) { null }
    }

    return Pair(totalMin, topApps)
}

// ── Mini bar for app usage ─────────────────────────────────────────────

@Composable
private fun AppUsageBar(app: AppUsage, maxMinutes: Long, index: Int) {
    val frac = (app.minutesUsed.toFloat() / maxMinutes.toFloat()).coerceIn(0f, 1f)
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay((index * 60).toLong()); visible = true }
    val animFrac by animateFloatAsState(if (visible) frac else 0f,
        tween(600, easing = FastOutSlowInEasing), label = "bar$index")
    val animAlpha by animateFloatAsState(if (visible) 1f else 0f, tween(300), label = "ba$index")

    val hue = (index * 37f) % 360f
    val barColor = Color.hsv(hue, 0.55f, 0.90f)

    Row(
        modifier = Modifier.fillMaxWidth().graphicsLayer { alpha = animAlpha },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // App name
        Text(app.appName, fontSize = 12.sp, fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.width(90.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)

        // Bar track
        Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.outline.copy(0.15f))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(animFrac)
                .clip(RoundedCornerShape(50))
                .background(Brush.horizontalGradient(listOf(barColor.copy(0.6f), barColor))))
        }

        // Time label
        val h = app.minutesUsed / 60; val m = app.minutesUsed % 60
        Text(if (h > 0) "${h}h ${m}m" else "${m}m", fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(44.dp),
            textAlign = TextAlign.End)
    }
}

// ── Step counter (SensorManager live listener) ─────────────────────────

@Composable
fun rememberStepCount(day: java.time.LocalDate = java.time.LocalDate.now()): Int {
    val context = LocalContext.current
    val repo = remember { DataStoreRepository(context.dataStore) }
    var steps by remember(day) { mutableIntStateOf(-1) }
    val scope = rememberCoroutineScope()
    LifecycleResumeEffect(context, day) {
        val manager = context.getSystemService(SensorManager::class.java)
        val sensor = manager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        var last = -1L
        var pending: kotlinx.coroutines.Job? = null
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val raw = event.values.firstOrNull()?.takeIf { it.isFinite() && it >= 0 }?.toLong() ?: return
                if (raw == last) return
                last = raw
                pending = scope.launch {
                    try {
                        val daily = repo.getDailySteps(raw)
                        if (raw == last) steps = daily.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
                    } catch (_: java.io.IOException) {
                        if (raw == last) last = -1L
                    }
                }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        val registered = sensor != null && context.allowed(Manifest.permission.ACTIVITY_RECOGNITION) &&
            try { manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL) }
            catch (_: SecurityException) { false }
        if (!registered) steps = -1
        onPauseOrDispose {
            last = -1L
            pending?.cancel()
            if (registered) manager.unregisterListener(listener)
        }
    }
    return steps
}

// ── Main VitalsTab ─────────────────────────────────────────────────────

@Composable
fun VitalsTab(active: Boolean, refresh: Int, onUpdated: (Long) -> Unit) {
    val context = LocalContext.current
    var hasActivity by remember { mutableStateOf(context.allowed(Manifest.permission.ACTIVITY_RECOGNITION)) }
    var hasUsage by remember { mutableStateOf(hasUsageAccess(context)) }

    // ── Health Connect — primary source; sensor is fallback ──────────
    val hcRepo: com.kakao.taxi.data.repository.HealthConnectRepository = remember {
        org.koin.java.KoinJavaComponent.get(com.kakao.taxi.data.repository.HealthConnectRepository::class.java)
    }
    var hcSnap by remember { mutableStateOf<com.kakao.taxi.data.repository.HealthConnectRepository.HealthSnapshot?>(null) }
    var hcAvailable by remember { mutableStateOf(false) }

    // ── DataStore & coroutines — must be declared BEFORE hcPermLauncher ──
    val dataStoreRepo = remember { DataStoreRepository(context.dataStore) }
    val coroutineScope = rememberCoroutineScope()
    val healthAggregator = remember { com.kakao.taxi.data.repository.HealthAggregator(context, hcRepo, dataStoreRepo) }

    // HC grant state — persisted to DataStore so it survives tab switches and refresh
    val hcEverGrantedFlow = remember { dataStoreRepo.isHcGranted }
    val hcEverGranted by hcEverGrantedFlow.collectAsStateWithLifecycle(initialValue = false)

    // ── Sleep state — must be declared BEFORE hcPermLauncher (used in its callback) ──
    var estimatedSleepH   by remember { mutableStateOf(0f) }
    var isSleepingNow     by remember { mutableStateOf(false) }
    var sleepSessionStart by remember { mutableStateOf(0L) }

    // HC permission launcher per guide Step 4:
    // Uses PermissionController.createRequestPermissionResultContract() exactly
    val hcPermLauncher = rememberLauncherForActivityResult(
        contract = androidx.health.connect.client.PermissionController.createRequestPermissionResultContract()
    ) { grantedPermissions ->
        if (grantedPermissions.isNotEmpty()) {
            coroutineScope.launch {
                dataStoreRepo.setHcGranted(true)   // persist — survives restart
                hcSnap = healthAggregator.getBestHealthSnapshot()
                hcSnap?.sleep?.primary?.let { s ->
                    if (s.actualMinutes > 0) estimatedSleepH = s.actualMinutes / 60f
                }
            }
        }
    }

    // Sensor step fallback
    val clock = java.time.Instant.ofEpochMilli(rememberMinute()).atZone(java.time.ZoneId.systemDefault())
    val day = clock.toLocalDate()
    val sensorSteps = if (hasActivity && active) rememberStepCount(day) else -1

    val dailyActivity = rememberDailyActivity(day, sensorSteps, refresh, onUpdated).daily
    val stepCount = dailyActivity.steps ?: -1

    val screenUsage by produceState<Pair<Long, List<AppUsage>>?>(null, hasUsage, active, refresh, day) {
        if (!hasUsage) value = null
        else if (active) value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            getScreenTimeToday(context)
        }
    }
    val (totalScreenMin, topApps) = screenUsage ?: (0L to emptyList())

    val hour = clock.hour
    // HC: check on first open + every ON_RESUME (catches permission granted while app was closed)
    val lifecycleOwner = LocalLifecycleOwner.current
    suspend fun checkAndLoadHc() {
        hcAvailable = hcRepo.isAvailable
        if (!hcAvailable) {
            hcSnap = null
            return
        }
        val granted = hcRepo.hasPermissions()
        if (granted != hcEverGranted) dataStoreRepo.setHcGranted(granted)
        if (!granted) {
            hcSnap = null
            return
        }
        val fresh = healthAggregator.getBestHealthSnapshot()
        hcSnap = fresh
        fresh.sleep?.primary?.let { s -> if (s.actualMinutes > 0) estimatedSleepH = s.actualMinutes / 60f }
    }
    LaunchedEffect(refresh, day) { checkAndLoadHc() }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasActivity = context.allowed(Manifest.permission.ACTIVITY_RECOGNITION)
                hasUsage = hasUsageAccess(context)
                coroutineScope.launch { checkAndLoadHc() }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // ── Sleep onboarding state ─────────────────────────────────────────
    var skippedSleepSetup by rememberSaveable { mutableStateOf(false) }
    var showSleepOnboard      by remember { mutableStateOf(false) }
    var sleepTargetHours      by remember { mutableStateOf(7.5f) }   // NIGHT goal
    var sleepNapTargetHours   by remember { mutableStateOf(1.5f) }   // NAP goal
    var sleepBehaviors        by remember { mutableStateOf(listOf<String>()) }
    // onboarding wizard step (0=night goal, 1=nap goal, 2=behaviors)
    var sleepOnboardStep      by remember { mutableStateOf(0) }
    var sleepOnboardTarget    by remember { mutableStateOf(7.5f) }
    var sleepOnboardNapTarget by remember { mutableStateOf(1.5f) }
    // "__none__" pre-selected by default — user must actively pick a behavior to override it
    var sleepOnboardBehaviors by remember { mutableStateOf(setOf("__none__")) }
    // true = user explicitly chose "None" for behaviors
    var sleepBehaviorsNone    by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!skippedSleepSetup && !dataStoreRepo.isSleepOnboardDone()) showSleepOnboard = true
        val (nightGoal, napGoal, behaviors) = dataStoreRepo.loadSleepOnboarding()
        sleepTargetHours     = nightGoal
        sleepNapTargetHours  = napGoal
        sleepBehaviors       = behaviors
        val noneChosen       = behaviors.isEmpty() && dataStoreRepo.isSleepOnboardDone()
        sleepBehaviorsNone   = noneChosen
        // Restore wizard state so re-opening shows the saved selection
        sleepOnboardTarget    = nightGoal
        sleepOnboardNapTarget = napGoal
        sleepOnboardBehaviors = when {
            noneChosen           -> setOf("__none__")
            behaviors.isNotEmpty() -> behaviors.toSet()
            else                 -> setOf("__none__")   // default: None pre-selected
        }
    }

    // ── Smart sleep detection — multi-signal scoring engine ──────────
    //
    // SIGNAL HIERARCHY (behaviors are BOOSTS, not gates):
    //  P0  HC sleep record               → ground truth, skip all heuristics
    //  P1  Persisted live session        → screen-off at bedtime already confirmed
    //  P2  DataStore history             → completed session from earlier today
    //  P3  UsageStats screen-off gaps    → scored by 7 independent signals
    //
    // SCORING (P3) — each signal adds confidence points:
    //  +3  Gap ≥ 2h uninterrupted                      (strong: real sleep, not a pocket)
    //  +2  Gap in prime bedtime window (22:00–02:00)   (high probability)
    //  +1  Gap in extended night window (20:00–06:00)  (possible)
    //  +2  Charging NOW (battery drain ≈ 0 = phone idle overnight)
    //  +2  Behavior: "Turn off screen" declared        (screen-off IS the trigger)
    //  +2  Behavior: "Plug in charger" + isCharging    (declared + confirmed)
    //  +1  Any other declared behavior                 (DND, airplane, mute, dark mode…)
    //  +1  None/no behaviors declared (user said no routine — trust screen-off alone)
    //  +1  Gap > 5h (very long → almost certainly sleep, not idle phone)
    //  +1  No other screen-off gaps in same night > 30 min (consistent sleeper)
    //
    // THRESHOLD: score ≥ 3 → accepted as sleep.  Behaviors boost score but
    // are NEVER required — a plain 2h+ screen-off gap at 10 PM scores 5 alone.

    LaunchedEffect(hasUsage) {
        // ── P1: live session already active ──────────────────────────
        val sessionActive = dataStoreRepo.isSleepSessionActive()
        val sessionStart  = dataStoreRepo.getSleepSessionStart()
        if (sessionActive && sessionStart > 0L) {
            val elapsedH = (System.currentTimeMillis() - sessionStart) / (1000f * 60 * 60)
            if (elapsedH < 16f) {
                isSleepingNow     = true
                sleepSessionStart = sessionStart
                estimatedSleepH   = elapsedH
                return@LaunchedEffect
            } else {
                dataStoreRepo.endSleepSession(System.currentTimeMillis())
            }
        }

        // ── P2: completed session from history ────────────────────────
        val todaySaved = dataStoreRepo.loadTodaySleepHours()
        if (todaySaved > 0f) {
            estimatedSleepH = todaySaved
            return@LaunchedEffect
        }

        // ── P3: heuristic scoring from UsageStats ─────────────────────
        if (!hasUsage) {
            estimatedSleepH = 0f
            return@LaunchedEffect
        }

        try {
            val usm    = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val nowMs  = System.currentTimeMillis()
            val events = usm.queryEvents(nowMs - 20 * 60 * 60 * 1000L, nowMs)   // 20h lookback
            val ev     = android.app.usage.UsageEvents.Event()

            val offTimes = mutableListOf<Long>()
            val onTimes  = mutableListOf<Long>()
            while (events.hasNextEvent()) {
                events.getNextEvent(ev)
                when (ev.eventType) {
                    android.app.usage.UsageEvents.Event.SCREEN_INTERACTIVE     -> onTimes.add(ev.timeStamp)
                    android.app.usage.UsageEvents.Event.SCREEN_NON_INTERACTIVE -> offTimes.add(ev.timeStamp)
                }
            }
            offTimes.sort(); onTimes.sort()

            // Current device state
            val isCharging = try {
                (context.getSystemService(Context.BATTERY_SERVICE) as android.os.BatteryManager).isCharging
            } catch (_: Exception) { false }

            // ── Build all candidate gaps ──────────────────────────────
            data class SleepGap(val offMs: Long, val onMs: Long, val hours: Float, val score: Int)

            val cal = Calendar.getInstance()

            fun scoreGap(offMs: Long, onMs: Long, gapH: Float): Int {
                var score = 0
                cal.timeInMillis = offMs
                val offHour = cal.get(Calendar.HOUR_OF_DAY)

                // Signal: gap duration
                if (gapH >= 2f)  score += 3   // ≥2h uninterrupted — strong
                if (gapH >= 5f)  score += 1   // >5h extra boost

                // Signal: time-of-night quality
                if (offHour in 22..23 || offHour in 0..2) score += 2   // prime bedtime 10PM–2AM
                else if (offHour in 20..21 || offHour in 3..6) score += 1  // extended night

                // Signal: charging (phone parked overnight)
                if (isCharging) score += 2

                // Signal: declared habits from habits pane — each habit matched to
                // a specific real-world condition we can actually verify (or trust).
                //
                // EXACT HABIT SCORING:
                //  "Turn off screen"    → +3: screen-off IS the trigger event (tautological truth)
                //  "Plug in charger"    → +3 if isCharging, +1 if declared-only (strong hardware signal)
                //  "Enable DND/silent"  → +2: user actively silenced phone = strong sleep intent
                //  "Enable airplane"    → +2: airplane = maximum isolation = very strong sleep intent
                //  "Turn off mobile data"→ +2: data off = no distraction = strong intent
                //  "Turn off WiFi"      → +1: mild isolation signal
                //  "Enable dark mode"   → +1: bedtime routine signal
                //  "Mute all"           → +1: mild silence signal
                //  None / no behaviors  → +1: user trusts screen-off alone
                //
                // Behaviors are BOOSTS not gates. Zero habits still detects sleep
                // from gap duration + time-of-night alone (those give 3–5 pts).
                if (sleepBehaviorsNone || sleepBehaviors.isEmpty()) {
                    score += 1   // no declared routine → trust screen-off alone
                } else {
                    for (habit in sleepBehaviors) {
                        val h = habit.lowercase()
                        when {
                            h.contains("screen")   -> score += 3  // screen-off IS the event
                            h.contains("charg")    -> score += if (isCharging) 3 else 1
                            h.contains("dnd") || h.contains("silent") || h.contains("do not") -> score += 2
                            h.contains("airplane") -> score += 2
                            h.contains("mobile data") || h.contains("data") -> score += 2
                            h.contains("wifi")     -> score += 1
                            h.contains("dark")     -> score += 1
                            h.contains("mute")     -> score += 1
                            else                   -> score += 1  // any other declared habit
                        }
                    }
                }

                // Signal: only gap in this night (consistent sleeper, not multiple short offs)
                val sameNightGaps = offTimes.count { t ->
                    val c2 = Calendar.getInstance().also { it.timeInMillis = t }
                    val h2 = c2.get(Calendar.HOUR_OF_DAY)
                    (h2 in 20..23 || h2 in 0..6) && t != offMs &&
                    (onTimes.firstOrNull { it > t }?.let { on -> (on - t) / 3_600_000f > 0.5f } == true)
                }
                if (sameNightGaps == 0) score += 1

                return score
            }

            val candidates = mutableListOf<SleepGap>()
            for (offT in offTimes) {
                cal.timeInMillis = offT
                val offH = cal.get(Calendar.HOUR_OF_DAY)
                if (offH !in 20..23 && offH !in 0..6) continue    // must start in night window
                val nextOn = onTimes.firstOrNull { it > offT } ?: continue
                val gapH = (nextOn - offT) / 3_600_000f
                if (gapH < 1f || gapH > 14f) continue              // sanity: 1h–14h
                val sc = scoreGap(offT, nextOn, gapH)
                if (sc >= 3) candidates.add(SleepGap(offT, nextOn, gapH, sc))   // threshold: 3
            }

            // ── Still sleeping? Screen off and no on-event yet ────────
            if (candidates.isEmpty() && offTimes.isNotEmpty()) {
                val lastOff = offTimes.last()
                cal.timeInMillis = lastOff
                val offH = cal.get(Calendar.HOUR_OF_DAY)
                if (offH in 20..23 || offH in 0..6) {
                    val elapsedH = (nowMs - lastOff) / 3_600_000f
                    if (elapsedH >= 1f && elapsedH < 14f) {
                        val sc = scoreGap(lastOff, nowMs, elapsedH)
                        if (sc >= 3) {
                            dataStoreRepo.startSleepSession(lastOff)
                            isSleepingNow     = true
                            sleepSessionStart = lastOff
                            estimatedSleepH   = elapsedH.coerceAtMost(14f)
                            return@LaunchedEffect
                        }
                    }
                }
            }

            // ── Pick the highest-scored gap ───────────────────────────
            val best = candidates.maxByOrNull { it.score }
            if (best != null) {
                dataStoreRepo.endSleepSession(best.onMs)
                estimatedSleepH = best.hours.coerceAtMost(12f)
            } else {
                estimatedSleepH = 0f
            }
        } catch (_: Exception) { estimatedSleepH = 0f }
    }

    // Live ticker: if currently sleeping, update elapsed time every minute
    LaunchedEffect(isSleepingNow, sleepSessionStart) {
        if (!isSleepingNow || sleepSessionStart == 0L) return@LaunchedEffect
        while (true) {
            kotlinx.coroutines.delay(60_000L)
            estimatedSleepH = ((System.currentTimeMillis() - sleepSessionStart) / (1000f * 60 * 60))
                .coerceAtMost(16f)
        }
    }

    // ── Hydration: persisted to DataStore — survives app kill, resets at midnight ─
    var waterCups by remember { mutableStateOf<Int>(0) }
    LaunchedEffect(Unit) {
        waterCups = dataStoreRepo.loadWaterCups()
    }
    fun setWater(cups: Int) {
        waterCups = cups
        coroutineScope.launch { dataStoreRepo.saveWaterCups(cups) }
    }

    // ── Sleep onboarding dialog (3-step wizard) ──────────────────────
    // Step 0: Night sleep goal
    // Step 1: Nap sleep goal
    // Step 2: Sleep habits / behaviors (with "None" option)
    if (active && showSleepOnboard) {
        val nightOptions = listOf(6f, 6.5f, 7f, 7.5f, 8f, 8.5f, 9f)
        val napOptions   = listOf(0.5f, 1f, 1.5f, 2f, 2.5f, 3f)
        val behaviorOptions = listOf(
            Icons.Default.MobileOff to "Turn off mobile data",
            Icons.Default.AirplanemodeActive to "Enable airplane mode",
            Icons.Default.DoNotDisturbOn to "Enable DND / silent",
            Icons.Default.DarkMode to "Enable dark mode",
            Icons.Default.NotificationsOff to "Mute all notifications",
            Icons.Default.BatteryChargingFull to "Plug in charger",
            Icons.Default.WifiOff to "Turn off WiFi",
            Icons.Default.PhonelinkOff to "Turn off screen"
        )
        // "None" sentinel — user explicitly declares no specific behavior
        val NONE_SENTINEL = "__none__"

        val stepTitle = when (sleepOnboardStep) {
            0    -> "Night Sleep Goal"
            1    -> "Nap Goal"
            else -> "Sleep Habits"
        }
        val stepSubtitle = when (sleepOnboardStep) {
            0    -> "How many hours of night sleep do you aim for?"
            1    -> "How long is your ideal daytime nap?"
            else -> "What do you usually do before sleeping?"
        }

        AlertDialog(
            onDismissRequest = { skippedSleepSetup = true; showSleepOnboard = false },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(28.dp),
            title = {
                Column(horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()) {
                    Icon(if (sleepOnboardStep < 2) Icons.Default.Bedtime else Icons.Default.Bed, null, Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(6.dp))
                    Text(stepTitle, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text(stepSubtitle,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center)
                    Spacer(Modifier.height(4.dp))
                    // Step indicator dots
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        repeat(3) { i ->
                            Box(Modifier.size(if (i == sleepOnboardStep) 8.dp else 5.dp)
                                .clip(CircleShape)
                                .background(if (i == sleepOnboardStep) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.outline.copy(0.3f)))
                        }
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    when (sleepOnboardStep) {
                        0 -> {
                            // Night sleep goal chips
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                nightOptions.forEach { h ->
                                    val sel = sleepOnboardTarget == h
                                    Surface(onClick = { sleepOnboardTarget = h },
                                        shape = CircleShape,
                                        color = if (sel) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (h == h.toLong().toFloat()) "${h.toInt()}h" else "${h}h",
                                            modifier = Modifier.padding(vertical = 8.dp),
                                            textAlign = TextAlign.Center,
                                            fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                                            color = if (sel) MaterialTheme.colorScheme.onPrimary
                                                    else MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            val nightLabel = if (sleepOnboardTarget == sleepOnboardTarget.toLong().toFloat())
                                "${sleepOnboardTarget.toInt()} hours" else "${sleepOnboardTarget} hours"
                            Text("Goal: $nightLabel / night",
                                fontSize = 13.sp, fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                        }
                        1 -> {
                            // Nap goal chips
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                napOptions.forEach { h ->
                                    val sel = sleepOnboardNapTarget == h
                                    Surface(onClick = { sleepOnboardNapTarget = h },
                                        shape = CircleShape,
                                        color = if (sel) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (h == h.toLong().toFloat()) "${h.toInt()}h" else "${h}h",
                                            modifier = Modifier.padding(vertical = 8.dp),
                                            textAlign = TextAlign.Center,
                                            fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                                            color = if (sel) MaterialTheme.colorScheme.onPrimary
                                                    else MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            val napLabel = if (sleepOnboardNapTarget == sleepOnboardNapTarget.toLong().toFloat())
                                "${sleepOnboardNapTarget.toInt()} hours" else "${sleepOnboardNapTarget} hours"
                            Text("Goal: $napLabel / nap",
                                fontSize = 13.sp, fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                        }
                        else -> {
                            // ── "None" row — always first ──────────────────────────
                            val isNone = NONE_SENTINEL in sleepOnboardBehaviors
                            Row(
                                Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isNone) MaterialTheme.colorScheme.primaryContainer.copy(0.5f)
                                                else MaterialTheme.colorScheme.surfaceVariant.copy(0.4f))
                                    .clickable {
                                        // Selecting None deselects everything else; deselecting None re-enables others
                                        sleepOnboardBehaviors = if (isNone) emptySet()
                                                                else setOf(NONE_SENTINEL)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Icon(Icons.Default.Block, null, Modifier.size(18.dp))
                                Text("None — I don't follow specific routines", Modifier.weight(1f).padding(horizontal = 8.dp), fontSize = 13.sp)
                                if (isNone) Icon(Icons.Filled.Check, null,
                                    tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                            }
                            HorizontalDivider(Modifier.padding(vertical = 4.dp),
                                color = MaterialTheme.colorScheme.outline.copy(0.15f))
                            // ── Behavior rows ──────────────────────────────────────
                            behaviorOptions.forEach { (icon, opt) ->
                                val checked  = opt in sleepOnboardBehaviors && !isNone
                                val disabled = isNone
                                Row(
                                    Modifier.fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(when {
                                            checked  -> MaterialTheme.colorScheme.primaryContainer.copy(0.5f)
                                            disabled -> MaterialTheme.colorScheme.surfaceVariant.copy(0.2f)
                                            else     -> MaterialTheme.colorScheme.surfaceVariant.copy(0.4f)
                                        })
                                        .clickable(enabled = !disabled) {
                                            sleepOnboardBehaviors = if (checked)
                                                sleepOnboardBehaviors - opt
                                            else
                                                sleepOnboardBehaviors + opt
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Icon(icon, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary.copy(alpha = if (disabled) 0.4f else 1f))
                                    Text(opt, Modifier.weight(1f).padding(horizontal = 8.dp), fontSize = 13.sp,
                                        color = if (disabled) MaterialTheme.colorScheme.onSurfaceVariant.copy(0.4f)
                                                else MaterialTheme.colorScheme.onSurface)
                                    if (checked) Icon(Icons.Filled.Check, null,
                                        tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    when (sleepOnboardStep) {
                        0 -> sleepOnboardStep = 1
                        1 -> sleepOnboardStep = 2
                        else -> {
                            // Save and close
                            val nightGoal   = sleepOnboardTarget
                            val napGoal     = sleepOnboardNapTarget
                            val isNone      = NONE_SENTINEL in sleepOnboardBehaviors
                            val behaviors   = if (isNone) emptyList()
                                             else sleepOnboardBehaviors.filter { it != NONE_SENTINEL }
                            coroutineScope.launch {
                                dataStoreRepo.saveSleepOnboarding(nightGoal, behaviors, napGoal)
                            }
                            sleepTargetHours    = nightGoal
                            sleepNapTargetHours = napGoal
                            sleepBehaviors      = behaviors
                            sleepBehaviorsNone  = isNone
                            showSleepOnboard    = false
                        }
                    }
                }, shape = RoundedCornerShape(12.dp)) {
                    Text(when (sleepOnboardStep) { 0, 1 -> "Next"; else -> "Done" })
                }
            },
            dismissButton = if (sleepOnboardStep > 0) {
                { TextButton(onClick = { sleepOnboardStep-- }) { Text("← Back") } }
            } else {
                { TextButton({ skippedSleepSetup = true; showSleepOnboard = false }) { Text("Later") } }
            }
        )
    }

    val activityLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()) { hasActivity = it }

    LazyColumn(Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { DetailTitle("Today’s vitals") }
        item {
            val sleep = hcSnap?.sleep
            val napMode = (sleep?.napCount ?: 0) > 0 &&
                sleep?.mode == com.kakao.taxi.data.repository.HealthConnectRepository.SleepDisplayMode.TODAY_NAP
            val estimatedNap = sleep == null && !isSleepingNow && estimatedSleepH in 0.25f..3.99f && hour > 9
            val recordedNight = sleep?.primary?.actualMinutes?.takeIf { it > 0 }?.div(60f)
            val night = if (napMode || estimatedNap) 0f else recordedNight ?: estimatedSleepH
            val nap = when {
                napMode -> sleep.todayNaps.sumOf { it.actualMinutes } / 60f
                estimatedNap -> estimatedSleepH
                else -> 0f
            }
            VitalsOverview(
                dailyActivity, screenUsage?.first.takeIf { hasUsage }, night, nap, sleepTargetHours,
                sleepNapTargetHours, isSleepingNow,
                editSleep = { showSleepOnboard = true; sleepOnboardStep = 0 },
                enableSteps = { activityLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION) },
                enableUsage = { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }.takeUnless { hasUsage }
            )
        }
        item { ActivityDetails(dailyActivity) }
        if (stepCount > 0 || (hasUsage && totalScreenMin > 0)) item {
            BriefCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Today’s insight", style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary)
                    if (stepCount > 0) SummaryText(when {
                        stepCount >= 8000 -> "You reached your step goal today."
                        stepCount >= 5000 -> "You’re getting close to your step goal."
                        else -> "A short walk could help you get closer to your step goal."
                    })
                    if (hasUsage && totalScreenMin > 0) {
                        val difference = totalScreenMin - 120
                        SummaryText(when {
                            difference > 0 -> "Screen time is ${vitalDuration(difference)} over your limit."
                            difference < 0 -> "You have ${vitalDuration(-difference)} left before your screen time limit."
                            else -> "You’ve reached your screen time limit."
                        })
                    }
                }
            }
        }

        // ── Hydration tracker with +/- ─────────────────────────────────
        item {
            BriefCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {

                    // Header row
                    Row(Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.WaterDrop, null, tint = MaterialTheme.colorScheme.primary)
                            Text("Hydration", fontSize = 15.sp, fontWeight = FontWeight.Bold,
                                letterSpacing = 0.sp, color = MaterialTheme.colorScheme.primary)
                        }
                        val hydMsg = when {
                            waterCups >= 8 -> "Goal met!"
                            hour < 10      -> "Morning — start hydrating"
                            hour in 10..13 -> "Midday check"
                            hour in 14..17 -> "Afternoon boost"
                            else           -> "Evening — wind down"
                        }
                        Text(hydMsg, Modifier.weight(1f), textAlign = TextAlign.End, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    // Cup icons row
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        repeat(8) { i ->
                            val filled = i < waterCups
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (filled) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outline.copy(0.12f)
                                    )
                                    .clickable {
                                        setWater(if (filled && i == waterCups - 1) waterCups - 1 else i + 1)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(if (filled) Icons.Default.WaterDrop else Icons.Outlined.WaterDrop,
                                    contentDescription = "Glass ${i + 1}, ${if (filled) "full" else "empty"}",
                                    modifier = Modifier.size(20.dp),
                                    tint = if (filled) MaterialTheme.colorScheme.onPrimary
                                           else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }

                    // +/- control row
                    Row(Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {

                        // Minus button
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (waterCups > 0) MaterialTheme.colorScheme.primary.copy(0.12f)
                                    else MaterialTheme.colorScheme.outline.copy(0.08f)
                                )
                                .clickable(enabled = waterCups > 0) { setWater(waterCups - 1) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Remove, "Remove a glass",
                                tint = if (waterCups > 0) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(0.3f))
                        }

                        // Count + label
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("$waterCups / 8", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface)
                            Text("glasses today", fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }

                        // Plus button
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (waterCups < 8) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outline.copy(0.08f)
                                )
                                .clickable(enabled = waterCups < 8) { setWater(waterCups + 1) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Add, "Add a glass",
                                tint = if (waterCups < 8) MaterialTheme.colorScheme.onPrimary
                                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(0.3f))
                        }
                    }

                    // Progress bar
                    val waterFrac = (waterCups / 8f).coerceIn(0f, 1f)
                    var wBarVis by remember { mutableStateOf(false) }
                    LaunchedEffect(Unit) { kotlinx.coroutines.delay(200L); wBarVis = true }
                    val animWater by animateFloatAsState(if (wBarVis) waterFrac else 0f,
                        tween(700, easing = FastOutSlowInEasing), label = "water")
                    Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.outline.copy(0.12f))) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(animWater)
                            .clip(RoundedCornerShape(50))
                            .background(Brush.horizontalGradient(listOf(Color(0xFF81D4FA), Color(0xFF0288D1)))))
                    }
                }
            }
        }

        // ── App usage breakdown ────────────────────────────────────────
        if (hasUsage && topApps.isNotEmpty()) {
            item {
                BriefCard(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.BarChart, null, tint = MaterialTheme.colorScheme.primary)
                                Text("App usage today", fontSize = 15.sp, fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.sp, color = MaterialTheme.colorScheme.primary)
                            }
                            val totalH = totalScreenMin / 60; val totalM = totalScreenMin % 60
                            Text(if (totalH > 0) "${totalH}h ${totalM}m total" else "${totalM}m total",
                                fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        val maxMin = topApps.maxOfOrNull { it.minutesUsed } ?: 1L
                        topApps.forEachIndexed { i, app -> AppUsageBar(app, maxMin, i) }
                    }
                }
            }
        }

        item {
            val tips = healthTips(stepCount, estimatedSleepH, waterCups, hour)
            BriefCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Outlined.Lightbulb, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(if (tips.size == 1) "Today's health tip" else "Today's health tips",
                            fontSize = 15.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                    tips.forEach { (icon, message) ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(icon, null, Modifier.size(22.dp).padding(2.dp), tint = MaterialTheme.colorScheme.primary)
                            Text(message, fontSize = 14.sp, lineHeight = 20.sp, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        }

        // ── Health Connect status dashboard (always visible) ──────────
        item {
            var launchFailed by remember { mutableStateOf(false) }
            val connected = hcAvailable && (hcSnap != null || hcEverGranted)
            val hcStatusText = when {
                hcRepo.needsUpdate    -> "Needs update"
                !hcAvailable          -> "Not available on device"
                hcSnap != null        -> "Connected"
                hcEverGranted         -> "Connected — refreshing…"
                launchFailed          -> "Unable to open permissions"
                else                  -> "Not connected"
            }

            BriefCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {

                    // Header row
                    Row(Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Icon(painterResource(R.drawable.ic_brief_heart), null,
                                Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
                            Column(Modifier.weight(1f)) {
                                Text("Health Connect", fontSize = 15.sp, lineHeight = 20.sp,
                                    fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                Text(hcStatusText, fontSize = 12.sp, lineHeight = 18.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (!hcAvailable) {
                            if (hcRepo.needsUpdate) {
                                TextButton(onClick = {
                                    val intent = android.content.Intent(android.content.Intent.ACTION_VIEW,
                                        android.net.Uri.parse("market://details?id=com.google.android.apps.healthdata"))
                                    context.startActivity(intent)
                                }) { Text("Update", fontSize = 12.sp) }
                            }
                        } else if (hcSnap == null && !hcEverGranted) {
                            FilledTonalButton(onClick = {
                                launchFailed = false
                                try { hcPermLauncher.launch(hcRepo.requestedPermissions) }
                                catch (_: Exception) { launchFailed = true }
                            }) { Text("Connect", fontSize = 12.sp) }
                        } else {
                            TextButton(onClick = {
                                coroutineScope.launch {
                                    hcSnap = null  // show loading state briefly
                                    hcSnap = healthAggregator.getBestHealthSnapshot()
                                    hcSnap?.sleep?.primary?.let { primary ->
                                        if (primary.actualMinutes > 0) estimatedSleepH = primary.actualMinutes / 60f
                                    }
                                }
                            }) { Text("Refresh", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                    }

                    // Data signals grid — shows every metric with live/no-data indicator
                    val snap = hcSnap
                    val metrics = listOf(
                        HealthMetric(R.drawable.ic_brief_steps, "Steps", Color(0xff20ad7b),
                            snap?.steps?.takeIf { it >= 0 }?.let { "%,d".format(it) }),
                        HealthMetric(R.drawable.ic_brief_heart, "Heart rate", Color(0xffe34c68),
                            snap?.heartRate?.let { "${it.latestBpm} bpm" }),
                        HealthMetric(R.drawable.ic_brief_oxygen, "SpO₂", Color(0xff4087ec),
                            snap?.spO2?.let { "%.1f%%".format(it) }),
                        HealthMetric(R.drawable.ic_brief_sleep, "Sleep", Color(0xff8965dd),
                            snap?.sleep?.primary?.let { vitalDuration(it.actualMinutes) }),
                        HealthMetric(R.drawable.ic_brief_calories, "Calories", Color(0xfff47a35),
                            snap?.calories?.takeIf { it > 0 }?.let { "${it.toInt()} kcal" }),
                        HealthMetric(R.drawable.ic_brief_distance, "Distance", Color(0xff159da9),
                            snap?.distanceKm?.takeIf { it > 0 }?.let { "%.2f km".format(it) })
                    )
                    if (connected && snap != null) HealthMetricGrid(metrics)
                    else if (hcAvailable && !connected) Text("Connect to see your steps, heart rate, blood oxygen, sleep, calories and distance in one place.",
                        fontSize = 14.sp, lineHeight = 20.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    if (connected && snap != null) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(0.12f))
                        if (metrics.any { it.value != null }) {
                            Row(Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFF4CAF50)))
                                    Text("Data bridge active", fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text("via Health Connect", fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(0.4f))
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Warning, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                                    Text("No data source paired", fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold, letterSpacing = 0.sp,
                                        color = Color(0xFFFFA726))
                                }
                                Text(
                                    "Health Connect is a data bridge — it needs a paired fitness app writing into it. Install one below and enable HC sync in its settings:",
                                    fontSize = 11.sp, lineHeight = 16.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                data class HcSrc(val icon: ImageVector, val name: String, val setupSteps: String, val dataTypes: String, val pkg: String, val uri: String)
                                listOf(
                                    HcSrc(Icons.Default.BarChart, "Google Fit",
                                        "Profile → Settings → Health Connect → Allow all",
                                        "Steps · Calories · Heart Rate · Sleep · Distance",
                                        "com.google.android.apps.fitness","https://fit.google.com"),
                                    HcSrc(Icons.Default.Bolt, "Samsung Health",
                                        "Menu → Settings → Connected services → Health Connect → Allow all",
                                        "Steps · Sleep stages · Heart Rate · SpO₂ · Calories",
                                        "com.sec.android.app.shealth",""),
                                    HcSrc(Icons.Default.Favorite, "Fitbit",
                                        "Today tab → Settings → Health Connect → Turn on & sync all",
                                        "Steps · Sleep · Heart Rate · Calories · Distance",
                                        "com.fitbit.FitbitMobile","fitbit://settings"),
                                    HcSrc(Icons.AutoMirrored.Filled.DirectionsRun, "Strava",
                                        "You → Settings → Health Connect → Enable",
                                        "Distance · Calories · Active minutes",
                                        "com.strava",""),
                                ).forEach { src ->
                                    val installed = try { context.packageManager.getPackageInfo(src.pkg, 0); true } catch (_: Exception) { false }
                                    Surface(shape = RoundedCornerShape(14.dp),
                                        color = if (installed) MaterialTheme.colorScheme.surface
                                                else MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
                                        modifier = Modifier.fillMaxWidth().clickable {
                                            try {
                                                if (installed && src.uri.isNotEmpty())
                                                    context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(src.uri)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                                                else if (installed)
                                                    context.startActivity(context.packageManager.getLaunchIntentForPackage(src.pkg)?.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                                                else
                                                    context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("market://details?id=${src.pkg}")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                                            } catch (_: Exception) {}
                                        }) {
                                        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
                                            verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                            Row(Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically) {
                                                Icon(src.icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
                                                Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                                                    Text(src.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                                    Text(src.dataTypes, fontSize = 12.sp, lineHeight = 16.sp,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                                Icon(if (installed) Icons.AutoMirrored.Filled.OpenInNew else Icons.Default.Download,
                                                    null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                                Text(if (installed) "Open" else "Install", Modifier.padding(start = 4.dp),
                                                    fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.primary)
                                            }
                                            // Setup steps
                                            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                                .background(MaterialTheme.colorScheme.background.copy(0.6f))
                                                .padding(horizontal = 10.dp, vertical = 6.dp)) {
                                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    Icon(Icons.AutoMirrored.Filled.Assignment, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                                    Text(src.setupSteps, fontSize = 9.5.sp,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        lineHeight = 14.sp)
                                                }
                                            }
                                        }
                                    }
                                }
                                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF1565C0).copy(0.08f))
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Default.Info, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                    Text("After syncing, tap Refresh above. Data may take a few minutes to appear in Health Connect.",
                                        fontSize = 10.sp, lineHeight = 14.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(0.65f))
                                }
                            }
                        }
                    }
                }
            }
        }

        // ── Detailed HC cards (only when connected) ────────────────────
        val snap = hcSnap
        if (snap != null) {

            // Heart rate detail card
            snap.heartRate?.let { hr ->
                item {
                    BriefCard(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Icon(painterResource(R.drawable.ic_brief_heart), null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
                                Text("Heart rate", fontSize = 15.sp, fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.sp, color = Color(0xFFEF5350))
                                Spacer(Modifier.weight(1f))
                                Icon(Icons.Default.Circle, null, Modifier.size(8.dp), tint = Color(0xFFEF5350))
                                Text("live", fontSize = 9.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                listOf(
                                    Triple("resting",  "${hr.restingBpm}", Color(0xFF42A5F5)),
                                    Triple("now",      "${hr.latestBpm}",  Color(0xFFEF5350)),
                                    Triple("avg",      "${hr.avgBpm}",     Color(0xFFFFA726)),
                                    Triple("max",      "${hr.maxBpm}",     Color(0xFFAB47BC))
                                ).forEach { (lbl, value, clr) ->
                                    Column(horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(value, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = clr)
                                        Text("bpm", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(lbl, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // SpO2 card
            snap.spO2?.let { spo2 ->
                item {
                    BriefCard(modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(18.dp), horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Icon(painterResource(R.drawable.ic_brief_oxygen), null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
                                Column {
                                    Text("Blood oxygen", fontSize = 15.sp, fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.sp, color = Color(0xFF2196F3))
                                    Text("SpO\u2082 — latest reading", fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("${"%.1f".format(spo2)}%", fontSize = 28.sp,
                                    fontWeight = FontWeight.ExtraBold, color = Color(0xFF2196F3))
                                val (status, statusColor) = when {
                                    spo2 >= 95 -> "Normal" to Color(0xFF4CAF50)
                                    spo2 >= 90 -> "Low — rest" to Color(0xFFFFA726)
                                    else       -> "Very low!" to Color(0xFFEF5350)
                                }
                                Text(status, fontSize = 11.sp, color = statusColor, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            // ── Night sleep card — always shown when HC connected ──────
            item {
                @Composable
                fun SleepStageRow(label: String, min: Long, color: Color, totalMin: Long) {
                    if (min <= 0L) return
                    val frac = (min.toFloat() / totalMin.coerceAtLeast(1)).coerceIn(0f, 1f)
                    Row(Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(label, fontSize = 11.sp, modifier = Modifier.width(42.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.surface)) {
                            Box(Modifier.fillMaxHeight().fillMaxWidth(frac)
                                .background(color, RoundedCornerShape(4.dp)))
                        }
                        Text("${min}m", fontSize = 11.sp, modifier = Modifier.width(34.dp),
                            textAlign = TextAlign.End,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                val night = snap.sleep?.primary

                BriefCard(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {

                        // Header
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Icon(painterResource(R.drawable.ic_brief_sleep), null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
                                Column {
                                    Text("Night sleep", fontSize = 15.sp, fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.sp, color = Color(0xFF7C4DFF))
                                    if (night?.sessionStart != null && night.sessionEnd != null) {
                                        val fmt = java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault())
                                        Text("${fmt.format(java.util.Date(night.sessionStart.toEpochMilli()))} – ${fmt.format(java.util.Date(night.sessionEnd.toEpochMilli()))}",
                                            fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    } else if (isSleepingNow) {
                                        Text("live session · screen-off gap",
                                            fontSize = 10.sp, color = Color(0xFF5C6BC0).copy(0.8f))
                                    } else if (estimatedSleepH > 0f) {
                                        Text("native detection · no wearable needed",
                                            fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                if (night != null) {
                                    Text("${"%.1f".format(night.actualMinutes / 60f)}h actual",
                                        fontSize = 13.sp, fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFF7C4DFF))
                                    Text("${"%.1f".format(night.totalMinutes / 60f)}h in bed",
                                        fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                } else if (estimatedSleepH > 0f) {
                                    Text("${"%.1f".format(estimatedSleepH)}h",
                                        fontSize = 13.sp, fontWeight = FontWeight.ExtraBold,
                                        color = if (isSleepingNow) Color(0xFF5C6BC0) else Color(0xFF7C4DFF))
                                    Text(if (isSleepingNow) "sleeping now" else "estimated",
                                        fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                } else {
                                    Text("...", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(0.35f))
                                }
                            }
                        }

                        if (night != null) {
                            // HC has real sleep data — show efficiency + stages
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Sleep efficiency", fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    val effColor = when {
                                        night.efficiency >= 85 -> Color(0xFF4CAF50)
                                        night.efficiency >= 70 -> Color(0xFFFFA726)
                                        else                   -> Color(0xFFEF5350)
                                    }
                                    Text("${night.efficiency}%", fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold, color = effColor)
                                }
                                val animEff by animateFloatAsState(night.efficiency / 100f,
                                    tween(800, easing = FastOutSlowInEasing), label = "eff")
                                Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                                    .background(MaterialTheme.colorScheme.surface)) {
                                    Box(Modifier.fillMaxHeight().fillMaxWidth(animEff)
                                        .background(
                                            when {
                                                night.efficiency >= 85 -> Color(0xFF4CAF50)
                                                night.efficiency >= 70 -> Color(0xFFFFA726)
                                                else                   -> Color(0xFFEF5350)
                                            }, RoundedCornerShape(3.dp)))
                                }
                            }
                            if (night.hasStageData && (night.deepMinutes + night.remMinutes + night.lightMinutes) > 0) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(0.12f))
                                SleepStageRow("Deep",  night.deepMinutes,  Color(0xFF3F51B5), night.totalMinutes)
                                SleepStageRow("REM",   night.remMinutes,   Color(0xFF9C27B0), night.totalMinutes)
                                SleepStageRow("Light", night.lightMinutes, Color(0xFF5C6BC0), night.totalMinutes)
                                if (night.awakMinutes > 0)
                                    SleepStageRow("Awake", night.awakMinutes, Color(0xFFFF9800), night.totalMinutes)
                            } else {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(0.12f))
                                SleepStageRow("Sleep", night.actualMinutes, Color(0xFF7C4DFF), night.totalMinutes)
                                if (night.totalMinutes > night.actualMinutes)
                                    SleepStageRow("In bed", night.totalMinutes - night.actualMinutes, Color(0xFF455A64), night.totalMinutes)
                            }
                        } else {
                            // ── Native scoring fallback — never show "no data" ──────────
                            // Uses estimatedSleepH + isSleepingNow from the screen-off
                            // gap scoring engine (no Samsung Health required)
                            val nativeH   = estimatedSleepH
                            val sleeping  = isSleepingNow
                            val nativeFrac = (nativeH / sleepTargetHours).coerceIn(0f, 1f)
                            val nativeMin = (nativeH * 60).toLong()
                            val goalMin   = (sleepTargetHours * 60).toLong()

                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(0.12f))

                            // Efficiency approximation from native data
                            if (nativeH > 0f) {
                                val approxEff = ((nativeH / sleepTargetHours) * 100f).toInt().coerceIn(0, 100)
                                val effColor  = when {
                                    approxEff >= 85 -> Color(0xFF4CAF50)
                                    approxEff >= 65 -> Color(0xFFFFA726)
                                    else            -> Color(0xFFEF5350)
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("vs. goal (${sleepTargetHours.let { if (it == it.toLong().toFloat()) "${it.toInt()}h" else "${it}h" }})",
                                            fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text("$approxEff%", fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold, color = effColor)
                                    }
                                    val animNatEff by animateFloatAsState(nativeFrac,
                                        tween(800, easing = FastOutSlowInEasing), label = "natEff")
                                    Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                                        .background(MaterialTheme.colorScheme.surface)) {
                                        Box(Modifier.fillMaxHeight().fillMaxWidth(animNatEff)
                                            .background(effColor, RoundedCornerShape(3.dp)))
                                    }
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(0.12f))

                                // Native sleep bar (treated as single block — no stage data)
                                SleepStageRow(
                                    label = if (sleeping) "Active" else "Sleep",
                                    min   = nativeMin,
                                    color = if (sleeping) Color(0xFF5C6BC0) else Color(0xFF7C4DFF),
                                    totalMin = goalMin.coerceAtLeast(nativeMin)
                                )
                                if (!sleeping && nativeMin < goalMin) {
                                    SleepStageRow(
                                        label    = "Deficit",
                                        min      = goalMin - nativeMin,
                                        color    = Color(0xFF455A64),
                                        totalMin = goalMin
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(if (sleeping) Icons.Default.Timer else Icons.Default.Smartphone, null, Modifier.size(16.dp))
                                    Text(if (sleeping) "Live — screen-off session in progress" else "Estimated from screen-off pattern",
                                        fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            } else {
                                // Still detecting — show a neutral waiting state
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    LinearProgressIndicator(
                                        modifier = Modifier.weight(1f).height(3.dp).clip(RoundedCornerShape(2.dp)),
                                        color = Color(0xFF7C4DFF).copy(0.6f)
                                    )
                                }
                                Text(
                                    "Detecting sleep… will show once a screen-off gap ≥ 1h is found after 8 PM.",
                                    fontSize = 10.sp, lineHeight = 15.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(0.55f)
                                )
                            }
                        }
                    }   // Column
                }       // Card
            }           // item

            // ── Naps card ──────────────────────────────────────────────
            if ((snap.sleep?.napCount ?: 0) > 0) {
                item {
                    BriefCard(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.WbSunny, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                                Text("Day naps", fontSize = 15.sp, fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.sp, color = Color(0xFFFFA726))
                                Spacer(Modifier.weight(1f))
                                Text("${snap.sleep!!.napCount} nap${if (snap.sleep.napCount > 1) "s" else ""}",
                                    fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            snap.sleep!!.todayNaps.forEach { nap ->
                                val fmt = java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault())
                                Surface(shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surface) {
                                    Row(Modifier.fillMaxWidth().padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically) {
                                        Column {
                                            if (nap.sessionStart != null && nap.sessionEnd != null)
                                                Text("${fmt.format(java.util.Date(nap.sessionStart.toEpochMilli()))} – ${fmt.format(java.util.Date(nap.sessionEnd.toEpochMilli()))}",
                                                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface)
                                            Text("${nap.actualMinutes}m sleep / ${nap.totalMinutes}m in bed",
                                                fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Text("${nap.efficiency}%", fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (nap.efficiency >= 80) Color(0xFF4CAF50) else Color(0xFFFFA726))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Calories + Distance from HC
            if (snap.calories > 0 || snap.distanceKm > 0) {
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (snap.calories > 0) {
                            BriefCard(modifier = Modifier.weight(1f)) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(painterResource(R.drawable.ic_brief_calories), null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
                                    Text("${snap.calories.toInt()}", fontSize = 20.sp,
                                        fontWeight = FontWeight.ExtraBold, color = Color(0xFFFF5722))
                                    Text("kcal burned", fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("from Health Connect", fontSize = 9.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(0.45f))
                                }
                            }
                        }
                        if (snap.distanceKm > 0) {
                            BriefCard(modifier = Modifier.weight(1f)) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(painterResource(R.drawable.ic_brief_distance), null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
                                    Text("${"%.2f".format(snap.distanceKm)}", fontSize = 20.sp,
                                        fontWeight = FontWeight.ExtraBold, color = Color(0xFF4CAF50))
                                    Text("km walked", fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("from Health Connect", fontSize = 9.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(0.45f))
                                }
                            }
                        }
                    }
                }
            }
        }

        // ── Other permissions (activity + usage) ─────────────────────────
        if (!hasActivity || !hasUsage) {
            item {
                BriefCard(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Grant permissions for full tracking",
                            fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface)
                        if (!hasActivity) PermissionRow(Icons.AutoMirrored.Filled.DirectionsWalk, "Physical Activity", "Count your daily steps") {
                            activityLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
                        }
                        if (!hasUsage) PermissionRow(Icons.Default.Smartphone, "Usage Access", "Track screen time & sleep") {
                            context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun PermissionRow(icon: ImageVector, title: String, sub: String, onGrant: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface)
            Text(sub, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TextButton(onGrant) { Text("Grant", fontSize = 12.sp) }
    }
}

// ─── SHARED ───────────────────────────────────────────────────────────
@Composable
fun WarmLoadingScreen(message: String) {
    Box(Modifier.fillMaxSize(), Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, strokeWidth = 3.dp)
            Text(message, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
