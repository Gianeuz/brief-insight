// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import android.app.Application
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.context.startKoin
import com.kakao.taxi.di.appModule
import android.app.NotificationManager
import com.kakao.taxi.service.NowBriefService

class MainApplication : Application() {
    private val taskListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if ((key == null || key == "list.Tasks") && widgetChoices.all.values.any { it.toString().startsWith("Tasks|") })
            BriefHomeWidget.refresh(this)
    }

    override fun onCreate() {
        super.onCreate()
        routinePrefs.registerOnSharedPreferenceChangeListener(taskListener)

        startKoin {
            androidLogger()
            androidContext(this@MainApplication)
            modules(appModule)
        }

        // On upgrade, retire the old meter channel and its group together.
        getSystemService(NotificationManager::class.java).deleteNotificationChannelGroup("nowbrief_live_channel")
        NowBriefService.createNotificationChannel(this)
        com.kakao.taxi.updates.scheduleUpdates(this)
    }
}
