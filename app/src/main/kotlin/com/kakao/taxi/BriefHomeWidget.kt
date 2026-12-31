// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import androidx.core.content.edit
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.os.Bundle
import com.kakao.taxi.service.BriefArt

class WeatherWidget : BriefHomeWidget()
class OverviewWidget : BriefHomeWidget()

open class BriefHomeWidget : AppWidgetProvider() {
    companion object {
        internal val providers = listOf(BriefHomeWidget::class.java, WeatherWidget::class.java, OverviewWidget::class.java)

        fun installed(context: Context) = providers.any {
            AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, it)).isNotEmpty()
        }

        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            providers.forEach { type ->
                val ids = manager.getAppWidgetIds(ComponentName(context, type))
                if (ids.isNotEmpty()) render(context, manager, ids, type)
            }
        }

        private fun render(context: Context, manager: AppWidgetManager, ids: IntArray, type: Class<*>) {
            val options = SlideOptions.load(context)
            val data = context.widgetSky(options)
            val art = BriefArt.current()
            val default = when (type) {
                WeatherWidget::class.java -> "Weather"
                OverviewWidget::class.java -> "Overview"
                else -> context.homeChoice().layout
            }
            ids.forEach { id ->
                val choice = context.widgetChoice(id)
                val mode = choice.resolved(default)
                val open = PendingIntent.getActivity(context, id, Intent(context, NowBriefActivity::class.java)
                    .setAction("${context.packageName}.widget.$id")
                    .putExtra(WIDGET_PAGE, choice.page).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                val size = manager.getAppWidgetOptions(id).widgetSize()
                val views = RemoteViews(context.packageName, R.layout.brief_home)
                val (bitmap, description) = context.widgetArtwork(art, options, data, size, mode)
                views.setImageViewBitmap(R.id.brief_home, bitmap)
                views.setContentDescription(R.id.brief_home, "$description · Open ${widgetPages[choice.page]}")
                views.setOnClickPendingIntent(R.id.brief_home, open)
                manager.updateAppWidget(id, views)
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        context.widgetChoices.edit { appWidgetIds.forEach { remove(it.toString()) } }
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        render(context, manager, intArrayOf(id), javaClass)

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        render(context, manager, ids, javaClass)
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
