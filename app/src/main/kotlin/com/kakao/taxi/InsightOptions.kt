package com.kakao.taxi

import android.content.SharedPreferences
import java.time.LocalDate

internal enum class Insight(val title: String, val detail: String) {
    Sleep("Sleep", "Longest overnight session, sleep minutes, bedtime and wake time."),
    Health("Health", "Today’s recorded resting and average heart rates. No raw samples."),
    Trends("Daily trends", "Today’s steps and average steps across recorded days in the previous six days."),
    Screen("Screen time", "Screen-on minutes, unlocks and recent daily average. No app names."),
    Alarm("Alarms", "Next alarm time and minutes remaining. No labels."),
    Media("Media", "Playback status and minutes observed today while the brief is open."),
    Notifications("Notifications", "Count of active, dismissible notifications. Android can’t confirm unread status."),
    Tasks("Tasks & reminders", "Pending, overdue and completed counts from your list. Titles stay private."),
    Goals("Personal goals", "Your daily goals, habits, targets and progress."),
    Commute("Commute", "Your usual departure schedule and estimated travel minutes."),
    Profile("About me", "Your saved profile and custom instructions. Your greeting name stays local.");

    val key get() = "ai$name"
}

internal enum class Guidance(val label: String, val instruction: String) {
    Proactive("Give proactive suggestions", "Suggest a concrete next action when useful."),
    Changes("Highlight unusual changes", "Mention clear deviations only with a comparable baseline."),
    Celebrate("Celebrate achievements", "Acknowledge completed tasks or goals reached."),
    Compare("Include daily comparisons", "Compare days when available, distinguishing partial from full days."),
    Variety("Avoid repetitive advice", "Use distinct suggestions across cards and vary the focus by edition.")
}

internal enum class Detail(val owner: Insight, val label: String, val limit: Int = 80) {
    occupation(Insight.Profile, "Occupation"),
    wakeTime(Insight.Profile, "Usual wake time"),
    bedtime(Insight.Profile, "Usual bedtime"),
    workDays(Insight.Profile, "Working days"),
    workHours(Insight.Profile, "Working hours"),
    interests(Insight.Profile, "Interests", 200),
    customInstructions(Insight.Profile, "Custom instructions", 400),
    departure(Insight.Commute, "Departure days and time"),
    travelMinutes(Insight.Commute, "Estimated travel minutes", 4)
}

internal data class ChecklistItem(val title: String, val date: LocalDate, val progress: Int, val target: Int) {
    fun today(day: LocalDate) = if (date == day) this else copy(date = day, progress = 0)
    fun encode() = "$date|$progress|$target|$title"

    companion object {
        fun decode(line: String) = runCatching {
            val parts = line.split('|', limit = 4)
            ChecklistItem(parts[3], LocalDate.parse(parts[0]), parts[1].toInt(), parts[2].toInt())
        }.getOrNull()
    }
}

internal fun SharedPreferences.items(source: Insight) =
    getString("list.$source", null).orEmpty().lines().mapNotNull(ChecklistItem::decode)

internal fun checklistFacts(source: Insight, items: List<ChecklistItem>, day: LocalDate): Map<String, Any> {
    if (items.isEmpty()) return emptyMap()
    return when (source) {
        Insight.Tasks -> mapOf(
            "pendingTasks" to items.count { it.progress == 0 && it.date >= day },
            "overdueTasks" to items.count { it.progress == 0 && it.date < day },
            "completedTasks" to items.count { it.progress > 0 }
        )
        Insight.Goals -> mapOf("dailyGoals" to items.map {
            mapOf("goal" to it.title, "progress" to it.today(day).progress, "target" to it.target)
        })
        else -> emptyMap()
    }
}
