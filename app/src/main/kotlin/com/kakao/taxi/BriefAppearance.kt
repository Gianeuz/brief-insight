// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import android.animation.ValueAnimator
import android.content.*
import android.os.PowerManager
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.awaitCancellation

internal val LocalBriefMotion = compositionLocalOf { true }
internal val LocalWallpaper = compositionLocalOf { false }

internal fun Context.motionAllowed() =
    !getSharedPreferences("brief", 0).getBoolean("reduceMotion", false) &&
        !getSystemService(PowerManager::class.java).isPowerSaveMode && ValueAnimator.areAnimatorsEnabled()

@Composable
internal fun BriefAppearance(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val prefs = context.getSharedPreferences("brief", 0)
    var motion by remember { mutableStateOf(context.motionAllowed()) }
    var adaptive by remember { mutableStateOf(prefs.getBoolean("adaptive", false)) }
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            fun sync() {
                motion = context.motionAllowed()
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
                motion = false
            }
        }
    }
    CompositionLocalProvider(LocalBriefMotion provides motion, LocalWallpaper provides adaptive, content = content)
}
