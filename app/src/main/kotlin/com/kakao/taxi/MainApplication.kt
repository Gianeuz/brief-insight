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
    override fun onCreate() {
        super.onCreate()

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
