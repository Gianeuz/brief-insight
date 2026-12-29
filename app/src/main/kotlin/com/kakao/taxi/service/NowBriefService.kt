// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi.service

import com.kakao.taxi.BriefHomeWidget
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.view.Display
import android.os.PowerManager
import androidx.core.content.ContextCompat
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.util.Log
import android.graphics.drawable.Icon
import androidx.core.graphics.drawable.toBitmap
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject
import com.kakao.taxi.NowBriefActivity
import com.kakao.taxi.R
import com.kakao.taxi.data.repository.DataStoreRepository
import com.kakao.taxi.data.repository.HealthConnectRepository
import com.kakao.taxi.data.repository.NowBriefRepository
import com.kakao.taxi.data.repository.dataStore
import java.util.Calendar

class NowBriefService : Service() {

    companion object {
        private const val TAG = "NowBriefService"
        const val NOTIFICATION_ID = 2001
        private const val LOCKED_ID = 2002
        private const val QUIET_CHANNEL_ID = "brief_status_only"
        private const val LAST_UNLOCK_ALERT = "last_unlock_alert"
        private const val COOLDOWN_MS = 5 * 60 * 60 * 1000L

        private const val SAMSUNG_CHANNEL_ID = "nowbrief_samsung_nowbar"
        private const val LIVE_CHANNEL_ID    = "nowbrief_live"

        fun createNotificationChannels(context: android.content.Context) {
            val manager = context.getSystemService(NOTIFICATION_SERVICE) as NotificationManager

            if (manager.getNotificationChannel(QUIET_CHANNEL_ID) == null) {
                manager.createNotificationChannel(NotificationChannel(
                    QUIET_CHANNEL_ID, "Now Brief quiet status chip", NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Keeps the chip available between automatic briefings"
                    setShowBadge(false)
                    setSound(null, null)
                    enableVibration(false)
                })
            }

            // Use the existing channel only for an eligible unlock.
            if (manager.getNotificationChannel(SAMSUNG_CHANNEL_ID) == null) {
                NotificationChannel(
                    SAMSUNG_CHANNEL_ID,
                    "NowBrief Now Bar",                     // name shown in settings
                    NotificationManager.IMPORTANCE_MIN      // hidden from drawer
                ).apply {
                    description = "Powers the Samsung Now Bar pill — invisible in notification drawer"
                    setShowBadge(false)
                    setSound(null, null)
                    enableLights(false)
                    enableVibration(false)
                }.also { manager.createNotificationChannel(it) }
            }

            // Non-Samsung: quiet but visible channel for Android 16 Live Update
            if (manager.getNotificationChannel(LIVE_CHANNEL_ID) == null) {
                NotificationChannel(
                    LIVE_CHANNEL_ID,
                    "NowBrief Live",
                    NotificationManager.IMPORTANCE_LOW      // must NOT be MIN for promotion
                ).apply {
                    description = "NowBrief live brief — weather, news and AI summary"
                    setShowBadge(false)
                    setSound(null, null)
                    enableLights(false)
                    enableVibration(false)
                }.also { manager.createNotificationChannel(it) }
            }
        }

        // Keep old name for callers in MainApplication
        fun createNotificationChannel(context: android.content.Context) =
            createNotificationChannels(context)
    }

    private val briefRepository: NowBriefRepository by inject()
    private val healthRepository: HealthConnectRepository by inject()
    private val notificationManager by lazy {
        getSystemService(NOTIFICATION_SERVICE) as NotificationManager
    }
    private val scope = CoroutineScope(Dispatchers.Default)
    private var refreshJob: Job? = null
    private var tickJob: Job? = null
    private var unlockJob: Job? = null
    private var routines: Job? = null
    private var hcJob: Job? = null
    private var chipIndex = 0
    private var overlay: BriefOverlay? = null
    private var overlayMode = false
    private var foregroundId = 0
    private val prefs by lazy { getSharedPreferences("brief", MODE_PRIVATE) }
    private var alertSession = false
    private var chipTime = 0L
    private var secondary = "Tap to open your daily brief"
    private val power by lazy { getSystemService(PowerManager::class.java) }
    private val keyguard by lazy { getSystemService(KeyguardManager::class.java) }
    private val displays by lazy { getSystemService(DisplayManager::class.java) }
    private var awaitingUnlock = false

    // Samsung can deliver SCREEN_OFF after a rapid wake has already started.
    // Retire the live card at the panel transition, before SystemUI redraws it.
    private val panelListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(id: Int) = Unit
        override fun onDisplayRemoved(id: Int) = Unit
        override fun onDisplayChanged(id: Int) {
            if (id != Display.DEFAULT_DISPLAY || foregroundId != NOTIFICATION_ID) return
            if (power.isInteractive && !keyguard.isKeyguardLocked) return
            when (displays.getDisplay(id)?.state) {
                Display.STATE_OFF, Display.STATE_DOZE, Display.STATE_DOZE_SUSPEND -> hideChip()
            }
        }
    }

    private fun hideChip() {
        awaitingUnlock = true
        unlockJob?.cancel()
        if (foregroundId == NOTIFICATION_ID) publish()
    }

    private val displayEvents = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (foregroundId == 0 || overlayMode) return
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> hideChip()
                // Some One UI unlocks omit USER_PRESENT. Resume checking on wake,
                // but publish only after both lock checks clear.
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                    awaitingUnlock = false
                    watchUnlock()
                }
            }
        }
    }

    // USER_PRESENT can arrive before One UI has finished dismissing keyguard.
    // Retry only while the display is awake and the live chip is still hidden.
    private fun watchUnlock() {
        unlockJob?.cancel()
        if (!isSamsung || awaitingUnlock || overlayMode || foregroundId != LOCKED_ID) return
        unlockJob = scope.launch(Dispatchers.Main.immediate) {
            var checks = 0
            while (foregroundId == LOCKED_ID && !overlayMode) {
                if (power.isInteractive) {
                    if (!keyguard.isKeyguardLocked && publish() && foregroundId == NOTIFICATION_ID) {
                        Log.d(TAG, "Restored status chip after unlock")
                        break
                    }
                } else if (checks >= 10) break
                delay(when {
                    checks < 40 -> 50L
                    checks < 100 -> 125L
                    else -> 500L
                })
                checks++
            }
        }
    }

    private val isSamsung: Boolean by lazy {
        Build.MANUFACTURER.equals("samsung", ignoreCase = true)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels(this)
        if (isSamsung) displays.registerDisplayListener(panelListener, null)
        if (isSamsung) ContextCompat.registerReceiver(this, displayEvents, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        overlay?.stop()
        overlay = null
        overlayMode = BriefOverlay.enabled(this) && android.provider.Settings.canDrawOverlays(this)
        if (!publish()) {
            stopSelf()
            return START_NOT_STICKY
        }

        watchUnlock()
        tickJob?.cancel()
        if (overlayMode) {
            overlay = BriefOverlay(this).also { it.start() }
        } else {
            startTickingMessages()
        }
        if (refreshJob?.isActive == true) return START_STICKY
        routines?.cancel()
        routines = scope.launch(Dispatchers.IO) {
            val runner = com.kakao.taxi.RoutineRunner(this@NowBriefService)
            while (true) {
                try { runner.check(briefRepository.briefState.value) }
                catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (e: Exception) { Log.w(TAG, "Routine check failed: ${e.javaClass.simpleName}") }
                delay(30_000L)
            }
        }
        startPeriodicRefresh()
        startPeriodicHealthSnapshot()   // force HC parse immediately
        return START_STICKY
    }

    // One UI may retain the live pill when only the notification extras change.
    // Switch foreground IDs so the live notification is removed from the lock screen.
    private fun publish(): Boolean {
        val locked = isSamsung && (awaitingUnlock || !power.isInteractive ||
            keyguard.isKeyguardLocked || keyguard.isDeviceLocked)
        val id = if (locked || overlayMode) LOCKED_ID else NOTIFICATION_ID
        val now = System.currentTimeMillis()
        val restoring = isSamsung && foregroundId == LOCKED_ID && id == NOTIFICATION_ID
        val last = prefs.getLong(LAST_UNLOCK_ALERT, 0L)
        val eligible = restoring && (last == 0L || now - last >= COOLDOWN_MS)
        if (id != foregroundId) {
            alertSession = eligible
            chipTime = if (eligible || last == 0L) now else last
        }
        val notification = buildNotification(liveGreeting(), secondary, locked)
        return try {
            if (id != foregroundId) {
                val previous = foregroundId
                val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                startForeground(id, notification, type)
                foregroundId = id
                if (eligible) prefs.edit().putLong(LAST_UNLOCK_ALERT, now).apply()
                if (restoring) Log.d(TAG, "Unlock alert eligible=$eligible")
                if (previous != 0) notificationManager.cancel(previous)
            } else if (id == NOTIFICATION_ID) {
                notificationManager.notify(id, notification)
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Could not update the Now Brief notification", e)
            false
        }
    }

    private fun liveGreeting(): String {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return when {
            hour < 4  -> "Good night \uD83C\uDF19"
            hour < 12 -> "Good morning \u2600\uFE0F"
            hour < 17 -> "Good afternoon \uD83C\uDF24\uFE0F"
            hour < 21 -> "Good evening \uD83C\uDF05"
            else      -> "Good night \uD83C\uDF19"
        }
    }

    private fun startTickingMessages() {
        tickJob?.cancel()
        tickJob = scope.launch(Dispatchers.Main.immediate) {
            var homePeriod: BriefArt? = null
            while (true) {
                val period = BriefArt.current()
                if (homePeriod != period) {
                    BriefHomeWidget.refresh(this@NowBriefService)
                    homePeriod = period
                }
                val state   = briefRepository.briefState.value
                val now = System.currentTimeMillis()
                val summary = if (now - state.summaryAt in 0L..5_400_000L) state.summary
                    else com.kakao.taxi.data.model.NowBriefSummary()
                val pool    = mutableListOf<String>()

                if (summary.weatherSummary.isNotBlank()) pool.add(summary.weatherSummary)
                if (summary.daySummary.isNotBlank())     pool.add(summary.daySummary)
                summary.tips.filter { it.isNotBlank() }.forEach { pool.add("\uD83D\uDCA1 $it") }
                if (summary.quote.isNotBlank())
                    pool.add("\u201C${summary.quote.take(80)}\u201D")
                summary.music?.let { m ->
                    pool.add("\uD83C\uDFB5 ${m.title} \u00B7 ${m.artist}")
                }
                val w = state.weather
                if (w.forecast.isNotEmpty() && now - state.weatherAt in 0L..5_400_000L)
                    pool.add("${w.icon} ${w.cityName}: ${w.temperature.toInt()}\u00B0C, ${w.condition}")
                if (pool.isEmpty()) pool.add("Tap to open your daily brief")

                secondary = pool[chipIndex % pool.size]
                chipIndex++

                publish()
                delay(30_000L)
            }
        }
    }

    /**
     * Fires HC snapshot immediately on service start, then:
     *  • Every 15 min: refresh snapshot (steps, HR, SpO₂, etc.)
     *  • On day change (midnight): force-reset step baseline + immediate snapshot
     *    so the day's step counter starts from 0 correctly.
     *
     * Day-change detection: compare last-snapshot date stored in DataStore to today.
     * This works even if the phone was off at midnight.
     */
    private fun startPeriodicHealthSnapshot() {
        hcJob?.cancel()
        hcJob = scope.launch(Dispatchers.IO) {
            val ds = DataStoreRepository(this@NowBriefService.dataStore)

            // ── Ring-1: immediate on service start ────────────────────
            runCatching { healthRepository.snapshot() }
                .onSuccess { ds.setLastSnapshotDate(todayDateStr()) }
                .onFailure { Log.e(TAG, "hc initial: ${it.javaClass.simpleName}") }

            // ── Periodic loop ─────────────────────────────────────────
            while (true) {
                delay(15 * 60 * 1000L)  // every 15 min

                // Day-change check: if DataStore date ≠ today → midnight crossed
                if (ds.isNewDay()) {
                    Log.d(TAG, "Day change detected — resetting step baseline, forcing HC re-fetch")
                    // Reset step baseline: HC steps come from todayStart() so they auto-reset.
                    // Sensor steps need the DataStore baseline reset (getDailySteps handles this
                    // automatically on first call of the new day, but we reset explicitly here
                    // so the sensor composable gets 0 immediately rather than waiting for a read).
                    ds.resetStepBaseline(0L)   // 0 = unknown until next sensor event; getDailySteps handles reboot case
                    ds.setLastSnapshotDate(todayDateStr())
                }

                runCatching { healthRepository.snapshot() }
                    .onFailure { Log.e(TAG, "hc periodic: ${it.javaClass.simpleName}") }
            }
        }
    }

    private fun todayDateStr(): String =
        java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date())

    private fun startPeriodicRefresh() {
        refreshJob?.cancel()
        refreshJob = scope.launch {
            try { briefRepository.refreshAll() } catch (e: Exception) { Log.e(TAG, "initial refresh", e) }
            var cycles = 0
            while (true) {
                delay(10 * 60 * 1000L)
                com.kakao.taxi.BriefWidget.refresh(this@NowBriefService, false)
                cycles++
                if (cycles >= 3) {
                    try { briefRepository.refreshAll() } catch (e: Exception) { Log.e(TAG, "periodic", e) }
                    cycles = 0
                } else {
                    try { briefRepository.refreshQuoteAndMusic() } catch (e: Exception) { Log.e(TAG, "quote", e) }
                }
            }
        }
    }

    private fun buildNotification(primaryText: String, secondaryText: String, locked: Boolean): Notification {
        val openIntent = Intent(this, NowBriefActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this, 0, openIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        if (locked || overlayMode) {
            // A foreground service still needs a notification. Do not promote it to a live pill.
            return NotificationCompat.Builder(this, if (isSamsung) QUIET_CHANNEL_ID else SAMSUNG_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_nowbrief)
                .setContentTitle(getString(R.string.app_name))
                .setContentText(if (overlayMode) "Lock-screen overlay enabled" else "Status chip resumes on unlock")
                .setContentIntent(pendingIntent)
                .setVisibility(NotificationCompat.VISIBILITY_SECRET)
                .setOngoing(true)
                .setSilent(true)
                .build()
        }
        return if (isSamsung) buildSamsungNotification(secondaryText, pendingIntent)
        else                  buildLiveUpdateNotification(primaryText, secondaryText, pendingIntent)
    }

    // ── Samsung: Now Bar only, notification drawer hidden ────────────────────

    private val badges by lazy {
        BriefArt.entries.associateWith { art ->
            requireNotNull(getDrawable(art.badge)).toBitmap(144, 144)
        }
    }

    private fun buildSamsungNotification(
        secondaryText: String,
        pendingIntent: PendingIntent
    ): Notification {
        val theme = BriefArt.current()
        // One UI reserves a subtitle row even when the caption is absent.
        // Keep both lines occupied for every greeting to avoid a top-heavy title.
        val primaryText = if (chipIndex > 0 && chipIndex % 2 == 0) "Now Brief" else theme.title
        val caption = "Get today’s highlight"
        val badge = badges.getValue(theme)
        val extras = Bundle().apply {
            putInt("android.ongoingActivityNoti.style", 1)
            putString("android.ongoingActivityNoti.primaryInfo", primaryText)
            putString("android.ongoingActivityNoti.secondaryInfo", caption)
            putString("android.ongoingActivityNoti.nowbarPrimaryInfo", primaryText)
            putString("android.ongoingActivityNoti.nowbarSecondaryInfo", caption)
            putString("android.ongoingActivityNoti.chipExpandedText", theme.title)
            putInt("android.ongoingActivityNoti.chipBgColor", theme.color)
            putParcelable("android.ongoingActivityNoti.chipIcon", Icon.createWithBitmap(badge))
        }

        val channel = if (alertSession) SAMSUNG_CHANNEL_ID else QUIET_CHANNEL_ID
        val notif = NotificationCompat.Builder(this, channel)
            .setWhen(chipTime)
            .setSilent(!alertSession)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSmallIcon(R.drawable.ic_nowbrief)
            .setLargeIcon(badge)
            .setContentTitle(primaryText)
            .setContentText(secondaryText)
            .setContentIntent(pendingIntent)
            .setColor(theme.color)
            .setColorized(true)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addExtras(extras)
            .build()

        // semFlags bit 32768 — tells Samsung One UI to show this in the Now Bar
        try {
            val field = Notification::class.java.getDeclaredField("semFlags")
            field.isAccessible = true
            field.setInt(notif, field.getInt(notif) or 32768)
        } catch (_: Exception) {}

        return notif
    }

    // ── Non-Samsung: Android 16 Live Update promoted chip ────────────────────

    private fun buildLiveUpdateNotification(
        primaryText: String,
        secondaryText: String,
        pendingIntent: PendingIntent
    ): Notification {
        // Chip label ≤ 7 chars fits fully in the 96dp pill
        val chipText = Regex("""(\d+)°C""").find(secondaryText)?.value
            ?: listOf("Brief", "News", "Now", "Live")[chipIndex % 4]

        return NotificationCompat.Builder(this, LIVE_CHANNEL_ID)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setAutoCancel(false)
            .setSmallIcon(R.drawable.ic_nowbrief)
            .setContentTitle(primaryText)
            .setContentText(secondaryText)
            .setContentIntent(pendingIntent)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setShortCriticalText(chipText)
            .setRequestPromotedOngoing(true)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText(secondaryText)
                    .setBigContentTitle(primaryText)
            )
            .build()
    }

    override fun onDestroy() {
        routines?.cancel()
        unlockJob?.cancel()
        if (isSamsung) {
            displays.unregisterDisplayListener(panelListener)
            unregisterReceiver(displayEvents)
        }
        overlay?.stop()
        super.onDestroy()
        refreshJob?.cancel()
        tickJob?.cancel()
        hcJob?.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
    }
}
