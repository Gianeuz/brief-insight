package com.kakao.taxi

import com.kakao.taxi.data.model.ForecastHour
import com.kakao.taxi.data.model.WeatherData
import com.kakao.taxi.service.BriefArt
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZonedDateTime

class BriefControlsTest {
    @Test fun customScheduleSwitchesAtTheMinuteAndWrapsAtMidnight() {
        val schedule = BriefSchedule.parse("390,735,1065,1380")
        assertEquals(BriefArt.NIGHT, schedule.at(389))
        assertEquals(BriefArt.MORNING, schedule.at(390))
        assertEquals(BriefArt.AFTERNOON, schedule.at(735))
        assertEquals(BriefArt.EVENING, schedule.at(1065))
        assertEquals(BriefArt.NIGHT, schedule.at(1380))
        val now = ZonedDateTime.parse("2027-01-01T23:00+08:00[Asia/Manila]")
        assertEquals(now.plusHours(7).plusMinutes(30).toInstant().toEpochMilli(), schedule.next(now))
    }

    @Test fun invalidTimesCannotOverlap() {
        assertNull(BriefSchedule().update(1,240))
        assertNull(BriefSchedule().update(3,1440))
        for (bad in listOf(null,"bad","1,2,3","20,15,45,78","-1,10,20,30")) {
            assertEquals(BriefSchedule(),BriefSchedule.parse(bad))
        }
    }

    @Test fun sleepTimingKeepsTheMiddayBoundary() {
        assertEquals(listOf(405,720,1080,1380),BriefSchedule().fromSleep(405,1380).starts)
        assertEquals(BriefSchedule(),BriefSchedule().fromSleep(800,200))
        val custom = BriefSchedule(listOf(360,720,1110,1320))
        assertEquals(custom, custom.fromSleep(-1,-1))
    }

    @Test fun prioritiesPreservePinsAndManualOrder() {
        val layout = FeedLayout.defaults(Edition.Midday).togglePin(FeedCard.News).toggleVisibility(FeedCard.Rain)
        val normal = layout.visibleFor(Edition.Midday)
        assertEquals(normal,layout.prioritized(Edition.Midday,emptySet(),false))
        val ordered = layout.prioritized(Edition.Midday,setOf(FeedCard.Rain,FeedCard.Battery),true)
        assertEquals(listOf(FeedCard.News,FeedCard.Battery),ordered.take(2))
        assertFalse(FeedCard.Rain in ordered)
        assertTrue(ordered.indexOf(FeedCard.Weather) < ordered.indexOf(FeedCard.Calendar))
    }

    @Test fun weatherWindowExcludesOldRainAndDistantStorms() {
        val now = 100000000L
        fun hour(delta: Long) = ForecastHour("3 pm",25,95,true,now+delta)
        val weather = WeatherData(forecast=listOf(hour(-3600000),hour(7200000)))
        assertNull(weather.nextRain(now))
        assertEquals(hour(1800000),weather.copy(forecast=listOf(hour(1800000))).nextRain(now))
    }

    @Test fun cloudBudgetIncludesFailedRequestsAndRespectsOffline() {
        assertTrue(allowGeminiRequest(false,0,500))
        assertTrue(allowGeminiRequest(false,10,9))
        assertFalse(allowGeminiRequest(false,10,10))
        assertFalse(allowGeminiRequest(true,0,0))
    }

    @Test fun schoolCardsRecognizeCourseCodesAndKeepRoomInformation() {
        fun event(title: String) = TodayEvent(1,title,100,200,"1 pm","Room A")
        assertEquals(listOf("1 pm · COSC 75 (LAB) · Room A"),
            classSchedule(listOf(event("COSC 75 (LAB)"),event("Lunch"),event("Example"))))
    }

    @Test fun comparisonsAndRecapsSkipMissingReadings() {
        assertNull(changeLine("Sleep",null,450))
        val day = LocalDate.of(2027,1,2)
        val recap = recapLines(listOf(DailyRecord(day,"",400,2),DailyRecord(day.minusDays(1),"",null,3)))
        assertTrue(recap.first().contains("400 steps"))
        assertEquals("5 tasks completed",recap.last())
    }
}
