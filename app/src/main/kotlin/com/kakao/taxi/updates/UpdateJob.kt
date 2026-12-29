// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi.updates

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.kakao.taxi.BuildConfig
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import com.kakao.taxi.data.repository.dataStore

private const val UPDATE_ID = 13370
private const val CHANNEL = "software_updates"

internal fun scheduleUpdates(context: Context) {
    val scheduler = context.getSystemService(JobScheduler::class.java)
    CoroutineScope(Dispatchers.IO).launch {
        context.dataStore.data.map { it[automatic] ?: true }.distinctUntilChanged()
            .catch { if (it !is java.io.IOException) throw it }
            .collect { enabled ->
                if (!enabled) {
                    scheduler.cancel(UPDATE_ID)
                    context.clearUpdateNotification()
                } else if (scheduler.getPendingJob(UPDATE_ID) == null) {
                    scheduler.schedule(JobInfo.Builder(UPDATE_ID, ComponentName(context, UpdateJob::class.java))
                        .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                        .setPeriodic(6 * 60 * 60_000L, 60 * 60_000L)
                        .setPersisted(true)
                        .build())
                }
            }
    }
}

internal fun Context.clearUpdateNotification() =
    getSystemService(NotificationManager::class.java).cancel(UPDATE_ID)

internal fun Context.postUpdate(release: Release): Boolean {
    val manager = getSystemService(NotificationManager::class.java)
    if (!manager.areNotificationsEnabled()) return false
    manager.createNotificationChannel(NotificationChannel(CHANNEL, "Software updates",
        NotificationManager.IMPORTANCE_DEFAULT))
    if (manager.getNotificationChannel(CHANNEL).importance == NotificationManager.IMPORTANCE_NONE) return false
    val page = Intent(Intent.ACTION_VIEW, Uri.parse("$PROJECT/releases/tag/${release.version}"))
    val open = PendingIntent.getActivity(this, UPDATE_ID, page,
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    val summary = "Installed ${BuildConfig.VERSION_NAME} · Tap for release notes and APK"
    val details = release.highlights.joinToString("\n") { "• $it" }.ifEmpty { summary }
    val notification = Notification.Builder(this, CHANNEL)
        .setSmallIcon(android.R.drawable.stat_sys_download_done)
        .setContentTitle("Now Brief ${release.version} is available")
        .setContentText(summary)
        .setStyle(Notification.BigTextStyle().bigText(details))
        .setContentIntent(open)
        .setAutoCancel(true)
        .build()
    manager.notify(UPDATE_ID, notification)
    return true
}

class UpdateJob : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var running: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        if (!getSystemService(NotificationManager::class.java).areNotificationsEnabled()) return false
        running = scope.launch {
            val result = checkLatest(manual = false, background = true)
            jobFinished(params, result.message == RETRY)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        running?.cancel()
        return true
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
