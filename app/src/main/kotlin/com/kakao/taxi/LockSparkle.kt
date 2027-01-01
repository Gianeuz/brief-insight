package com.kakao.taxi

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import com.kakao.taxi.service.BriefArt

internal const val SPARKLE_COOLDOWN_MS = 5 * 60_000L

internal fun sparkleDue(last: Long, now: Long): Boolean =
    last < 0L || now < last || now - last >= SPARKLE_COOLDOWN_MS

// Elapsed time includes sleep and is unaffected by timezone or wall-clock changes.
// The overlay and LockStar can both receive the same wake, so track each host separately.
internal enum class LockSparkle {
    Overlay, Widget;

    @Synchronized
    fun claim(context: Context): Boolean {
        val prefs = context.getSharedPreferences("lock_motion", Context.MODE_PRIVATE)
        val boot = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)
        val now = SystemClock.elapsedRealtime()
        if (prefs.getInt("$name.boot", -1) == boot && !sparkleDue(prefs.getLong(name, -1L), now)) {
            return false
        }
        prefs.edit().putLong(name, now).putInt("$name.boot", boot).apply()
        return true
    }
}

internal fun BriefArt.lockLayer(intro: Boolean) =
    if (intro) lockMotionLayer() else motionLayer()
