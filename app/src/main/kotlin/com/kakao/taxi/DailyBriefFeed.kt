// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.kakao.taxi.data.model.*
import com.kakao.taxi.data.repository.DataStoreRepository
import com.kakao.taxi.data.repository.HealthConnectRepository
import com.kakao.taxi.ui.settings.SettingsActivity
import kotlinx.coroutines.*
import org.koin.core.context.GlobalContext
import java.time.LocalDate

private val ink: Color
    @Composable get() = MaterialTheme.colorScheme.onSurface
private val accent: Color
    @Composable get() = MaterialTheme.colorScheme.primary
private val tile = RoundedCornerShape(24.dp)
private val paper: Color
    @Composable get() = MaterialTheme.colorScheme.surfaceContainerHighest

internal enum class Edition(val title: String, val intro: String, val top: Color, val bottom: Color) {
    Morning("Morning brief", "Start your day with this briefing.", Color(0xFFC2E1FF), Color(0xFFEAF6FF)),
    Midday("Midday brief", "Enjoy the rest of your day.", Color(0xFFD5EED2), Color(0xFFF3F6E3)),
    Evening("Evening brief", "Here's what happened today.", Color(0xFFD4D2FB), Color(0xFFF1EDFD)),
    Night("Late night recap", "Here's what happened today.", Color(0xFFC8D4FA), Color(0xFFEEEBFE))
}

@Composable
internal fun briefEdition(): Edition {
    val override = rememberEditionOverride()
    return override ?: editionFor(com.kakao.taxi.ui.theme.currentPeriod())
}

private fun editionFor(period: com.kakao.taxi.service.BriefArt) = when (period) {
    com.kakao.taxi.service.BriefArt.MORNING -> Edition.Morning
    com.kakao.taxi.service.BriefArt.AFTERNOON -> Edition.Midday
    com.kakao.taxi.service.BriefArt.EVENING -> Edition.Evening
    com.kakao.taxi.service.BriefArt.NIGHT -> Edition.Night
}

internal data class BriefContent(
    val agenda: Agenda, val hour: Int, val edition: Edition, val welcome: String?,
    val daily: DailyActivity, val fresh: Boolean, val signals: Signals, val highlights: DailyHighlights,
    val ai: AiOptions?, val generated: GeneratedBrief?, val insights: PersonalInsights,
    val news: List<NewsArticle>, val busy: Boolean, val ready: Boolean, val speech: String
) {
    val evening get() = edition == Edition.Evening || edition == Edition.Night
    val personal get() = insights.cards
    val preparation get() = personal?.tomorrow.orEmpty().ifBlank { generated?.tomorrow.orEmpty() }
}

// Keep calendar, sensor and Gemini subscriptions shared while moving between views.
@Composable
internal fun rememberBriefContent(
    state: BriefState,
    personalRefresh: Int,
    editionOverride: Edition? = null
): BriefContent {
    val context = LocalContext.current
    val agenda = rememberAgenda(state.isLoading)
    val localTime = java.time.Instant.ofEpochMilli(agenda.now).atZone(java.time.ZoneId.systemDefault())
    val hour = localTime.hour
    val edition = editionOverride ?: editionFor(com.kakao.taxi.service.BriefArt.atHour(hour))
    val welcome = preferredGreeting(edition)
    val w = state.weather
    val stepAccess = context.allowed(Manifest.permission.ACTIVITY_RECOGNITION)
    val reading = rememberDailyActivity(agenda.date, if (stepAccess) rememberStepCount(agenda.date) else null)
    val daily = reading.daily
    val steps = daily.steps
    val fresh = state.hasFreshWeather(agenda.now)
    val signals = remember(agenda.now, agenda.events, w, fresh) {
        context.signals(agenda.now, agenda.events.orEmpty(), null,
            if (fresh) w.outlook() else "", if (fresh) w.nextSunEvent else "")
    }
    val scope = "${agenda.date}:$edition"
    val next = agenda.events?.firstOrNull { it.time != null && it.begin > agenda.now }
    val facts = signals.copy(steps = steps?.toLong()).dailyHighlights(scope, w.cityId ?: w.cityName, next)
    val highlights = rememberHighlights(scope, facts)
    val highlight = highlights.visible.firstOrNull()?.fact?.slide
    val ai = rememberAiOptions()
    val period = periodAt(hour)
    val generated = state.summary.generated?.takeIf {
        ai != null && it.edition == period && agenda.now - state.summaryAt in -60_000L..5_400_000L &&
            state.summaryAt >= state.weatherAt && state.summaryAt >= state.newsAt &&
            java.time.Instant.ofEpochMilli(state.summaryAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate() == agenda.date
    }
    val request = personalRequest(ai, agenda.date, period, personalRefresh)
    val insights = rememberPersonalCards(request, state, signals, reading, agenda)
    val weather = if (!fresh || w.forecast.isEmpty()) "" else
        "${w.condition}. High ${w.high}°C, low ${w.low}°C."
    val news = remember(state.news) {
        state.news.filter { it.url.startsWith("https://") || it.url.startsWith("http://") }
            .distinctBy { it.title.substringBeforeLast(" - ").lowercase().trim() }
    }
    val busy = state.isLoading || (state.lastUpdated == 0L && state.error == null)
    val ready = !busy || weather.isNotBlank() || news.isNotEmpty() || insights.cards != null
    val speech = listOf(edition.title, welcome.orEmpty().trimEnd('.'),
        highlight?.let { "${it.title}. ${it.subtitle}" } ?: if (welcome == null) edition.intro else "",
        state.error?.substringBefore(".").orEmpty(), if (weather.isBlank()) "" else "Weather in ${w.cityName}. $weather. ${w.nextSunEvent}",
        news.take(3).joinToString(". ") { it.title }, state.summary.daySummary)
        .filter { it.isNotBlank() }.joinToString(". ")
    return BriefContent(agenda, hour, edition, welcome, daily, fresh, signals, highlights,
        ai, generated, insights, news, busy, ready, speech)
}

@Composable
internal fun BriefOpening(
    state: BriefState,
    content: BriefContent,
    entrance: BriefEntrance,
    onDetail: (Int) -> Unit,
    includeTomorrow: Boolean = true
) = with(content) {
    val headerReady = remember(edition) { ready }
    val period = periodAt(hour)
    val highlight = highlights.visible.firstOrNull()?.fact?.slide
    val aiTitle = if (personal?.highlight.isNullOrBlank()) generated?.title.orEmpty() else personal?.title.orEmpty()
    val aiHighlight = personal?.highlight.orEmpty().ifBlank { generated?.highlight.orEmpty() }
    val plan = personal?.plan.orEmpty().ifBlank { generated?.plan.orEmpty() }
    Row(Modifier.fillMaxWidth().then(if (headerReady) entrance.detail(0) else Modifier).padding(start = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(edition.title, Modifier.weight(1f), color = ink, fontSize = 33.sp, lineHeight = 38.sp,
            letterSpacing = (-0.5).sp, fontWeight = FontWeight.Bold)
        AudioBrief(speech, tint = ink)
    }
    val intro = welcome ?: edition.intro.takeIf { highlight == null && aiHighlight.isBlank() }
    if (intro != null) {
        Text(intro, (if (headerReady) entrance.detail(80) else Modifier).padding(start = 6.dp, top = 3.dp), color = ink, fontSize = 18.sp, lineHeight = 24.sp)
    }
    val keepLocal = highlights.visible.isNotEmpty() || highlights.hidden > 0
    val battery = personal?.battery.orEmpty()
    if (keepLocal || aiHighlight.isNotBlank() || plan.isNotBlank() || battery.isNotBlank() || insights.message != null) {
        Column(
            (if (headerReady) entrance.card(120) else Modifier)
                .fillMaxWidth().padding(top = 12.dp).clip(tile).background(paper).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (keepLocal) HighlightList(highlights, onDetail)
            var position = 0
            if (aiHighlight.isNotBlank()) {
                Column(Modifier.insightEntrance(aiHighlight, position++)) {
                    GeminiLabel(if (keepLocal) "Smart highlight" else aiTitle.ifBlank { "Smart highlight" }, accent)
                    Text(aiHighlight, color = ink, fontSize = 15.sp, lineHeight = 21.sp)
                }
            }
            if (plan.isNotBlank()) {
                Column(Modifier.insightEntrance(plan, position++)) {
                    GeminiLabel(period, accent)
                    Text(plan, color = ink, fontSize = 16.sp, lineHeight = 22.sp)
                    if (agenda.granted) {
                        personal?.plannedEvents(agenda.events, agenda.now)?.forEach { event ->
                            Row(
                                Modifier.fillMaxWidth().padding(top = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(event.time.orEmpty(), Modifier.alignByBaseline(), color = accent,
                                    fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Text(event.title, Modifier.weight(1f).alignByBaseline(), color = ink,
                                    fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }
            if (battery.isNotBlank()) {
                Column(Modifier.insightEntrance(battery, position)) {
                    GeminiLabel("Battery", accent)
                    Text(battery, color = ink, fontSize = 15.sp, lineHeight = 21.sp)
                }
            }
            insights.message?.let { message ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(message, Modifier.weight(1f), color = ink, fontSize = 14.sp, lineHeight = 19.sp)
                    insights.retry?.let { retry -> TextButton(onClick = retry) { Text("Retry", color = accent) } }
                }
            }
        }
    }
    if (includeTomorrow && evening) TomorrowPreview(agenda, state, preparation, entrance, 300)
}

/**
 * Full-bleed Samsung One UI 7 Now Brief feed reproducing Morning brief, Midday brief,
 * Evening brief, and Late night recap from the Galaxy S25 video.
 */
@Composable
internal fun DailyBriefFeed(
    opening: BriefOpening,
    state: BriefState,
    content: BriefContent,
    onRefresh: () -> Unit,
    onDetail: (Int) -> Unit,
    onArticle: (NewsArticle) -> Unit,
    dark: Boolean,
    oled: Boolean,
    weatherEnabled: Boolean,
    locationLabel: String,
    chooseLocation: () -> Unit,
    layout: FeedLayout,
    edit: () -> Unit,
    onOpenSettings: (String?) -> Unit = {}
) = with(content) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val scope = rememberCoroutineScope()
    val w = state.weather
    val palette = rememberSamsungPalette(edition, dark, oled)
    val categories = rememberEnabledCategories()
    val entrance = opening.cards
    val list = rememberLazyListState()
    val compact = layout.compact
    val gap = if (compact) 16.dp else 22.dp
    val tasks = rememberTasks()
    val coupons = rememberCoupons(agenda.date)

    // Scroll back to top and replay Galaxy AI reveal once when switching edition
    var displayedEdition by rememberSaveable { mutableStateOf(edition.name) }
    LaunchedEffect(edition) {
        if (displayedEdition != edition.name) {
            list.scrollToItem(0)
            displayedEdition = edition.name
        }
    }

    // Real Energy Score factors from Health Connect + DataStore sleep logs
    val energyScore by produceState(
        computeEnergyScore(null, daily.steps, null, daily.minutes),
        daily, lifecycle
    ) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            value = withContext(Dispatchers.IO) {
                val koin = GlobalContext.get()
                val hc = koin.get<HealthConnectRepository>()
                val store = koin.get<DataStoreRepository>()
                val hcSleepMin = runCatching { hc.overnightSleep()?.actualMinutes }.getOrNull()
                val storeSleepHrs = runCatching { store.loadTodaySleepHours() }.getOrDefault(0f)
                val sleepHours = when {
                    hcSleepMin != null && hcSleepMin > 0 -> hcSleepMin / 60f
                    storeSleepHrs > 0f -> storeSleepHrs
                    else -> null
                }
                val hrFacts = runCatching { hc.heartFacts() }.getOrDefault(emptyMap())
                val resting = (hrFacts["averageRestingBpm"] as? Number)?.toInt()
                    ?: (hrFacts["averageBpm"] as? Number)?.toInt()
                computeEnergyScore(sleepHours, daily.steps, resting, daily.minutes)
            }
        }
    }

    // Real Gallery Moments loader (with optional permission request)
    var hasGallery by remember { mutableStateOf(context.allowed(galleryPermission())) }
    var moments by remember { mutableStateOf<List<MomentPhoto>>(emptyList()) }
    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasGallery = granted
        if (granted) scope.launch { moments = context.loadTodayMoments() }
    }
    LaunchedEffect(hasGallery, edition) {
        if (hasGallery && (edition == Edition.Evening || edition == Edition.Night)) {
            moments = context.loadTodayMoments()
        }
    }

    // Digital Wellbeing screen time
    val screenTimeMin by produceState<Long?>(null, lifecycle, edition) {
        value = withContext(Dispatchers.IO) {
            if (hasUsageAccess(context)) getScreenTimeMinutesToday(context) else null
        }
    }

    var showCouponDialog by remember { mutableStateOf(false) }
    var showInfoSheet by remember { mutableStateOf(false) }

    var pulled by remember { mutableStateOf(false) }
    LaunchedEffect(state.isLoading) { if (!state.isLoading) pulled = false }

    val activeCoupon = remember(coupons, agenda.date) {
        coupons.filterNot { it.used }.minByOrNull { it.expiresOn }
    }

    val colorScheme = com.kakao.taxi.ui.theme.briefColors(dark, oled).copy(
        primary = palette.accent,
        onSurface = palette.ink,
        onSurfaceVariant = palette.inkMuted,
        surfaceContainerHighest = palette.cardSurface
    )

    val subtitleText = welcome ?: edition.intro
    val showWeather = BriefContentCategory.Travel in categories || BriefContentCategory.GalleryStories in categories
    val showHealth = BriefContentCategory.HealthAndWellness in categories
    val showEvents = BriefContentCategory.EventsAndTasks in categories
    val showFinance = BriefContentCategory.Finance in categories
    val showMoments = BriefContentCategory.Moments in categories
    val showWellbeing = BriefContentCategory.DigitalWellbeing in categories
    val showComm = BriefContentCategory.Communication in categories
    val showStories = BriefContentCategory.GalleryStories in categories
    val showTravel = BriefContentCategory.Travel in categories

    val hasAiInsights = highlights.visible.isNotEmpty() || highlights.hidden > 0 ||
        !personal?.highlight.isNullOrBlank() || !generated?.highlight.isNullOrBlank() ||
        !personal?.plan.isNullOrBlank() || !generated?.plan.isNullOrBlank() ||
        !personal?.battery.isNullOrBlank() || insights.message != null

    MaterialTheme(colorScheme = colorScheme) {
        val layoutDir = LocalLayoutDirection.current
        val topInset = WindowInsets.statusBars.union(WindowInsets.displayCutout).asPaddingValues().calculateTopPadding()
        val bottomInset = WindowInsets.navigationBars.union(WindowInsets.displayCutout).asPaddingValues().calculateBottomPadding()
        val cutoutPadding = WindowInsets.displayCutout.asPaddingValues()
        val startInset = cutoutPadding.calculateStartPadding(layoutDir)
        val endInset = cutoutPadding.calculateEndPadding(layoutDir)
        val pullState = rememberPullToRefreshState()
        Box(Modifier.fillMaxSize()) {
            PullToRefreshBox(
                isRefreshing = pulled && state.isLoading,
                onRefresh = {
                    if (!state.isLoading) {
                        pulled = true
                        onRefresh()
                    }
                },
                state = pullState,
                indicator = {
                    PullToRefreshDefaults.Indicator(
                        state = pullState,
                        isRefreshing = pulled && state.isLoading,
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = topInset)
                    )
                },
                modifier = Modifier.fillMaxSize()
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    state = list,
                    contentPadding = PaddingValues(
                        start = 20.dp + startInset,
                        end = 20.dp + endInset,
                        top = topInset + 14.dp,
                        bottom = bottomInset + 86.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(gap)
                ) {
                    // ── SIGNATURE SAMSUNG GALAXY AI SHIMMER HEADER ─────────
                    item("samsung_header") {
                        Column {
                            SamsungBriefHeaderReveal(
                                title = edition.title,
                                subtitle = subtitleText,
                                palette = palette,
                                opening = opening
                            )
                            if (opening.showCards) state.error?.let { message ->
                                Spacer(Modifier.height(10.dp))
                                SamsungBriefCard(palette = palette, onClick = onRefresh) {
                                    Text(
                                        text = message,
                                        color = palette.inkSecondary,
                                        fontSize = 13.5.sp,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (!opening.showCards) return@LazyColumn

                    // ════════════════════════════════════════════════════════
                    // EDITION-AUTHENTIC HERO FLOW (Matches Samsung S25 video!)
                    // ════════════════════════════════════════════════════════
                    when (edition) {
                        Edition.Morning -> {
                            // 1. Morning Weather Summary + Iconic Blue Weather Card (00:20)
                            if (showWeather && FeedCard.Weather in layout.visible) {
                                item("morning_weather") {
                                    Box(entrance.card(220)) {
                                        MorningWeatherSection(
                                            weatherEnabled = weatherEnabled,
                                            weather = w,
                                            advice = generated?.outfit.orEmpty().ifBlank { state.summary.weatherAdvice },
                                            busy = busy,
                                            locationLabel = locationLabel,
                                            palette = palette,
                                            edition = edition,
                                            onOpenWeather = { onDetail(1) },
                                            onChooseLocation = chooseLocation,
                                            onRefresh = onRefresh
                                        )
                                    }
                                }
                            }
                            // 2. Energy Score Card with smiling scalloped cloud mascot (00:20 - 00:23)
                            if (showHealth) {
                                item("morning_energy") {
                                    Box(entrance.card(340)) {
                                        SamsungEnergyScoreCard(
                                            energy = energyScore,
                                            palette = palette,
                                            onOpenVitals = { onDetail(3) }
                                        )
                                    }
                                }
                            }
                            // 3. Events Schedule Card (00:23)
                            if (showEvents && FeedCard.Calendar in layout.visible) {
                                item("morning_events") {
                                    Box(entrance.card(450)) {
                                        SamsungEventsScheduleCard(agenda, palette, compact)
                                    }
                                }
                            }
                        }

                        Edition.Midday -> {
                            // 1. Expiring Coupon Card ("This coupon expires in 3 days", 02:52)
                            if (showFinance && activeCoupon != null) {
                                item("midday_coupon") {
                                    Box(entrance.card(220)) {
                                        SamsungCouponBriefCard(
                                            coupon = activeCoupon,
                                            today = agenda.date,
                                            palette = palette,
                                            onClick = { showCouponDialog = true }
                                        )
                                    }
                                }
                            }
                            // 2. Events Schedule Card
                            if (showEvents && FeedCard.Calendar in layout.visible) {
                                item("midday_events") {
                                    Box(entrance.card(330)) {
                                        SamsungEventsScheduleCard(agenda, palette, compact)
                                    }
                                }
                            }
                            // 3. Weather Card
                            if (showWeather && FeedCard.Weather in layout.visible) {
                                item("midday_weather") {
                                    Box(entrance.card(430)) {
                                        MorningWeatherSection(
                                            weatherEnabled = weatherEnabled,
                                            weather = w,
                                            advice = generated?.outfit.orEmpty().ifBlank { state.summary.weatherAdvice },
                                            busy = busy,
                                            locationLabel = locationLabel,
                                            palette = palette,
                                            edition = edition,
                                            onOpenWeather = { onDetail(1) },
                                            onChooseLocation = chooseLocation,
                                            onRefresh = onRefresh
                                        )
                                    }
                                }
                            }
                            // 4. Daily Activity Card
                            if (showHealth && FeedCard.Activity in layout.visible) {
                                item("midday_activity") {
                                    Box(entrance.card(520)) {
                                        SamsungDailyActivityCard(daily, palette, entrance) { onDetail(3) }
                                    }
                                }
                            }
                        }

                        Edition.Evening, Edition.Night -> {
                            // 1. Memorable Moments Scalloped 3-Photo Collage (03:12 - 03:18)
                            if (showMoments) {
                                item("evening_moments") {
                                    Column(entrance.card(200)) {
                                        SamsungMemorableMomentsCollage(
                                            palette = palette,
                                            photos = moments,
                                            hasGalleryAccess = hasGallery,
                                            onRequestGallery = { galleryLauncher.launch(galleryPermission()) }
                                        )
                                        Spacer(Modifier.height(10.dp))
                                        SamsungNarrativeCaption(
                                            prefix = "Here are some ",
                                            highlight = "memorable moments",
                                            suffix = " from today.",
                                            palette = palette,
                                            shimmerKey = "moments_${edition.name}"
                                        )
                                    }
                                }
                            }
                            // 2. Daily Activity Targets Card with Triple Heart Rings (03:18 - 03:20)
                            if (showHealth && FeedCard.Activity in layout.visible) {
                                item("evening_activity") {
                                    Box(entrance.card(340)) {
                                        SamsungDailyActivityCard(daily, palette, entrance) { onDetail(3) }
                                    }
                                }
                            }
                            // 3. Tomorrow Preview
                            if ((showEvents || showTravel) && FeedCard.Tomorrow in layout.visible) {
                                item("evening_tomorrow") {
                                    Box(entrance.card(460)) {
                                        SamsungTomorrowCard(agenda, state, preparation, palette)
                                    }
                                }
                            }
                            // 4. Digital Wellbeing Screen Time Recap
                            if (showWellbeing && screenTimeMin != null && screenTimeMin!! > 0) {
                                item("evening_wellbeing") {
                                    Box(entrance.card(550)) {
                                        SamsungDigitalWellbeingCard(screenTimeMin!!, palette) { onDetail(3) }
                                    }
                                }
                            }
                            // 5. Weather Card
                            if (showWeather && FeedCard.Weather in layout.visible && w.forecast.isNotEmpty()) {
                                item("evening_weather") {
                                    Box(entrance.card(620)) {
                                        MorningWeatherSection(
                                            weatherEnabled = weatherEnabled,
                                            weather = w,
                                            advice = generated?.outfit.orEmpty().ifBlank { state.summary.weatherAdvice },
                                            busy = busy,
                                            locationLabel = locationLabel,
                                            palette = palette,
                                            edition = edition,
                                            onOpenWeather = { onDetail(1) },
                                            onChooseLocation = chooseLocation,
                                            onRefresh = onRefresh
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // ── SMART HIGHLIGHTS & GEMINI PERSONAL INSIGHTS ────────
                    if (showComm && hasAiInsights) {
                        item("ai_highlights") {
                            Box(entrance.card(560)) {
                                SamsungSmartInsightsCard(content, palette, onDetail)
                            }
                        }
                    }

                    // ── DEPARTURE / TRAVEL ─────────────────────────────────
                    if (showTravel && FeedCard.Trip in layout.visible) {
                        item("trip_card") {
                            Box(entrance.card(600)) { TripCard(agenda.events.orEmpty() + agenda.tomorrow.orEmpty(), agenda.now, state) }
                        }
                    }

                    // ── MY TASKS ───────────────────────────────────────────
                    if (showEvents && FeedCard.Tasks in layout.visible && tasks.isNotEmpty()) {
                        item("tasks_card") {
                            Box(entrance.card(620)) {
                                TodayTasks(tasks, agenda, compact)
                            }
                        }
                    }

                    // ── DAILY ACTIVITY IN MORNING (if user scrolls further) ─
                    if (edition == Edition.Morning && showHealth && FeedCard.Activity in layout.visible && daily.steps != null) {
                        item("morning_activity") {
                            Box(entrance.card(660)) {
                                SamsungDailyActivityCard(daily, palette, entrance) { onDetail(3) }
                            }
                        }
                    }

                    // ── NEWS STORIES ───────────────────────────────────────
                    if (showStories && FeedCard.News in layout.visible && news.isNotEmpty()) {
                        item("news_digest") {
                            Column(entrance.card(700)) {
                                SamsungNarrativeCaption(
                                    prefix = "Catch up on ",
                                    highlight = "today's news",
                                    suffix = ".",
                                    palette = palette,
                                    shimmerKey = "news_${news.size}"
                                )
                                NewsDigest(news, ai, palette, onArticle) { onDetail(2) }
                            }
                        }
                    }

                    // ── PHILIPPINE LOCAL UPDATES ───────────────────────────
                    if (showStories && FeedCard.Philippines in layout.visible) {
                        item("ph_updates") {
                            Box(entrance.card(720)) { PhilippinesCard(news, agenda.now, onArticle) }
                        }
                    }

                    // ── MUSIC FOR THE TIME OF DAY ──────────────────────────
                    if (showStories && FeedCard.Music in layout.visible) {
                        item("music_card") {
                            Column(entrance.card(740)) {
                                MusicSuggestions(edition, palette)
                            }
                        }
                    }

                    // ── WEEKLY RECAP ───────────────────────────────────────
                    if (showHealth && FeedCard.Week in layout.visible && (edition == Edition.Evening || edition == Edition.Night)) {
                        item("week_card") {
                            Box(entrance.card(760)) { WeekCard(agenda.date, daily.steps, tasks) { onDetail(3) } }
                        }
                    }

                    // ── DAILY SUMMARY ──────────────────────────────────────
                    if (showComm && FeedCard.Summary in layout.visible && state.summary.daySummary.isNotBlank()) {
                        item("daily_summary") {
                            Column(entrance.card(780)) {
                                SamsungNarrativeCaption(
                                    prefix = "Your ",
                                    highlight = "daily summary",
                                    suffix = ".",
                                    palette = palette,
                                    shimmerKey = "summary"
                                )
                                SamsungBriefCard(palette = palette, onClick = { onDetail(0) }) {
                                    Text(
                                        text = state.summary.daySummary,
                                        color = palette.ink,
                                        fontSize = 15.sp,
                                        lineHeight = 22.sp,
                                        maxLines = if (compact) 3 else Int.MAX_VALUE,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Smooth top fade beneath the status bar so scrolled content never hard-clips
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(topInset + 20.dp)
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to palette.bgTop,
                                0.62f to palette.bgTop.copy(alpha = 0.85f),
                                1.0f to Color.Transparent
                            )
                        )
                    )
            )

            // Subtle bottom fade behind the floating footer buttons so scrolled text never clashes
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(bottomInset + 76.dp)
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Transparent,
                                0.45f to palette.bgBottom.copy(alpha = 0.72f),
                                1.0f to palette.bgBottom.copy(alpha = 0.94f)
                            )
                        )
                    )
            )

            // ── EXACT SAMSUNG BOTTOM-RIGHT FLOATING FOOTER BUTTONS (00:23, 02:16, 03:18) ──
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .then(entrance.detail(380))
                    .padding(end = 18.dp + endInset, bottom = 14.dp + bottomInset),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SamsungFooterCircleButton(
                    palette = palette,
                    contentDescription = "Brief options and info",
                    onClick = { showInfoSheet = true }
                ) {
                    Icon(
                        Icons.Outlined.ErrorOutline,
                        contentDescription = null,
                        tint = palette.ink,
                        modifier = Modifier.size(21.dp)
                    )
                }
                SamsungFooterCircleButton(
                    palette = palette,
                    contentDescription = "Now brief settings",
                    onClick = { onOpenSettings(null) }
                ) {
                    Icon(
                        Icons.Outlined.Settings,
                        contentDescription = null,
                        tint = palette.ink,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
        }
    }

    // ── COUPON MANAGER SHEET ───────────────────────────────────────────────
    if (showCouponDialog) {
        CouponManagerDialog(
            coupons = coupons,
            today = agenda.date,
            onDismiss = { showCouponDialog = false },
            onSave = { updated -> NowBriefPrefs.saveCoupons(context, updated) }
        )
    }

    // ── (!) BRIEF INFO, EDITION PREVIEW & QUICK ACTIONS SHEET ──────────────
    if (showInfoSheet) {
        NowBriefInfoSheet(
            palette = palette,
            currentEdition = edition,
            speech = speech,
            isLoading = state.isLoading,
            onDismiss = { showInfoSheet = false },
            onRefresh = { showInfoSheet = false; onRefresh() },
            onOpenDetail = { page -> showInfoSheet = false; onDetail(page) },
            onOpenEdit = { showInfoSheet = false; edit() },
            onOpenContentToInclude = { showInfoSheet = false; onOpenSettings("content") }
        )
    }
}

@Composable
private fun MorningWeatherSection(
    weatherEnabled: Boolean,
    weather: WeatherData,
    advice: String,
    busy: Boolean,
    locationLabel: String,
    palette: SamsungBriefPalette,
    edition: Edition,
    onOpenWeather: () -> Unit,
    onChooseLocation: () -> Unit,
    onRefresh: () -> Unit
) {
    when {
        !weatherEnabled -> {
            SamsungBriefCard(palette = palette, onClick = onChooseLocation) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Your local forecast", color = palette.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text("Pick a city or use your approximate location to include weather in your Now brief.",
                        color = palette.inkMuted, fontSize = 13.5.sp, lineHeight = 19.sp)
                    Spacer(Modifier.height(4.dp))
                    Button(onClick = onChooseLocation, shape = CircleShape) {
                        Text("Choose location")
                    }
                }
            }
        }
        weather.forecast.isNotEmpty() -> {
            SamsungWeatherBriefCard(
                weather = weather,
                weatherAdvice = advice,
                palette = palette,
                edition = edition,
                onOpenWeather = onOpenWeather,
                onChooseLocation = onChooseLocation
            )
        }
        else -> {
            SamsungBriefCard(palette = palette, onClick = onRefresh) {
                Row(
                    Modifier.fillMaxWidth().padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (busy) CircularProgressIndicator(Modifier.size(18.dp), color = palette.accent, strokeWidth = 2.dp)
                    Text(
                        text = if (busy) "Getting forecast · $locationLabel" else "Weather unavailable. Tap to retry.",
                        color = palette.ink,
                        fontSize = 14.5.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun SamsungSmartInsightsCard(
    content: BriefContent,
    palette: SamsungBriefPalette,
    onDetail: (Int) -> Unit
) = with(content) {
    val period = periodAt(hour)
    val keepLocal = highlights.visible.isNotEmpty() || highlights.hidden > 0
    val aiTitle = if (personal?.highlight.isNullOrBlank()) generated?.title.orEmpty() else personal?.title.orEmpty()
    val aiHighlight = personal?.highlight.orEmpty().ifBlank { generated?.highlight.orEmpty() }
    val plan = personal?.plan.orEmpty().ifBlank { generated?.plan.orEmpty() }
    val battery = personal?.battery.orEmpty()

    Column(Modifier.fillMaxWidth()) {
        SamsungNarrativeCaption(
            prefix = "Here are your ",
            highlight = "smart highlights",
            suffix = " for today.",
            palette = palette,
            shimmerKey = "insights_${edition.name}"
        )
        SamsungBriefCard(palette = palette) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
                var sectionCount = 0
                @Composable
                fun SectionBreak() {
                    if (sectionCount > 0) {
                        HorizontalDivider(
                            Modifier.padding(vertical = 14.dp),
                            thickness = 0.6.dp,
                            color = palette.ink.copy(alpha = 0.08f)
                        )
                    }
                    sectionCount++
                }

                if (keepLocal) {
                    SectionBreak()
                    HighlightList(highlights, onDetail)
                }
                var position = 0
                if (aiHighlight.isNotBlank()) {
                    SectionBreak()
                    Column(
                        Modifier.insightEntrance(aiHighlight, position++),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        GeminiLabel(if (keepLocal) "Smart highlight" else aiTitle.ifBlank { "Smart highlight" }, palette.accent)
                        Text(aiHighlight, color = palette.ink, fontSize = 14.5.sp, lineHeight = 20.5.sp)
                    }
                }
                if (plan.isNotBlank()) {
                    SectionBreak()
                    Column(
                        Modifier.insightEntrance(plan, position++),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        GeminiLabel(period, palette.accent)
                        Text(plan, color = palette.ink, fontSize = 14.5.sp, lineHeight = 20.5.sp)
                        if (agenda.granted) {
                            personal?.plannedEvents(agenda.events, agenda.now)?.forEach { event ->
                                Row(
                                    Modifier.fillMaxWidth().padding(top = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        event.time.orEmpty(),
                                        Modifier.alignByBaseline(),
                                        color = palette.accent,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        event.title,
                                        Modifier.weight(1f).alignByBaseline(),
                                        color = palette.ink,
                                        fontSize = 14.5.sp,
                                        lineHeight = 20.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }
                if (battery.isNotBlank()) {
                    SectionBreak()
                    Column(
                        Modifier.insightEntrance(battery, position),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        GeminiLabel("Battery", palette.accent)
                        Text(battery, color = palette.ink, fontSize = 14.5.sp, lineHeight = 20.5.sp)
                    }
                }
                insights.message?.let { message ->
                    SectionBreak()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(message, Modifier.weight(1f), color = palette.inkMuted, fontSize = 13.5.sp, lineHeight = 19.sp)
                        insights.retry?.let { retry -> TextButton(onClick = retry) { Text("Retry", color = palette.accent) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun SamsungTomorrowCard(
    agenda: Agenda,
    state: BriefState,
    preparation: String,
    palette: SamsungBriefPalette
) {
    val forecast = state.weather.preview(agenda.date)
    val events = agenda.tomorrow
    if (forecast == null && events == null && preparation.isBlank()) return
    val date = agenda.date.plusDays(1).format(java.time.format.DateTimeFormatter.ofPattern("EEE, MMM d"))
    Column {
        SamsungNarrativeCaption(
            prefix = "Get ready for ",
            highlight = "tomorrow",
            suffix = " · $date.",
            palette = palette,
            shimmerKey = "tomorrow_$date"
        )
        SamsungBriefCard(palette = palette) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (forecast != null) {
                    Text(
                        "${forecast.condition}  ·  ↑${forecast.high}° / ↓${forecast.low}°",
                        fontSize = 16.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.ink
                    )
                    Text(
                        state.weather.cityName + (forecast.rain?.let { "  ·  $it% chance of rain" } ?: ""),
                        color = palette.inkMuted,
                        fontSize = 13.5.sp
                    )
                }
                if (preparation.isNotBlank()) {
                    GeminiLabel("Get ready", palette.accent)
                    Text(preparation, color = palette.ink, fontSize = 14.5.sp, lineHeight = 20.sp)
                }
                if (events != null) {
                    if (forecast != null) HorizontalDivider(color = palette.ink.copy(alpha = 0.08f))
                    if (events.isEmpty()) Text("No events scheduled for tomorrow", color = palette.inkMuted, fontSize = 14.sp)
                    events.take(3).forEach { event ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(3.5.dp, 16.dp).background(palette.accent, CircleShape))
                            Spacer(Modifier.width(10.dp))
                            Text(event.time ?: "All day", color = palette.accent, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.width(10.dp))
                            Text(event.title, color = palette.ink, fontSize = 14.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SamsungDigitalWellbeingCard(
    screenMinutes: Long,
    palette: SamsungBriefPalette,
    onOpenVitals: () -> Unit
) {
    Column {
        SamsungNarrativeCaption(
            prefix = "Check your ",
            highlight = "Digital Wellbeing",
            suffix = " screen time today.",
            palette = palette,
            shimmerKey = "wellbeing_$screenMinutes"
        )
        SamsungBriefCard(palette = palette, onClick = onOpenVitals) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    Modifier.size(42.dp).background(Color(0xFF2DC36F), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.PhoneAndroid, null, tint = Color.White, modifier = Modifier.size(22.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text("Screen time", color = palette.inkMuted, fontSize = 12.5.sp)
                    Text(vitalDuration(screenMinutes), color = palette.ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
                Text(
                    if (screenMinutes <= 120) "Balanced" else "High usage",
                    color = if (screenMinutes <= 120) Color(0xFF2DC36F) else Color(0xFFE05D44),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun NowBriefInfoSheet(
    palette: SamsungBriefPalette,
    currentEdition: Edition,
    speech: String,
    isLoading: Boolean,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onOpenDetail: (Int) -> Unit,
    onOpenEdit: () -> Unit,
    onOpenContentToInclude: () -> Unit
) {
    val context = LocalContext.current
    val currentOverride = rememberEditionOverride()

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
                color = if (palette.isDark) Color(0xFF1D212D) else Color(0xFFFCFCFE),
                contentColor = palette.ink,
                shadowElevation = 12.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = false) {}
            ) {
                Column(
                    Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GalaxyAiSparkleIcon(Modifier.size(20.dp), palette.accent, palette.shimmerMid)
                        Spacer(Modifier.width(8.dp))
                        Text("Now brief", fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        AudioBrief(speech, tint = palette.ink)
                        Spacer(Modifier.width(6.dp))
                        IconButton(onClick = onRefresh, enabled = !isLoading) {
                            Icon(Icons.Rounded.Refresh, "Refresh brief", tint = palette.ink)
                        }
                    }

                    // Preview any time-of-day edition right here!
                    Text("Briefing time", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = palette.inkMuted)
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val options: List<Pair<String, Edition?>> = listOf(
                            "Auto" to null,
                            "Morning" to Edition.Morning,
                            "Midday" to Edition.Midday,
                            "Evening" to Edition.Evening
                        )
                        options.forEach { (label, ed) ->
                            val selected = currentOverride == ed
                            Surface(
                                onClick = {
                                    NowBriefPrefs.setEditionOverride(context, ed)
                                    onDismiss()
                                },
                                shape = CircleShape,
                                color = if (selected) palette.accent else palette.ink.copy(alpha = 0.07f),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(Modifier.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                                    Text(
                                        label,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (selected) Color.White else palette.ink,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    // Quick jump to full views & tools
                    Text("Explore details", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = palette.inkMuted)
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("Weather" to 1, "News" to 2, "Vitals" to 3, "Widgets" to 4).forEach { (label, page) ->
                            Surface(
                                onClick = { onOpenDetail(page) },
                                shape = RoundedCornerShape(16.dp),
                                color = palette.ink.copy(alpha = 0.06f),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(Modifier.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                                    Text(label, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = palette.ink)
                                }
                            }
                        }
                    }

                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onOpenContentToInclude,
                            shape = CircleShape,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Content to include", fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = onOpenEdit,
                            shape = CircleShape,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Card layout", fontSize = 13.sp, maxLines = 1)
                        }
                    }

                    Text(
                        "Showing ${currentEdition.title}. Your Now brief adapts throughout the day using your local weather, calendar, health, and selected content.",
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = palette.inkMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun Caption(start: String, emphasis: String = "", end: String = "", color: Color = ink, emphasisColor: Color = accent) {
    Text(buildAnnotatedString {
        append(start)
        withStyle(SpanStyle(color = emphasisColor)) { append(emphasis) }
        append(end)
    }, Modifier.padding(start = 6.dp, end = 4.dp, bottom = 12.dp), color = color,
        fontSize = 17.5.sp, lineHeight = 22.sp)
}

@Composable
internal fun HourlyStrip(w: WeatherData, entrance: BriefEntrance = BriefEntrance.Still, start: Int = 0) {
    val soft = Color(0xffe1f1ff)
    Row(Modifier.fillMaxWidth().padding(horizontal = 5.dp)) {
        w.forecast.forEachIndexed { index, h ->
            Column(Modifier.weight(1f).then(entrance.detail(start + 100 + 40 * index)), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(h.time, color = soft, fontSize = 10.sp, maxLines = 1)
                val symbol = when (h.code) {
                    0, 1 -> if (h.daylight) R.drawable.ic_brief_sun else R.drawable.ic_brief_moon
                    2, 3 -> R.drawable.ic_brief_cloud
                    45, 48 -> R.drawable.ic_brief_fog
                    in 71..77, 85, 86 -> R.drawable.ic_brief_snow
                    in 95..99 -> R.drawable.ic_brief_storm
                    else -> R.drawable.ic_brief_rain
                }
                Icon(painterResource(symbol), null, Modifier.padding(vertical = 10.dp).size(21.dp),
                    tint = if (h.daylight && h.code <= 1) Color(0xffffd253) else soft)
                Text("${h.degrees}°", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun NewsDigest(
    all: List<NewsArticle>,
    ai: AiOptions?,
    palette: SamsungBriefPalette,
    open: (NewsArticle) -> Unit,
    more: () -> Unit
) {
    val stories = all.take(3)
    val pager = rememberPagerState { stories.size }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(tile)
            .background(palette.cardSurface)
            .border(0.75.dp, palette.cardBorder, tile)
    ) {
        Box {
            HorizontalPager(pager, Modifier.fillMaxWidth()) { page ->
                val story = stories[page]
                Box(Modifier.fillMaxWidth().heightIn(min = 166.dp).background(Brush.linearGradient(
                    listOf(Color(0xff496c93), Color(0xff162942)))).clickable { open(story) }) {
                    NewsPhoto(story.imageUrl, Modifier.matchParentSize())
                    Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                        listOf(Color.Transparent, Color(0xdb0b1321)))))
                    Column(Modifier.align(Alignment.BottomStart).padding(start = 17.dp, end = 17.dp, top = 40.dp, bottom = 29.dp)) {
                        Text(story.source.uppercase(), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(story.title, Modifier.padding(top = 6.dp), color = Color.White, fontSize = 16.sp,
                            lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 11.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (stories.size > 1) repeat(stories.size) {
                    Box(Modifier.size(5.dp).background(Color.White.copy(if (it == pager.currentPage) 1f else .4f), CircleShape))
                }
            }
        }
        if (ai != null) stories.getOrNull(pager.currentPage)?.let {
            Box(Modifier.padding(horizontal = 8.dp)) { ExplainNews(it, ai) }
        }
        all.filter { it != stories.getOrNull(pager.currentPage) }.take(3).forEach { item ->
            Row(Modifier.fillMaxWidth().clickable { open(item) }.padding(horizontal = 17.dp).padding(top = 13.dp)) {
                Text("•   ", color = ink)
                Text(item.title, color = ink, fontSize = 15.sp, lineHeight = 19.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        OutlinedButton(more, Modifier.align(Alignment.End).padding(12.dp).heightIn(min = 32.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
            Text("Read more news", fontSize = 12.sp, color = ink)
        }
    }
}

@Composable
internal fun NewsPhoto(url: String?, modifier: Modifier) {
    if (url == null || !url.startsWith("https://")) return
    // Retain the bounded source for the current article only. A layout change
    // can require a larger decode, but should never re-fetch the same image.
    val bytes by key(url) {
        produceState<ByteArray?>(null) {
            value = withContext(Dispatchers.IO) { runCatching { fetchNewsImage(url) }.getOrNull() }
        }
    }
    val data = bytes ?: return
    BoxWithConstraints(modifier) {
        val viewport = IntSize(constraints.maxWidth, constraints.maxHeight)
        if (viewport.width == 0 || viewport.height == 0) return@BoxWithConstraints
        val image by produceState<ImageBitmap?>(null, data, viewport) {
            value = withContext(Dispatchers.IO) {
                runCatching {
                    val source = android.graphics.ImageDecoder.createSource(java.nio.ByteBuffer.wrap(data))
                    PhotoUse.News.decode(source, viewport)
                }.getOrNull()
            }
        }
        image?.let {
            Image(it, null, Modifier.fillMaxSize(), contentScale = PhotoUse.News.contentScale,
                filterQuality = FilterQuality.High)
        }
    }
}

private fun fetchNewsImage(url: String): ByteArray? {
    val connection = java.net.URL(url).openConnection() as javax.net.ssl.HttpsURLConnection
    connection.connectTimeout = 4000
    connection.readTimeout = 5000
    try {
        return connection.inputStream.use { stream ->
            val output = java.io.ByteArrayOutputStream()
            val chunk = ByteArray(8192)
            while (true) {
                val n = stream.read(chunk)
                if (n < 0) break
                if (output.size() + n > 3_000_000) return null
                output.write(chunk, 0, n)
            }
            output.toByteArray()
        }
    } finally {
        connection.disconnect()
    }
}

@Composable
internal fun AudioBrief(words: String, tint: Color = ink) {
    val context = LocalContext.current
    var ready by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    val engine = remember { TextToSpeech(context.applicationContext) { ready = it == TextToSpeech.SUCCESS } }
    DisposableEffect(engine) {
        engine.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
            override fun onStart(id: String?) { playing = true }
            override fun onDone(id: String?) { playing = false }
            @Deprecated("Required by UtteranceProgressListener")
            override fun onError(id: String?) { playing = false }
        })
        onDispose { engine.stop(); engine.shutdown() }
    }
    IconButton(onClick = {
        if (playing) { engine.stop(); playing = false }
        else if (ready) engine.speak(words.take(TextToSpeech.getMaxSpeechInputLength()), TextToSpeech.QUEUE_FLUSH, null, "brief")
        else android.widget.Toast.makeText(context, "Speech is unavailable", android.widget.Toast.LENGTH_SHORT).show()
    }, modifier = Modifier.size(44.dp).background(tint.copy(alpha = 0.08f), CircleShape)) {
        Icon(if (playing) Icons.Default.Stop else Icons.Default.GraphicEq,
            if (playing) "Stop reading" else "Read brief aloud", tint = tint)
    }
}

@Composable
private fun rememberAgenda(busy: Boolean): Agenda {
    val context = LocalContext.current
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val permission = Manifest.permission.READ_CALENDAR
    var granted by remember { mutableStateOf(context.allowed(permission)) }
    var denied by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
        denied = !it
    }
    var events by remember { mutableStateOf<List<TodayEvent>?>(null) }
    var tomorrow by remember { mutableStateOf<List<TodayEvent>?>(null) }
    var date by remember { mutableStateOf(LocalDate.now()) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(lifecycle, granted, retry, busy) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (isActive) {
                now = System.currentTimeMillis()
                date = LocalDate.now()
                granted = context.allowed(permission)
                if (granted) {
                    val day = date
                    val pair = withContext(Dispatchers.IO) {
                        runCatching { context.readTodayEvents(day) }.getOrNull() to
                            runCatching { context.readTodayEvents(day.plusDays(1)) }.getOrNull()
                    }
                    events = pair.first
                    tomorrow = pair.second
                    failed = events == null
                } else {
                    events = null
                    tomorrow = null
                }
                delay(60_000L - now % 60_000L)
            }
        }
    }
    return Agenda(now, date, granted, denied, failed, events, tomorrow, { retry++ }) {
        if (denied) context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}")))
        else request.launch(permission)
    }
}

internal data class Agenda(
    val now: Long, val date: LocalDate, val granted: Boolean, val denied: Boolean,
    val failed: Boolean, val events: List<TodayEvent>?, val tomorrow: List<TodayEvent>?,
    val retry: () -> Unit, val connect: () -> Unit
)

private data class SpotifyPick(val title: String, val subtitle: String, val path: String)

private fun opmPick(edition: Edition, day: Long): SpotifyPick {
    val songs = when (edition) {
        Edition.Morning -> listOf("Karera" to "BINI", "Araw-Araw" to "Ben&Ben", "Pantropiko" to "BINI",
            "Umagang Kay Ganda" to "Bamboo", "Liwanag sa Dilim" to "Rivermaya")
        Edition.Midday -> listOf("Salamin, Salamin" to "BINI", "Raining in Manila" to "Lola Amour",
            "Pasilyo" to "SunKissed Lola", "Dilaw" to "Maki", "GENTO" to "SB19")
        Edition.Evening -> listOf("Tadhana" to "Up Dharma Down", "Bawat Piyesa" to "Munimuni",
            "Sining" to "Dionela feat. Jay R", "Leaves" to "Ben&Ben", "Mundo" to "IV of Spades")
        Edition.Night -> listOf("Pahintulot" to "Shirebound & Busking", "Palagi" to "TJ Monterde",
            "Tahanan" to "Adie", "Ikaw at Ako" to "Johnoy Danao", "Sa Susunod na Habang Buhay" to "Ben&Ben")
    }
    val (title, artist) = songs[Math.floorMod(day, songs.size.toLong()).toInt()]
    return SpotifyPick(title, artist, "search/" + Uri.encode("$title $artist"))
}

private fun Context.openSpotify(pick: SpotifyPick) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://open.spotify.com/${pick.path}"))
    try {
        startActivity(Intent(intent).setPackage("com.spotify.music"))
    } catch (_: ActivityNotFoundException) {
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "Install Spotify or a browser to open this pick.", Toast.LENGTH_SHORT).show()
        }
    }
}

@Composable
private fun MusicSuggestions(edition: Edition, palette: SamsungBriefPalette) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("brief_music", Context.MODE_PRIVATE) }
    val tabs = listOf("For you", "OPM pick", "Top 50 PH")
    var selected by remember { mutableIntStateOf(prefs.getInt("source", 0).coerceIn(tabs.indices)) }
    val localDay = java.time.LocalDate.now().toEpochDay()
    val pick = when (selected) {
        0 -> SpotifyPick("daylist", "Personalized by Spotify", "playlist/37i9dQZF1EP6YuccBxUcC1")
        1 -> opmPick(edition, localDay)
        else -> SpotifyPick("Top 50 – Philippines", "Daily chart by Spotify", "playlist/37i9dQZEVXbNBz9cRCSFkY")
    }
    val (lead, highlight, base, glow) = when (edition) {
        Edition.Morning -> MusicTheme("Start your morning with ", "music", Color(0xff16426b), Color(0xff53d8ea))
        Edition.Midday -> MusicTheme("Give your afternoon a ", "boost", Color(0xff154e49), Color(0xffffcb65))
        Edition.Evening -> MusicTheme("Ease into the ", "evening", Color(0xff642d58), Color(0xffff9a91))
        Edition.Night -> MusicTheme("Wind down ", "before bed", Color(0xff251741), Color(0xff9780ff))
    }
    SamsungNarrativeCaption(lead, highlight, ".", palette, "music_${edition.name}")
    Column(Modifier.fillMaxWidth().clip(tile).background(Brush.linearGradient(listOf(base, Color(0xff12121c))))) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)) {
            tabs.forEachIndexed { index, name ->
                val active = index == selected
                Box(Modifier.weight(1f).selectable(active, role = Role.Tab) {
                    selected = index
                    prefs.edit().putInt("source", index).apply()
                }.heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
                    Text(name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                        modifier = Modifier.background(if (active) Color.White.copy(alpha = .19f) else Color.Transparent,
                            CircleShape).padding(horizontal = 9.dp, vertical = 6.dp))
                }
            }
        }
        Row(Modifier.fillMaxWidth().clickable { context.openSpotify(pick) }
            .padding(start = 15.dp, end = 15.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(104.dp).clip(RoundedCornerShape(12.dp))
                .background(Brush.verticalGradient(listOf(glow, base))), contentAlignment = Alignment.Center) {
                Canvas(Modifier.matchParentSize()) {
                    val w = size.width
                    repeat(8) { i ->
                        drawCircle(Color.White.copy(alpha = .3f), w * (.22f + .07f * i),
                            androidx.compose.ui.geometry.Offset(w * .15f, w * .86f),
                            style = Stroke(w * .018f))
                    }
                }
                Icon(when (selected) {
                    0 -> Icons.Default.GraphicEq
                    1 -> Icons.Default.MusicNote
                    else -> Icons.AutoMirrored.Filled.TrendingUp
                }, null, Modifier.size(48.dp), tint = Color.White)
            }
            Column(Modifier.weight(1f).padding(start = 15.dp)) {
                Text(pick.title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, lineHeight = 21.sp)
                Text(pick.subtitle, color = Color(0xffdedee8), fontSize = 13.sp, lineHeight = 17.sp)
                Spacer(Modifier.height(13.dp))
                Text("Open Spotify", color = Color(0xff101823), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.align(Alignment.End).background(Color.White, CircleShape)
                        .padding(horizontal = 14.dp, vertical = 7.dp))
            }
        }
    }
}

private data class MusicTheme(val lead: String, val highlight: String, val base: Color, val glow: Color)

@Composable
internal fun UpdatedAt(time: Long, color: Color = ink) {
    if (time <= 0L) return
    val stamp = remember(time) {
        java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT)
            .format(java.util.Date(time))
    }
    Text("Updated $stamp", Modifier.padding(start = 6.dp, bottom = 5.dp),
        fontSize = 12.sp, color = color.copy(alpha = .76f))
}

@Composable
private fun TomorrowPreview(agenda: Agenda, state: BriefState, preparation: String, entrance: BriefEntrance, start: Int) {
    val forecast = state.weather.preview(agenda.date)
    val events = agenda.tomorrow
    if (forecast == null && events == null && preparation.isBlank()) return
    val date = agenda.date.plusDays(1).format(java.time.format.DateTimeFormatter.ofPattern("EEE, MMM d"))
    Spacer(Modifier.height(28.dp))
    Column(entrance.detail(start - 80)) { Caption("Tomorrow", " · $date", color = ink, emphasisColor = accent) }
    Column(entrance.card(start).fillMaxWidth().clip(tile).background(paper).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (forecast != null) {
            Text("${forecast.condition}  ·  ↑${forecast.high}°  ↓${forecast.low}°",
                fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = ink)
            Text(state.weather.cityName + (forecast.rain?.let { "  ·  $it% chance of rain" } ?: ""),
                color = ink, fontSize = 14.sp)
            UpdatedAt(state.weatherAt, ink)
        }
        if (preparation.isNotBlank()) {
            Column(Modifier.insightEntrance(preparation), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GeminiLabel("Get ready", accent)
                Text(preparation, color = ink, fontSize = 15.sp, lineHeight = 21.sp)
            }
        }
        if (events != null) {
            if (forecast != null) HorizontalDivider(color = ink.copy(alpha = .1f))
            if (events.isEmpty()) Text("No events scheduled", color = ink)
            events.take(3).forEachIndexed { index, event ->
                Row(entrance.detail(start + 80 + index * 60).fillMaxWidth()) {
                    Text(event.time ?: "All day", color = accent, fontSize = 14.sp,
                        modifier = Modifier.widthIn(min = 82.dp))
                    Text(event.title, color = ink, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            if (events.size > 3) Text("+${events.size - 3} more events",
                entrance.detail((start + 260).coerceAtMost(900)), color = ink, fontSize = 14.sp)
        }
    }
}

@Composable
private fun GeminiLabel(label: String, color: Color = accent) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        GeminiHighlightSparkles()
        Text(label, color = color, fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold)
    }
}
