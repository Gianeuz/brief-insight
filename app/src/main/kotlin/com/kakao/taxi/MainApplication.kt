// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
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
        BriefControls.init(this)
        routinePrefs.registerOnSharedPreferenceChangeListener(taskListener)

        startKoin {
            androidLogger()
            androidContext(this@MainApplication)
            modules(appModule)
        }

        ContextCompat.registerReceiver(this,object : BroadcastReceiver() {
            private var paused: Boolean? = null
            override fun onReceive(context: Context,intent: Intent) {
                val next = context.pauseHomeRotation()
                if (next != paused && BriefHomeWidget.installed(context)) BriefHomeWidget.refresh(context)
                paused = next
            }
        },IntentFilter(Intent.ACTION_BATTERY_CHANGED).apply {
            addAction(android.os.PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        }, ContextCompat.RECEIVER_NOT_EXPORTED)

        // Android delivers screen wakes only to dynamically registered receivers.
        ContextCompat.registerReceiver(this, object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == Intent.ACTION_SCREEN_ON) BriefWidget.onLockScreenWake(applicationContext)
            }
        }, IntentFilter(Intent.ACTION_SCREEN_ON), ContextCompat.RECEIVER_NOT_EXPORTED)

        // On upgrade, retire the old meter channel and its group together.
        getSystemService(NotificationManager::class.java).deleteNotificationChannelGroup("nowbrief_live_channel")
        NowBriefService.createNotificationChannel(this)
        com.kakao.taxi.updates.scheduleUpdates(this)
    }
}
