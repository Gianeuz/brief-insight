// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import java.time.LocalDate
import android.widget.RemoteViews
import com.kakao.taxi.data.model.WeatherData
import com.kakao.taxi.data.repository.*
import com.kakao.taxi.service.BriefArt
import kotlinx.coroutines.*
import org.koin.core.context.GlobalContext
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.roundToInt

internal fun Context.allowed(permission: String) =
    checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

class BriefWidget : AppWidgetProvider() {
    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        @Volatile private var rendering: Job? = null
        @Volatile private var request: Job? = null

        fun animationsEnabled(context: Context) =
            context.motionAllowed() && context.getSharedPreferences("brief", 0).getBoolean("animate_icon", true)

        @Synchronized
        fun refresh(context: Context, sample: Boolean = true) {
            val app = context.applicationContext
            rendering?.cancel()
            rendering = scope.launch { safely { render(app) } }
            if (sample && request?.isActive != true)
                request = scope.launch { safely { sampleData(app) } }
        }

        private fun placementKey(id: Int) = "lockWidget.$id"

        private fun Bundle.isLockWidget(app: Context, id: Int): Boolean {
            val prefs = app.getSharedPreferences("brief", 0)
            val key = placementKey(id)
            val remembered = prefs.getBoolean(key, false)
            val lock = resolveLockWidget(
                getInt(AppWidgetManager.OPTION_APPWIDGET_HOST_CATEGORY),
                containsKey("semWidgetSize"), containsKey("hsMode"), getInt("semHostType"), remembered
            )
            if (lock != remembered) {
                val edit = prefs.edit()
                if (lock) edit.putBoolean(key, true) else edit.remove(key)
                edit.apply()
            }
            return lock
        }

        // Refresh the two animation layers independently without restarting card rotation.
        private var wakeJob: Job? = null

        internal fun onLockScreenWake(app: Context) {
            wakeJob?.cancel()
            wakeJob = scope.launch {
                safely {
                    val manager = AppWidgetManager.getInstance(app)
                    val locked = ids(app).filter { manager.getAppWidgetOptions(it).isLockWidget(app, it) }.toIntArray()
                    if (locked.isEmpty() || !animationsEnabled(app) ||
                        !app.getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked) return@safely
                    val art = BriefArt.current()
                    val options = SlideOptions.load(app)
                    val gradient = options.gradientResource(art, true)
                    currentCoroutineContext().ensureActive()
                    val intro = LockSparkle.Widget.claim(app)
                    val wake = RemoteViews(app.packageName, R.layout.brief_lock_frame).apply {
                        if (gradient != 0) {
                            // Force a fresh drawable even if the host retained the previous resource ID.
                            setImageViewResource(R.id.slide_background, 0)
                            setImageViewResource(R.id.slide_background, gradient)
                            setInt(R.id.slide_background, "setImageAlpha", options.opacity * 255 / 100)
                        }
                        setImageViewResource(R.id.slide_icon, if (intro) art.lockMotionLayer() else art.settledLockLayer())
                    }
                    manager.partiallyUpdateAppWidget(locked, wake)
                    if (intro) {
                        // Keep the host's cached view from replaying the intro on reattachment.
                        delay(6000L)
                        if (animationsEnabled(app)) {
                            val settled = RemoteViews(app.packageName, R.layout.brief_lock_frame)
                            settled.setImageViewResource(R.id.slide_icon, BriefArt.current().settledLockLayer())
                            manager.partiallyUpdateAppWidget(locked, settled)
                        }
                    }
                }
            }
        }

        private suspend fun safely(work: suspend () -> Unit) {
            try {
                work()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                android.util.Log.w("BriefWidget", "Widget update failed", error)
            }
        }

        private suspend fun sampleData(app: Context) {
            val rotating = ids(app).isNotEmpty()
            if (!rotating && !BriefHomeWidget.installed(app)) return
            val options = SlideOptions.load(app).cards
            val koin = GlobalContext.get()
            var changed = false
            if (SlideKind.Steps in options && app.allowed(Manifest.permission.ACTIVITY_RECOGNITION)) {
                val raw = koin.get<HealthConnectRepository>().readNativeSteps()
                if (raw >= 0) {
                    changed = true
                    val steps = koin.get<DataStoreRepository>().getDailySteps(raw)
                    app.getSharedPreferences("brief", 0).edit().putLong("steps", steps)
                        .putString("stepDay", java.time.LocalDate.now().toString()).apply()
                }
            }
            val p = app.getSharedPreferences("brief", 0)
            if ((SlideKind.Weather in options || SlideKind.Alert in options) &&
                app.canShowForecast() &&
                System.currentTimeMillis() - p.getLong("forecastTime", 0) !in 0L until BriefControls.refreshMs("weatherRefresh")) {
                koin.get<NowBriefRepository>().widgetWeather()?.let { cacheWeather(app, it); changed = true }
            }
            if (changed) {
                BriefHomeWidget.refresh(app)
                refresh(app, false)
            }
        }

        fun cacheWeather(app: Context, w: WeatherData) {
            if (w.defaultCity || w.forecast.isEmpty() || w.cityId != app.manualCity()?.cityId || !app.canShowForecast()) return
            val alert = w.forecastAlert(System.currentTimeMillis())
            app.getSharedPreferences("brief", 0).edit()
                .putString("forecastCity", w.cityId)
                .putString("weather", "${w.temperature.roundToInt()}°C · ${w.condition}")
                .putString("details", "Rain ${w.rainChance}% · Humidity ${w.humidity}%")
                .putInt("skyCode", w.forecast.first().code)
                .putString("sun", w.nextSunEvent)
                .putString("alert", alert.label).putLong("alertUntil", alert.expires)
                .putLong("forecastTime", System.currentTimeMillis()).apply()
            BriefHomeWidget.refresh(app)
        }

        private fun ids(app: Context) = AppWidgetManager.getInstance(app)
            .getAppWidgetIds(ComponentName(app, BriefWidget::class.java))

        private fun clock(ms: Long) = SimpleDateFormat("EEE h:mm a", Locale.getDefault()).format(Date(ms))

        internal fun cards(app: Context, o: SlideOptions, art: BriefArt): List<Pair<Slide, Int>> {
            val p = app.getSharedPreferences("brief", 0)
            val now = System.currentTimeMillis()
            val local = app.widgetForecastAllowed() &&
                now - p.getLong("forecastTime", 0) in 0L..5400000L
            val today = LocalDate.now()
            val events = if (SlideKind.Events in o.cards && app.allowed(Manifest.permission.READ_CALENDAR))
                runCatching { app.readTodayEvents(today) }.getOrDefault(emptyList()) else emptyList()
            val upcoming = events.firstOrNull { it.begin > now && it.time != null }
                ?: if (SlideKind.Events in o.cards && app.allowed(Manifest.permission.READ_CALENDAR))
                    runCatching { app.readTodayEvents(today.plusDays(1))
                        .firstOrNull { it.time != null && it.begin <= now + 86400000L } }.getOrNull() else null
            val steps = if (SlideKind.Steps in o.cards && app.allowed(Manifest.permission.ACTIVITY_RECOGNITION) &&
                p.getString("stepDay", "") == today.toString()) p.getLong("steps", 0) else null
            fun weather(key: String) = if (local) p.getString(key, "").orEmpty() else ""
            val alert = if (now < p.getLong("alertUntil", Long.MAX_VALUE)) weather("alert") else ""
            val signals = app.signals(now, events, steps, alert, weather("sun"), o.cards)
            val highlights = signals.highlights()
            val available = o.order.filter { it in o.cards }.mapNotNull { kind ->
                val slide = when (kind) {
                    SlideKind.Greeting -> greeting(art, o.name)
                    SlideKind.Highlight -> widgetHighlight(highlights)
                    SlideKind.Weather -> weather("weather").takeIf { it.isNotBlank() }?.let { Slide("Now Brief", it) }
                    SlideKind.Alert -> signals.outlook.takeIf { it.isNotBlank() }?.let { Slide("Weather outlook", it) }
                    SlideKind.Events -> upcoming?.let { Slide(clock(it.begin), it.title) }
                    SlideKind.Alarm -> app.getSystemService(AlarmManager::class.java).nextAlarmClock
                        ?.let { Slide("Next alarm", clock(it.triggerTime)) }
                    SlideKind.Steps -> steps?.let { Slide("Today’s activity", "%,d / 8,000 steps".format(it)) }
                    SlideKind.Battery -> signals.battery?.let { level ->
                        Slide("Battery", "$level% · " + when {
                            level == 100 -> "Fully charged"
                            signals.charging -> "Charging"
                            else -> "On battery"
                        })
                    }
                }
                slide?.let { kind to it }
            }
            return rotateCards(available, highlights, o.smart).map { (kind, slide) ->
                slide to o.duration(kind)
            }.ifEmpty { listOf(Slide("Now Brief") to 5) }
        }

        private suspend fun render(app: Context) {
            val ids = ids(app)
            if (ids.isEmpty()) return
            val o = SlideOptions.load(app)
            val animate = o.motion && app.motionAllowed()
            val art = BriefArt.current()
            val slides = cards(app, o, art)
            // ViewFlipper has one clock. Share a bitmap across consecutive slots of a longer card.
            val tick = SlideOptions.durations.last { t -> slides.all { it.second % t == 0 } }
            val fade = animate && slides.size > 1
            // A repeated slot must stay still. Use overlapping alpha only for mixed timers.
            val mixed = fade && slides.any { it.second != tick }
            val layout = when (tick) {
                5 -> when {
                    mixed -> R.layout.brief_rotate_5_blend
                    fade -> R.layout.brief_rotate_5_fade
                    else -> R.layout.brief_rotate_5
                }
                10 -> when {
                    mixed -> R.layout.brief_rotate_10_blend
                    fade -> R.layout.brief_rotate_10_fade
                    else -> R.layout.brief_rotate_10
                }
                15 -> when {
                    mixed -> R.layout.brief_rotate_15_blend
                    fade -> R.layout.brief_rotate_15_fade
                    else -> R.layout.brief_rotate_15
                }
                60 -> if (fade) R.layout.brief_rotate_60_fade else R.layout.brief_rotate_60
                else -> when {
                    mixed -> R.layout.brief_rotate_30_blend
                    fade -> R.layout.brief_rotate_30_fade
                    else -> R.layout.brief_rotate_30
                }
            }
            val open = PendingIntent.getActivity(app, 1, Intent(app, NowBriefActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val manager = AppWidgetManager.getInstance(app)
            val metrics = app.resources.displayMetrics
            val uniqueSlides = slides.map { it.first }.distinct()
            val budget = metrics.widgetPixels()
            val textBudget = budget / (uniqueSlides.size + 1)
            ids.forEach { id ->
                val bounds = manager.getAppWidgetOptions(id)
                val lock = bounds.isLockWidget(app, id)
                val height = lockPillHeight(o.lockHeight, bounds.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT))
                val size = if (lock) slideViewport.copy(height = height) else bounds.widgetSize()
                val scale = size.slideScale(metrics.density, textBudget)
                val backgroundBudget = budget - uniqueSlides.size * slideViewport.pixelCount(scale)
                val images = uniqueSlides.associateWith { slideText(o, it, scale) }
                val views = RemoteViews(app.packageName, layout)
                val gradient = o.gradientResource(art, lock && animate)
                if (gradient != 0) {
                    views.setImageViewResource(R.id.slide_background, gradient)
                    views.setInt(R.id.slide_background, "setImageAlpha", o.opacity * 255 / 100)
                } else {
                    val background = if (lock) slideBackground(app, art, o, animate, scale)
                        else rotatingBackground(app, art, o, animate, size, backgroundBudget)
                    views.setImageViewBitmap(R.id.slide_background, background)
                    // The launcher may reuse a view whose previous drawable had custom opacity.
                    views.setInt(R.id.slide_background, "setImageAlpha", 255)
                }
                views.removeAllViews(R.id.brief_widget)
                views.setImageViewResource(R.id.slide_icon, when {
                    !animate -> 0
                    lock -> art.settledLockLayer()
                    else -> art.motionLayer()
                })
                views.setOnClickPendingIntent(R.id.slide_container, open)
                slides.forEach { (slide, duration) ->
                    val image = images.getValue(slide)
                    repeat(duration / tick) {
                        val child = RemoteViews(app.packageName, R.layout.brief_slide)
                        child.setImageViewBitmap(R.id.slide_text, image)
                        child.setContentDescription(R.id.slide_text, "${slide.title} ${slide.subtitle}")
                        views.addView(R.id.brief_widget, child)
                    }
                }
                views.setDisplayedChild(R.id.brief_widget, 0)
                currentCoroutineContext().ensureActive()
                // Give all three fitCenter layers one centered viewport. LockStar
                // can resize its outer frame independently of the visible pill.
                val widget = if (lock) RemoteViews(app.packageName, R.layout.brief_lock_frame).apply {
                    setViewLayoutHeight(R.id.lock_pill, height.toFloat(), android.util.TypedValue.COMPLEX_UNIT_DIP)
                    removeAllViews(R.id.lock_pill)
                    addView(R.id.lock_pill, views)
                } else views
                manager.updateAppWidget(id, widget)
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                BriefHomeWidget.refresh(context)
                update(context)
            }
            Intent.ACTION_BOOT_COMPLETED,
            AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED -> update(context)
            else -> super.onReceive(context, intent)
        }
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        // Capture the editor's placement hint before an asynchronous render re-reads the options.
        options.isLockWidget(context, id)
        update(context)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val edit = context.getSharedPreferences("brief", 0).edit()
        appWidgetIds.forEach { edit.remove(placementKey(it)) }
        edit.apply()
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = update(context)

    private fun update(context: Context) {
        val pending = goAsync()
        scope.launch {
            try {
                refresh(context)
                withTimeoutOrNull(8000) {
                    request?.join()
                    rendering?.join()
                }
            } finally { pending?.finish() }
        }
    }
}
