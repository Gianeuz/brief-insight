package com.kakao.taxi

import android.app.usage.UsageEvents.Event
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class InsightOptionsTest {
    private val now = LocalDate.of(2026, 12, 30)
    private val task = ChecklistItem("Confidential | text", now, 0, 1)

    @Test fun taskTitlesStayOutOfPromptAndCountsDoNotOverlap() {
        val items = listOf(task, task.copy(date = now.minusDays(1)), task.copy(progress = 1))
        val counts = checklistFacts(Insight.Tasks, items, now)
        assertEquals(mapOf("pendingTasks" to 1, "completedTasks" to 1, "overdueTasks" to 1), counts)
        assertFalse(InsightSnapshot(emptyMap(), counts).prompt(AiOptions()).contains(task.title))
        assertEquals(task, ChecklistItem.decode(task.encode()))
        assertNull(ChecklistItem.decode("corrupt"))
    }

    @Test fun dailyGoalsResetWithoutLosingTarget() {
        val goal = task.copy(progress = 2, target = 3)
        assertEquals(goal, goal.today(now))
        assertEquals(goal.copy(progress = 0, date = now.plusDays(1)), goal.today(now.plusDays(1)))
        assertTrue(checklistFacts(Insight.Goals, emptyList(), now).isEmpty())
        assertTrue(checklistFacts(Insight.Profile, listOf(goal), now).isEmpty())
    }

    @Test fun screenIntervalsIncludeOpenSessionAndIgnoreDuplicateEvents() {
        val day = ScreenDay(0, true)
        day.record(30_000, Event.SCREEN_INTERACTIVE)
        day.record(60_000, Event.SCREEN_NON_INTERACTIVE)
        day.record(90_000, Event.SCREEN_NON_INTERACTIVE)
        day.record(120_000, Event.SCREEN_INTERACTIVE)
        day.record(125_000, Event.KEYGUARD_HIDDEN)
        assertEquals(3L, day.minutes(240_000))
        assertEquals(1, day.unlocks)
        day.record(240_000, Event.DEVICE_SHUTDOWN)
        assertFalse(day.on)
        assertEquals(3L, day.minutes(360_000))
    }

    @Test fun guidanceOnlyAffectsPersonalPromptWhenSelected() {
        val snapshot = InsightSnapshot(emptyMap(), mapOf("sleepMinutes" to 400))
        val defaults = AiOptions()
        assertTrue(defaults.sharing.extra.isEmpty())
        for (option in Guidance.entries) {
            assertFalse(snapshot.prompt(defaults).contains(option.instruction))
            val selected = defaults.copy(guidance = setOf(option))
            assertTrue(snapshot.prompt(selected).contains(option.instruction))
            assertFalse(selected.style.instruction.contains(option.instruction))
        }
    }
}
