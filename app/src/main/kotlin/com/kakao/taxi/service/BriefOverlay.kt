// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi.service

import android.animation.ValueAnimator
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.PixelFormat
import android.graphics.drawable.Animatable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.BitmapDrawable
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import android.view.animation.LinearInterpolator
import android.widget.ImageView
import com.kakao.taxi.ClassicFlow
import androidx.core.content.ContextCompat
import com.kakao.taxi.NowBriefActivity
import com.kakao.taxi.BriefWidget
import com.kakao.taxi.lockMotionLayer
import com.kakao.taxi.settledLockLayer
import com.kakao.taxi.LockSparkle
import com.kakao.taxi.Slide
import com.kakao.taxi.SlideOptions
import com.kakao.taxi.gradientResource
import com.kakao.taxi.slideText
import kotlin.math.roundToInt

internal class BriefOverlay(private val context: Context) {
    companion object {
        fun enabled(context: Context) = context.getSharedPreferences("brief", Context.MODE_PRIVATE)
            .getBoolean("overlay", true)

        fun setEnabled(context: Context, enabled: Boolean) {
            context.getSharedPreferences("brief", Context.MODE_PRIVATE).edit()
                .putBoolean("overlay", enabled).apply()
        }
    }

    private val windows = context.getSystemService(WindowManager::class.java)
    private val keyguard = context.getSystemService(KeyguardManager::class.java)
    private val power = context.getSystemService(PowerManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var pill: ImageView? = null
    private var wave: ValueAnimator? = null
    private var detail = false
    private var art: BriefArt? = null
    private val refresh = Runnable { update() }

    // Some launchers finish unlocking before ACTION_USER_PRESENT arrives.
    // Only check while the pill is attached and the display is awake.
    private val checkLock = object : Runnable {
        override fun run() {
            if (!power.isInteractive || !keyguard.isKeyguardLocked) {
                hide()
            } else if (pill != null) {
                handler.postDelayed(this, 250L)
            }
        }
    }
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF, Intent.ACTION_USER_PRESENT -> hide()
                Intent.ACTION_SCREEN_ON -> {
                    hide()
                    handler.postDelayed(refresh, 200)
                }
                else -> update()
            }
        }
    }

    fun start() {
        ContextCompat.registerReceiver(context, receiver, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }, ContextCompat.RECEIVER_NOT_EXPORTED)
        update()
    }

    fun stop() {
        context.unregisterReceiver(receiver)
        hide()
    }

    private fun hide() {
        handler.removeCallbacks(refresh)
        handler.removeCallbacks(checkLock)
        wave?.cancel()
        wave = null
        pill?.let { if (it.isAttachedToWindow) windows.removeViewImmediate(it) }
        pill = null
        detail = false
    }

    private fun update() {
        handler.removeCallbacks(refresh)
        if (!power.isInteractive || !keyguard.isKeyguardLocked || !Settings.canDrawOverlays(context)) {
            hide()
            return
        }
        val theme = BriefArt.current()
        if (theme != art) {
            art = theme
            detail = false
        }
        val view = pill ?: ImageView(context).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            setOnClickListener {
                hide()
                context.startActivity(Intent(context, NowBriefActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
            }
        }
        val animate = BriefWidget.animationsEnabled(context) && ValueAnimator.areAnimatorsEnabled()
        val options = SlideOptions.load(context)
        val gradient = options.gradientResource(theme, animate)
        val intro = animate && pill == null && LockSparkle.Overlay.claim(context)
        val layer = if (intro) theme.lockMotionLayer() else theme.settledLockLayer()
        wave?.cancel()
        wave = null
        if (gradient != 0) {
            val background = ClassicFlow(context.resources, theme).apply {
                alpha = options.opacity * 255 / 100
            }
            wave = ValueAnimator.ofInt(0, 10000).apply {
                duration = ClassicFlow.DURATION_MS.toLong()
                interpolator = LinearInterpolator()
                repeatCount = ValueAnimator.INFINITE
                addUpdateListener { background.level = it.animatedValue as Int }
            }
            val label = if (detail) Slide("Now Brief", "Get today’s highlight") else Slide(theme.title)
            val resources = context.resources
            val text = BitmapDrawable(resources, slideText(options, label, resources.displayMetrics.density))
            val icon = requireNotNull(context.getDrawable(layer))
            view.setImageDrawable(LayerDrawable(arrayOf(background, text, icon)))
        } else if (animate) {
            // Keep the text and background when swapping the badge.
            val greeting = context.getDrawable(theme.frame(detail, true)) as LayerDrawable
            val motion = context.getDrawable(layer) as LayerDrawable
            val badge = motion.getDrawable(1)
            greeting.setDrawable(1, badge)
            view.setImageDrawable(greeting)
            (badge as? Animatable)?.start()
        } else {
            view.setImageResource(theme.frame(detail, animate))
        }
        if (animate && pill == null) {
            view.alpha = 0f
            view.scaleX = 0.93f
            view.scaleY = 0.93f
            view.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(480L).start()
        }
        view.contentDescription = if (detail) "Now Brief. Get today’s highlight" else theme.title
        if (pill == null) {
            val density = context.resources.displayMetrics.density
            val bounds = windows.currentWindowMetrics.bounds
            val width = minOf(244f * density, bounds.width() * 0.76f)
            @Suppress("DEPRECATION")
            val params = WindowManager.LayoutParams(
                width.roundToInt(), (width * 0.28f).roundToInt(),
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                y = (bounds.height() * 0.14f).roundToInt()
                title = "NowBrief lock screen"
            }
            try {
                windows.addView(view, params)
                pill = view
                handler.postDelayed(checkLock, 250L)
            } catch (e: SecurityException) {
                Log.w("BriefOverlay", "Overlay permission denied", e)
                return
            } catch (e: WindowManager.BadTokenException) {
                Log.w("BriefOverlay", "Window unavailable", e)
                return
            }
        }
        wave?.start()
        detail = !detail
        handler.postDelayed(refresh, 30_000L)
    }
}
