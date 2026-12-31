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

internal const val ACTION_HOME_WIDGET_TIME_SYNC = "com.kakao.taxi.action.HOME_WIDGET_TIME_SYNC"

internal fun nextBriefPeriodMillis(now: ZonedDateTime): Long {
    val boundaries = listOf(4, 12, 17, BriefArt.NIGHT_START)
    val nextHour = boundaries.firstOrNull { it > now.hour }
    val target = if (nextHour != null) {
        now.withHour(nextHour).withMinute(0).withSecond(0).withNano(0)
    } else {
        now.plusDays(1).withHour(boundaries.first()).withMinute(0).withSecond(0).withNano(0)
    }
    return target.toInstant().toEpochMilli()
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
            val triggerAt = nextBriefPeriodMillis(ZonedDateTime.now())
            runCatching {
                alarm.setAndAllowWhileIdle(AlarmManager.RTC, triggerAt, pending)
            }.onFailure {
                runCatching { alarm.set(AlarmManager.RTC, triggerAt, pending) }
            }
        }

        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            providers.forEach { type ->
                val ids = manager.getAppWidgetIds(ComponentName(context, type))
                if (ids.isNotEmpty()) render(context, manager, ids, type)
            }
            scheduleTimeSync(context)
        }

        private fun render(context: Context, manager: AppWidgetManager, ids: IntArray, type: Class<*>) {
            val options = SlideOptions.load(context)
            val data = context.widgetSky(options)
            val art = BriefArt.current()
            val home = context.homeChoice()
            val default = when (type) {
                WeatherWidget::class.java -> "Weather"
                OverviewWidget::class.java -> "Overview"
                else -> home.layout
            }
            ids.forEach { id ->
                val choice = context.widgetChoice(id)
                val mode = choice.resolved(default)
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
                            setInt(R.id.brief_home_container, "setBackgroundResource", art.greetingPillBackground())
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
                        removeAllViews(R.id.home_flipper)
                        addView(R.id.home_flipper, styleView(home.primary))
                        addView(R.id.home_flipper, styleView(home.other))
                    }
                } else styleView(mode)
                manager.updateAppWidget(id, views)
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
            Intent.ACTION_MY_PACKAGE_REPLACED -> refresh(context)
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
        render(context, manager, intArrayOf(id), javaClass)
        scheduleTimeSync(context)
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        render(context, manager, ids, javaClass)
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
