// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import androidx.compose.material.icons.automirrored.filled.TrendingUp
import android.Manifest
import android.content.Context
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.kakao.taxi.data.model.*
import kotlinx.coroutines.*
import java.time.LocalDate

private val ink: Color
    @Composable get() = MaterialTheme.colorScheme.onSurface
private val accent: Color
    @Composable get() = MaterialTheme.colorScheme.primary
private val tile = RoundedCornerShape(22.dp)
private val paper: Color
    @Composable get() = MaterialTheme.colorScheme.surfaceContainerHighest

internal enum class Edition(val title: String, val intro: String, val top: Color, val bottom: Color) {
    Morning("Morning brief", "Start your day with this briefing.", Color(0xffbbdfff), Color(0xffd9f5ff)),
    Midday("Midday brief", "Enjoy the rest of your day.", Color(0xffd8f8e2), Color(0xffffefc1)),
    Evening("Evening brief", "Here's a recap of your day.", Color(0xffe3e5ff), Color(0xffffe6ef)),
    Night("Late night recap", "Here's what happened today.", Color(0xffc8d6ff), Color(0xfff1e4ff))
}

@Composable
internal fun briefEdition() = editionFor(com.kakao.taxi.ui.theme.currentPeriod())

private fun editionFor(period: com.kakao.taxi.service.BriefArt) = when (period) {
    com.kakao.taxi.service.BriefArt.MORNING -> Edition.Morning
    com.kakao.taxi.service.BriefArt.AFTERNOON -> Edition.Midday
    com.kakao.taxi.service.BriefArt.EVENING -> Edition.Evening
    com.kakao.taxi.service.BriefArt.NIGHT -> Edition.Night
}

internal data class BriefContent(
    val agenda: Agenda, val hour: Int, val edition: Edition, val welcome: String?,
    val daily: DailyActivity, val fresh: Boolean, val signals: Signals, val lead: Highlight?,
    val ai: AiOptions?, val generated: GeneratedBrief?, val insights: PersonalInsights,
    val news: List<NewsArticle>, val busy: Boolean, val ready: Boolean, val speech: String
) {
    val evening get() = edition == Edition.Evening || edition == Edition.Night
    val personal get() = insights.cards
    val preparation get() = personal?.tomorrow.orEmpty().ifBlank { generated?.tomorrow.orEmpty() }
}

// Keep calendar, sensor and Gemini subscriptions shared while moving between the two views.
@Composable
internal fun rememberBriefContent(state: BriefState, personalRefresh: Int): BriefContent {
    val context = LocalContext.current
    val agenda = rememberAgenda(state.isLoading)
    val localTime = java.time.Instant.ofEpochMilli(agenda.now).atZone(java.time.ZoneId.systemDefault())
    val hour = localTime.hour
    val edition = editionFor(com.kakao.taxi.service.BriefArt.atHour(hour))
    val welcome = preferredGreeting(edition)
    val w = state.weather
    val stepAccess = context.allowed(Manifest.permission.ACTIVITY_RECOGNITION)
    val reading = rememberDailyActivity(agenda.date, if (stepAccess) rememberStepCount() else null)
    val daily = reading.daily
    val steps = daily.steps
    val fresh = state.hasFreshWeather(agenda.now)
    val signals = remember(agenda.now, agenda.events, w, fresh) {
        context.signals(agenda.now, agenda.events.orEmpty(), null,
            if (fresh) w.outlook() else "", if (fresh) w.nextSunEvent else "")
    }
    val lead = signals.copy(steps = steps?.toLong()).highlights().firstOrNull()
    val highlight = lead?.slide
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
    return BriefContent(agenda, hour, edition, welcome, daily, fresh, signals, lead,
        ai, generated, insights, news, busy, ready, speech)
}

@Composable
internal fun BriefOpening(state: BriefState, content: BriefContent, entrance: BriefEntrance, includeTomorrow: Boolean = true) = with(content) {
    val headerReady = remember(edition) { ready }
    val period = periodAt(hour)
    val highlight = lead?.slide
    val aiTitle = if (personal?.highlight.isNullOrBlank()) generated?.title.orEmpty() else personal?.title.orEmpty()
    val aiHighlight = personal?.highlight.orEmpty().ifBlank { generated?.highlight.orEmpty() }
    val plan = personal?.plan.orEmpty().ifBlank { generated?.plan.orEmpty() }
    Row(Modifier.fillMaxWidth().then(if (headerReady) entrance.detail(0) else Modifier).padding(start = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(edition.title, Modifier.weight(1f), color = ink, fontSize = 33.sp, lineHeight = 38.sp,
            letterSpacing = 0.25.sp, fontWeight = FontWeight.Bold)
        AudioBrief(speech, tint = ink)
    }
    val intro = welcome ?: edition.intro.takeIf { highlight == null && aiHighlight.isBlank() }
    if (intro != null) {
        Text(intro, (if (headerReady) entrance.detail(80) else Modifier).padding(start = 6.dp, top = 3.dp), color = ink, fontSize = 20.sp, lineHeight = 25.sp)
    }
    // Keep urgent local facts visible even when a generated suggestion is available.
    val rainTip = lead?.source == SlideKind.Alert && !signals.outlook.startsWith("Storm") &&
        personal?.highlight.isNullOrBlank() && aiHighlight.isNotBlank()
    val keepLocal = lead != null && !rainTip && (lead.source != SlideKind.Weather || aiHighlight.isBlank())
    val battery = personal?.battery.orEmpty()
    if (keepLocal || aiHighlight.isNotBlank() || plan.isNotBlank() || battery.isNotBlank() || insights.message != null) {
        Column(
            (if (headerReady) entrance.card(120) else Modifier)
                .fillMaxWidth().padding(top = 12.dp).clip(tile).background(paper).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (keepLocal && highlight != null) {
                Column {
                    Text(highlight.title, color = ink, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(highlight.subtitle, color = ink, fontSize = 15.sp)
                }
            }
            var position = 0
            if (aiHighlight.isNotBlank()) {
                Column(Modifier.insightEntrance(aiHighlight, position++)) {
                    GeminiLabel(if (keepLocal) "Smart highlight" else aiTitle.ifBlank { "Smart highlight" }, accent)
                    Text(aiHighlight, color = ink, fontSize = 15.sp, lineHeight = 21.sp)
                    if (rainTip && highlight != null) {
                        Text(highlight.subtitle, color = accent, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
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

@Composable
internal fun DailyBriefFeed(state: BriefState, content: BriefContent, onRefresh: () -> Unit, onDetail: (Int) -> Unit,
                            onArticle: (NewsArticle) -> Unit, dark: Boolean, oled: Boolean, weatherEnabled: Boolean,
                            locationLabel: String, chooseLocation: () -> Unit,
                            layout: FeedLayout, edit: () -> Unit) = with(content) {
    val context = LocalContext.current
    val w = state.weather
    val steps = daily.steps
    val entrance = rememberBriefEntrance(edition, ready)
    val list = rememberLazyListState()
    val layoutId = remember(edition, layout) { edition.name + layout.encode() }
    var displayedLayout by rememberSaveable { mutableStateOf(layoutId) }
    LaunchedEffect(layoutId) {
        if (displayedLayout != layoutId) {
            list.scrollToItem(0)
            displayedLayout = layoutId
        }
    }
    val compact = layout.compact
    val gap = if (compact) 14.dp else 26.dp
    val scene = rememberLandscape(w)
    val base = com.kakao.taxi.ui.theme.briefColors(dark, oled)
    val palette = when {
        dark && LocalWallpaper.current -> base.copy(primary = dynamicDarkColorScheme(context).primary)
        dark -> base
        LocalWallpaper.current -> dynamicLightColorScheme(context).copy(surfaceContainerHighest = Color.White.copy(.78f))
        else -> base.copy(onSurface = Color(0xff101823), primary = Color(0xff265d97),
            surfaceContainerHighest = Color.White.copy(.78f))
    }
    // Automatic updates already have inline progress. Only show the pull indicator for a gesture.
    var pulled by remember { mutableStateOf(false) }
    LaunchedEffect(state.isLoading) { if (!state.isLoading) pulled = false }
    MaterialTheme(colorScheme = palette) {
        PullToRefreshBox(isRefreshing = pulled && state.isLoading, onRefresh = {
            if (!state.isLoading) {
                pulled = true
                onRefresh()
            }
        }, modifier = Modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(
                horizontal = if (compact) 14.dp else 20.dp, vertical = 12.dp)) {
                item("opening") {
                    Row(Modifier.fillMaxWidth().padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(agenda.date.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, MMM d")),
                            Modifier.weight(1f), color = ink, style = MaterialTheme.typography.labelLarge)
                        IconButton(onClick = edit) { Icon(Icons.Default.Tune, "Edit feed", tint = ink) }
                    }
                    BriefOpening(state, content, entrance, includeTomorrow = false)
                    state.error?.let { message ->
                        Text(message, Modifier.fillMaxWidth().clickable(onClick = onRefresh).padding(8.dp),
                            color = ink, fontWeight = FontWeight.Medium)
                    }
                }
                itemsIndexed(layout.visible, key = { _, card -> card.name }) { index, card ->
                    val forecastStart = (260 + index * 90).coerceAtMost(880)
                    Column(entrance.card(forecastStart)) {
                        when (card) {
                            FeedCard.Weather -> {
                                Spacer(Modifier.height(gap))
                                if (!weatherEnabled) {
                                    Column(Modifier.fillMaxWidth().clip(tile).background(paper).padding(18.dp)) {
                                        Text("Your local forecast", color = ink, style = MaterialTheme.typography.titleMedium)
                                        Text("Pick a city or use your approximate location.", color = ink, fontSize = 14.sp)
                                        Button(onClick = chooseLocation, modifier = Modifier.padding(top = 10.dp)) {
                                            Text("Choose location")
                                        }
                                    }
                                } else if (w.forecast.isNotEmpty()) {
                                    Column {
                                        UpdatedAt(state.weatherAt)
                                        ForecastScene(w, scene, entrance, forecastStart, compact) { onDetail(1) }
                                    }
                                    generated?.outfit?.takeIf { it.isNotBlank() && fresh }?.let {
                                        Column(entrance.arrivingCard(forecastStart + 120)) { GeminiNote("What to wear", it) }
                                    }
                                    TextButton(onClick = chooseLocation) {
                                        Text(when {
                                            w.lastKnown -> "Last known location · Change"
                                            w.cityId != null -> "Selected city · Change"
                                            else -> "Device location · Change"
                                        })
                                    }
                                } else {
                                    StatusTile(if (busy) "Getting forecast · $locationLabel" else "Weather unavailable. Tap to retry.", busy, onRefresh)
                                    TextButton(onClick = chooseLocation) { Text("Change location") }
                                }
                            }
                            FeedCard.Trip -> TripCard(agenda.events.orEmpty() + agenda.tomorrow.orEmpty(), agenda.now)
                            FeedCard.Calendar -> CalendarSection(agenda, compact)
                            FeedCard.Tomorrow -> TomorrowPreview(agenda, state, preparation, entrance, forecastStart)
                            FeedCard.Activity -> {
                                Spacer(Modifier.height(gap))
                                Caption("Here’s your ", "daily activity", " so far.")
                                ActivityTile(daily, entrance, compact) { onDetail(3) }
                                personal?.activity?.takeIf { it.isNotBlank() }?.let {
                                    Column(Modifier.insightEntrance(it)) { GeminiNote("Activity", it) }
                                }
                            }
                            FeedCard.Week -> WeekCard(agenda.date, steps) { onDetail(3) }
                            FeedCard.News -> {
                                Spacer(Modifier.height(gap))
                                UpdatedAt(state.newsAt)
                                Caption("Catch up on ", "Philippine news", ".")
                                if (news.isEmpty()) StatusTile(if (busy) "Gathering headlines…" else "News unavailable. Tap to retry.", busy, onRefresh)
                                else if (compact) {
                                    StatusTile(news.first().title, false) { onArticle(news.first()) }
                                    TextButton({ onDetail(2) }) { Text("Read more news") }
                                } else NewsDigest(news, ai, onArticle) { onDetail(2) }
                            }
                            FeedCard.Philippines -> PhilippinesCard(news, agenda.now, onArticle)
                            FeedCard.Music -> {
                                Spacer(Modifier.height(gap))
                                MusicSuggestions(edition)
                            }
                            FeedCard.Summary -> if (state.summary.daySummary.isNotBlank()) {
                                Spacer(Modifier.height(gap))
                                UpdatedAt(state.summaryAt)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (state.summary.generated != null) GeminiSparkle(accent, 21.dp)
                                    Caption("Your ", "daily summary")
                                }
                                Text(state.summary.daySummary, Modifier.fillMaxWidth().clip(tile).background(paper)
                                    .clickable { onDetail(0) }.padding(18.dp), color = ink, fontSize = 16.sp,
                                    maxLines = if (compact) 3 else Int.MAX_VALUE, overflow = TextOverflow.Ellipsis,
                                    lineHeight = 23.sp)
                            }
                        }
                    }
                }
                item("shortcuts") {
                    Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        TextButton({ onDetail(0) }) { Text("Full summary", color = ink) }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = onRefresh, enabled = !state.isLoading) {
                            Icon(Icons.Default.Refresh, "Refresh", tint = ink)
                        }
                        IconButton(onClick = edit) { Icon(Icons.Default.Tune, "Edit feed", tint = ink) }
                    }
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
private fun StatusTile(label: String, busy: Boolean, retry: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(tile).background(paper).clickable(enabled = !busy, onClick = retry)
        .padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
        if (busy) {
            CircularProgressIndicator(Modifier.size(18.dp), color = accent, strokeWidth = 2.dp)
            Spacer(Modifier.width(12.dp))
        }
        Text(label, color = ink)
    }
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
private fun ActivityTile(activity: DailyActivity, entrance: BriefEntrance, compact: Boolean, open: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(tile).background(paper).clickable(onClick = open)
        .padding(horizontal = 12.dp, vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (!compact) {
            DailyActivityHeart(activity, entrance)
            Spacer(Modifier.height(14.dp))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            ActivityMetric("Steps", activity.steps, "8,000", Color(0xff477400))
            ActivityMetric("Active time", activity.minutes, "90 min", Color(0xff006e9d))
            ActivityMetric("Active calories", activity.calories, "500 kcal", Color(0xff9435b5))
        }
        activity.source?.let {
            Text(it, Modifier.padding(top = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp,
                lineHeight = 16.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

@Composable
private fun RowScope.ActivityMetric(label: String, value: Int?, goal: String, color: Color) {
    Column(Modifier.weight(1f).border(1.dp, ink.copy(alpha = .10f), RoundedCornerShape(14.dp))
        .padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.heightIn(min = with(LocalDensity.current) { 32.sp.toDp() }), contentAlignment = Alignment.Center) {
            Text(label, color = if (paper.luminance() < .5f) lerp(color, Color.White, .6f) else color, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                lineHeight = 16.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
        Text(value?.let { "%,d".format(it) } ?: "—", color = ink,
            fontSize = 23.sp, fontWeight = FontWeight.Bold)
        Text("/ $goal", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
    }
}

@Composable
private fun DailyActivityHeart(activity: DailyActivity, entrance: BriefEntrance) {
    val motion = LocalBriefMotion.current
    val targets = listOf((activity.steps ?: 0) / 8000f, (activity.minutes ?: 0) / 90f,
        (activity.calories ?: 0) / 500f)
    val progress = targets.map { target ->
        androidx.compose.animation.core.animateFloatAsState(
            target.coerceIn(0f, 1f),
            if (motion) androidx.compose.animation.core.tween(600) else androidx.compose.animation.core.snap(),
            label = "Activity progress")
    }
    val colors = listOf(Color(0xFF91CD00), Color(0xFF00BEF5), Color(0xFFC953FF))
    Spacer(Modifier.size(124.dp).drawWithCache {
        val unit = size.minDimension / 80f
        val stroke = Stroke(6.4f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val measure = PathMeasure()
        val tracks = colors.indices.map { ring ->
            // Inset the lobes independently to keep the three strokes evenly spaced.
            val r = 36f - ring * 8.5f
            val top = 40f - r
            val bottom = 40f + r
            val dip = 1.2f + ring * 1.3f
            val track = Path().apply {
                moveTo(40f, top + dip)
                cubicTo(40f + r * .48f, top - dip, 40f + r, top + r * .26f, 40f + r, 38f)
                cubicTo(40f + r, 38f + r * .46f, 40f + r * .35f, bottom, 40f, bottom)
                cubicTo(40f - r * .35f, bottom, 40f - r, 38f + r * .46f, 40f - r, 38f)
                cubicTo(40f - r, top + r * .26f, 40f - r * .48f, top - dip, 40f, top + dip)
                close()
                transform(Matrix().apply { scale(unit, unit) })
            }
            measure.setPath(track, true)
            val segment = Path()
            measure.getSegment(0f, measure.length * progress[ring].value * entrance.ringProgress(), segment)
            track to segment
        }
        onDrawBehind {
            tracks.forEachIndexed { index, (track, segment) ->
                drawPath(track, colors[index].copy(alpha = .24f), style = stroke)
                drawPath(segment, colors[index], style = stroke)
            }
        }
    })
}

@Composable
private fun NewsDigest(all: List<NewsArticle>, ai: AiOptions?, open: (NewsArticle) -> Unit, more: () -> Unit) {
    val stories = all.take(3)
    val pager = rememberPagerState { stories.size }
    Column(Modifier.fillMaxWidth().clip(tile).background(paper)) {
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
    val image by produceState<ImageBitmap?>(null, url) {
        value = null
        value = withContext(Dispatchers.IO) {
            runCatching {
                val connection = java.net.URL(url).openConnection() as javax.net.ssl.HttpsURLConnection
                connection.connectTimeout = 4000
                connection.readTimeout = 5000
                try {
                    val bytes = connection.inputStream.use { stream ->
                        val output = java.io.ByteArrayOutputStream()
                        val chunk = ByteArray(8192)
                        while (true) {
                            val n = stream.read(chunk)
                            if (n < 0) break
                            if (output.size() + n > 3_000_000) return@withContext null
                            output.write(chunk, 0, n)
                        }
                        output.toByteArray()
                    }
                    val source = android.graphics.ImageDecoder.createSource(java.nio.ByteBuffer.wrap(bytes))
                    android.graphics.ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                        decoder.setTargetSampleSize(maxOf(1, maxOf(info.size.width, info.size.height) / 900))
                    }.asImageBitmap()
                } finally { connection.disconnect() }
            }.getOrNull()
        }
    }
    image?.let { Image(it, null, modifier, contentScale = ContentScale.Crop) }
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
    }, modifier = Modifier.size(48.dp).background(paper, CircleShape)) {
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

@Composable
private fun CalendarSection(agenda: Agenda, compact: Boolean) = with(agenda) {
    val context = LocalContext.current
    Spacer(Modifier.height(if (compact) 14.dp else 26.dp))
    val items = events
    when {
        !granted -> {
            Caption("See today’s ", "events", ".")
            StatusTile(if (denied) "Allow calendar access in Settings" else "Connect calendar", false, connect)
        }
        failed -> StatusTile("Calendar unavailable. Tap to retry.", false, retry)
        items == null -> Caption("Checking your calendar…")
        items.isEmpty() -> Caption("You have ", "no events", " today.")
        else -> {
            Caption("You have ", if (items.size == 1) "1 event" else "${items.size} events", " today.")
            Column(Modifier.fillMaxWidth().clip(tile).background(paper)) {
                (if (compact) items.take(2) else items).forEachIndexed { index, event ->
                    if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 18.dp), color = ink.copy(alpha = .08f))
                    Row(Modifier.fillMaxWidth().clickable {
                        val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, event.id)
                        val intent = Intent(Intent.ACTION_VIEW, uri)
                            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, event.begin)
                            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, event.end)
                        try {
                            context.startActivity(intent)
                        } catch (_: ActivityNotFoundException) {
                            Toast.makeText(context, "No calendar app available", Toast.LENGTH_SHORT).show()
                        }
                    }.heightIn(min = 50.dp).padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(4.dp, 18.dp).background(Color(0xff46afe7), CircleShape))
                        Text(event.title, Modifier.weight(1f).padding(horizontal = 8.dp),
                            color = ink, fontSize = 15.sp, lineHeight = 20.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        event.time?.let { Text(it, color = ink.copy(alpha = .72f), fontSize = 13.sp) }
                    }
                }
            }
        }
    }
}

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
private fun MusicSuggestions(edition: Edition) {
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
    Caption(lead, highlight, ".")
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
            Box(Modifier.size(108.dp).clip(RoundedCornerShape(8.dp))
                .background(Brush.verticalGradient(listOf(glow, base))), contentAlignment = Alignment.Center) {
                Canvas(Modifier.matchParentSize()) {
                    val w = size.width
                    repeat(8) { i ->
                        drawCircle(Color.White.copy(alpha = .3f), w * (.22f + .07f * i),
                            androidx.compose.ui.geometry.Offset(w * .15f, w * .86f),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(w * .018f))
                    }
                }
                Icon(when (selected) {
                    0 -> Icons.Default.GraphicEq
                    1 -> Icons.Default.MusicNote
                    else -> Icons.AutoMirrored.Filled.TrendingUp
                }, null, Modifier.size(52.dp), tint = Color.White)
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
        GeminiSparkle(color, 17.dp)
        Text(label, color = color, fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun GeminiNote(label: String, text: String) {
    Column(Modifier.fillMaxWidth().padding(top = 10.dp).clip(tile).background(paper).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        GeminiLabel(label)
        Text(text, color = ink, fontSize = 15.sp, lineHeight = 21.sp)
    }
}
