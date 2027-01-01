// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import android.animation.ValueAnimator
import android.content.*
import android.os.PowerManager
import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.awaitCancellation

internal val LocalBriefMotion = compositionLocalOf { true }
internal val LocalWallpaper = compositionLocalOf { false }

internal fun Context.motionAllowed() =
    !BriefControls.saver && !getSharedPreferences("brief", 0).getBoolean("reduceMotion", false) &&
        !getSystemService(PowerManager::class.java).isPowerSaveMode && ValueAnimator.areAnimatorsEnabled()

// Keep the exact mode value (e.g. 119.88 Hz) for Android 12/13. Leave standard
// displays to the system and never select a different resolution or a fixed mode ID.
internal fun briefRefreshRate(rates: List<Float>): Float? =
    rates.filter { it > 60.5f && it <= 120.5f }.maxOrNull()

@Composable
internal fun ComponentActivity.BriefAppearance(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val prefs = context.getSharedPreferences("brief", 0)
    var motion by remember { mutableStateOf(context.motionAllowed()) }
    var adaptive by remember { mutableStateOf(prefs.getBoolean("adaptive", false)) }
    LaunchedEffect(lifecycle, BriefControls.saver) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val original = window.attributes.preferredRefreshRate
            val preferred = display?.let { screen ->
                val current = screen.mode
                val modes = screen.supportedModes.filter {
                    it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight
                }
                briefRefreshRate(modes.map { it.refreshRate })
            }
            fun requestRate(rate: Float) {
                val params = window.attributes
                if (params.preferredRefreshRate != rate) {
                    params.preferredRefreshRate = rate
                    window.attributes = params
                }
            }
            fun sync() {
                motion = context.motionAllowed()
                requestRate(if (motion && preferred != null) preferred else original)
                adaptive = prefs.getBoolean("adaptive", false)
            }
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(c: Context, intent: Intent) = sync()
            }
            val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                if (key == "reduceMotion" || key == "adaptive") sync()
            }
            prefs.registerOnSharedPreferenceChangeListener(listener)
            context.registerReceiver(receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))
            sync()
            try { awaitCancellation() } finally {
                context.unregisterReceiver(receiver)
                prefs.unregisterOnSharedPreferenceChangeListener(listener)
                requestRate(original)
                motion = false
            }
        }
    }
    CompositionLocalProvider(LocalBriefMotion provides motion, LocalWallpaper provides adaptive, content = content)
}
