// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import androidx.core.content.edit
import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.TypedValue
import android.widget.RemoteViews
import com.kakao.taxi.service.BriefArt
import java.time.ZonedDateTime
import kotlinx.coroutines.launch

internal const val ACTION_HOME_WIDGET_TIME_SYNC = "com.kakao.taxi.action.HOME_WIDGET_TIME_SYNC"

internal fun nextBriefPeriodMillis(now: ZonedDateTime): Long {
    return BriefControls.schedule.next(now)
}

class WeatherWidget : BriefHomeWidget()
class OverviewWidget : BriefHomeWidget()

open class BriefHomeWidget : AppWidgetProvider() {
    companion object {
        internal val providers = listOf(BriefHomeWidget::class.java, WeatherWidget::class.java, OverviewWidget::class.java)

        fun installed(context: Context) = providers.any {
            AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, it)).isNotEmpty()
        }

        private fun syncPendingIntent(context: Context): PendingIntent =
            PendingIntent.getBroadcast(
                context,
                9401,
                Intent(context, BriefHomeWidget::class.java).setAction(ACTION_HOME_WIDGET_TIME_SYNC),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )

        internal fun scheduleTimeSync(context: Context) {
            val app = context.applicationContext
            val alarm = app.getSystemService(AlarmManager::class.java) ?: return
            val pending = syncPendingIntent(app)
            if (!installed(app)) {
                alarm.cancel(pending)
                return
            }
            val nextPeriod = nextBriefPeriodMillis(ZonedDateTime.now())
            val calendar = app.widgetChoices.all.values.any { it.toString().startsWith("Next event|") }
            val triggerAt = if (calendar) minOf(nextPeriod,System.currentTimeMillis()+15*60000L) else nextPeriod
            runCatching {
                alarm.setAndAllowWhileIdle(AlarmManager.RTC, triggerAt, pending)
            }.onFailure {
                runCatching { alarm.set(AlarmManager.RTC, triggerAt, pending) }
            }
        }

        fun refresh(context: Context) = refreshAll(context, null)

        private fun refreshAll(context: Context, event: List<String>?) {
            val manager = AppWidgetManager.getInstance(context)
            providers.forEach { type ->
                val ids = manager.getAppWidgetIds(ComponentName(context, type))
                if (ids.isNotEmpty()) render(context, manager, ids, type, event)
            }
            scheduleTimeSync(context)
        }

        private val events = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)
        private fun loadNextEvent(context: Context,id: Int,type: Class<*>) {
            val c = context.applicationContext
            events.launch {
                val label = c.nextEventLines()
                if (c.widgetChoice(id).mode == "Next event") {
                    val manager = AppWidgetManager.getInstance(c)
                    if (id in manager.getAppWidgetIds(ComponentName(c,type)))
                        render(c,manager,intArrayOf(id),type,label)
                }
            }
        }

        private fun render(context: Context, manager: AppWidgetManager, ids: IntArray, type: Class<*>,
                           event: List<String>? = null) {
            val options = SlideOptions.load(context)
            val data = context.widgetSky(options).copy(event = event)
            val art = BriefArt.current()
            val home = context.homeChoice()
            val default = when (type) {
                WeatherWidget::class.java -> "Weather"
                OverviewWidget::class.java -> "Overview"
                else -> home.layout
            }
            ids.forEach { id ->
                val choice = context.widgetChoice(id)
                val configured = choice.resolved(default)
                val mode = if (configured == HomeChoice.ROTATE && context.pauseHomeRotation()) home.primary else configured
                if (mode == "Next event" && event == null) {
                    loadNextEvent(context, id, type)
                    return@forEach
                }
                val open = PendingIntent.getActivity(context, id, Intent(context, NowBriefActivity::class.java)
                    .setAction("${context.packageName}.widget.$id")
                    .putExtra(WIDGET_PAGE, choice.page).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                val size = manager.getAppWidgetOptions(id).widgetSize()
                fun styleView(style: String): RemoteViews {
                    return if (style == HomeChoice.ORIGINAL) {
                        val greetingLabel = art.greetingLabel()
                        val clockDp = minOf(size.height * 0.175f, size.width * 0.085f, 15f).coerceAtLeast(10f)
                        val greetDp = minOf(size.height * 0.25f, size.width * 0.115f, 21f).coerceAtLeast(12f)
                        RemoteViews(context.packageName, R.layout.brief_home_greeting).apply {
                            setImageViewBitmap(R.id.home_gradient,art.backgroundBitmap(size))
                            setTextViewTextSize(R.id.brief_home_clock, TypedValue.COMPLEX_UNIT_DIP, clockDp)
                            setTextViewText(R.id.brief_home_greeting, greetingLabel)
                            setTextViewTextSize(R.id.brief_home_greeting, TypedValue.COMPLEX_UNIT_DIP, greetDp)
                            setContentDescription(R.id.brief_home_container, "$greetingLabel · Open ${widgetPages[choice.page]}")
                            setOnClickPendingIntent(R.id.brief_home_container, open)
                        }
                    } else {
                        val (bitmap, description) = context.widgetArtwork(art, options, data, size, style)
                        RemoteViews(context.packageName, R.layout.brief_home).apply {
                            setImageViewBitmap(R.id.brief_home, bitmap)
                            setContentDescription(R.id.brief_home, "$description · Open ${widgetPages[choice.page]}")
                            setOnClickPendingIntent(R.id.brief_home, open)
                        }
                    }
                }
                val views = if (mode == HomeChoice.ROTATE) {
                    RemoteViews(context.packageName, R.layout.brief_home_rotate).apply {
                        setInt(R.id.home_flipper, "setFlipInterval", home.intervalMillis)
                        removeAllViews(R.id.home_flipper)
                        addView(R.id.home_flipper, styleView(home.primary))
                        addView(R.id.home_flipper, styleView(home.other))
                    }
                } else styleView(mode)
                manager.updateAppWidget(id, views)
            }
        }
    }

    // Keep the broadcast alive while reading the calendar off the main thread.
    private fun withCalendar(context: Context, draw: (List<String>?) -> Unit) {
        if (context.widgetChoices.all.values.none { it.toString().startsWith("Next event|") }) {
            draw(null)
            return
        }
        val pending = goAsync()
        events.launch {
            try {
                draw(context.nextEventLines())
            } finally {
                pending?.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_HOME_WIDGET_TIME_SYNC,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> withCalendar(context) { refreshAll(context, it) }
            else -> super.onReceive(context, intent)
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        context.widgetChoices.edit { appWidgetIds.forEach { remove(it.toString()) } }
        scheduleTimeSync(context)
    }

    override fun onDisabled(context: Context) {
        scheduleTimeSync(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        withCalendar(context) { render(context, manager, intArrayOf(id), javaClass, it) }
        scheduleTimeSync(context)
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        withCalendar(context) { render(context, manager, ids, javaClass, it) }
        scheduleTimeSync(context)
        BriefWidget.refresh(context)
    }
}

@androidx.annotation.DrawableRes
internal fun BriefArt.homeArtwork() = when (this) {
    BriefArt.MORNING -> R.drawable.brief_home_morning
    BriefArt.AFTERNOON -> R.drawable.brief_home_afternoon
    BriefArt.EVENING -> R.drawable.brief_home_evening
    BriefArt.NIGHT -> R.drawable.brief_home
}
