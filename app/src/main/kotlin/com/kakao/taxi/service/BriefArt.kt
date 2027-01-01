// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi.service

import androidx.annotation.ColorInt
import androidx.annotation.DrawableRes
import com.kakao.taxi.R
import java.time.LocalTime

/** Each label is a vector outline, aligned with the icon in the same viewport. */
internal enum class BriefArt(
    val title: String,
    @get:DrawableRes val greeting: Int,
    @get:DrawableRes val highlight: Int,
    @get:DrawableRes val animatedGreeting: Int,
    @get:DrawableRes val animatedHighlight: Int,
    @get:DrawableRes val badge: Int,
    @get:ColorInt val color: Int
) {
    MORNING("Morning brief", R.drawable.brief_morning_greeting, R.drawable.brief_morning_highlight,
        R.drawable.brief_morning_greeting_animated, R.drawable.brief_morning_highlight_animated,
        R.drawable.brief_badge_morning, 0xFF51ABDF.toInt()),
    AFTERNOON("Midday brief", R.drawable.brief_afternoon_greeting, R.drawable.brief_afternoon_highlight,
        R.drawable.brief_afternoon_greeting_animated, R.drawable.brief_afternoon_highlight_animated,
        R.drawable.brief_badge_afternoon, 0xFF6CB87D.toInt()),
    EVENING("Evening brief", R.drawable.brief_evening_greeting, R.drawable.brief_evening_highlight,
        R.drawable.brief_evening_greeting_animated, R.drawable.brief_evening_highlight_animated,
        R.drawable.brief_badge_evening, 0xFF887EDC.toInt()),
    NIGHT("Late night recap", R.drawable.brief_night_greeting, R.drawable.brief_night_highlight,
        R.drawable.brief_night_greeting_animated, R.drawable.brief_night_highlight_animated,
        R.drawable.brief_badge_night, 0xFF375CBE.toInt());

    @DrawableRes
    fun frame(detail: Boolean, animate: Boolean): Int = when {
        animate && detail -> animatedHighlight
        animate -> animatedGreeting
        detail -> highlight
        else -> greeting
    }

    val scheduleLabel: String
        get() {
            val times = com.kakao.taxi.BriefControls.schedule.starts
            fun label(minutes: Int): String {
                val pattern = if (minutes % 60 == 0) "h a" else "h:mm a"
                return LocalTime.ofSecondOfDay(minutes * 60L).format(java.time.format.DateTimeFormatter.ofPattern(pattern,java.util.Locale.US))
            }
            return "$title · ${label(times[ordinal])} – ${label(times[(ordinal + 1) % 4])}"
        }

    companion object {
        const val NIGHT_START = 22
        private val nightStartLabel = "${NIGHT_START - 12} PM"

        fun current() = com.kakao.taxi.BriefControls.schedule.at(LocalTime.now().toSecondOfDay() / 60)

        fun atHour(hour: Int) = when (hour) {
            in 4..11 -> MORNING
            in 12..16 -> AFTERNOON
            in 17 until NIGHT_START -> EVENING
            else -> NIGHT
        }
    }
}
