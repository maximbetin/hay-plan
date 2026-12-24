package com.mbk.hayplan.domain

import org.junit.Assert.*
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class NowAdviceTest {
    private val date = LocalDate.of(2026, 12, 24)
    private val sunset = date.atTime(18, 13)

    private fun evaluation(score: Int) = ConditionsScore(score, emptyList(), emptyList(), 100)
    private fun outlook(vararg scores: Pair<Int, Int?>) = ActivityOutlook(ActivityType.HIKING, null, null,
        hourly = scores.map { (hour, score) -> HourlyAssessment(date.atTime(hour, 0), score?.let(::evaluation)) },
        sunset = sunset)
    private fun at(hour: Int, minute: Int): LocalDateTime = date.atTime(hour, minute)

    @Test fun `a good hour is worth going out for and reports the light left`() {
        val advice = nowAdvice(outlook(13 to 82, 14 to 85, 15 to 70), at(13, 23))!!
        assertTrue(advice.worthIt)
        assertNull(advice.changesAt)
        assertEquals(Duration.ofMinutes(290), advice.lightLeft)
    }

    @Test fun `it says when a good afternoon ends or a bad one improves`() {
        val worsens = nowAdvice(outlook(13 to 82, 14 to 45, 15 to 30, 16 to 80), at(13, 0))!!
        assertTrue(worsens.worthIt)
        assertEquals(at(15, 0), worsens.changesAt)
        val improves = nowAdvice(outlook(13 to 10, 14 to 25, 15 to 60), at(13, 0))!!
        assertFalse(improves.worthIt)
        assertEquals(at(15, 0), improves.changesAt)
    }

    @Test fun `waiting never points later than the recommended hours`() {
        val afternoon = outlook(13 to 30, 14 to 30, 15 to 38, 16 to 59, 17 to 59)
            .copy(bestWindow = BestWindow(LocalTime.of(15, 0), LocalTime.of(18, 0), Rating.GOOD, 52, emptyList()))
        assertEquals(at(15, 0), nowAdvice(afternoon, at(13, 23))!!.changesAt)
        // Once inside that window, what is left to wait for is the first good hour.
        assertEquals(at(16, 0), nowAdvice(afternoon.copy(hourly = afternoon.hourly.drop(2)), at(15, 5))!!.changesAt)
    }

    @Test fun `an unrated hour never hides behind a later one`() {
        assertNull(nowAdvice(outlook(13 to 82, 14 to null, 15 to 10), at(13, 0))!!.changesAt)
        assertNull(nowAdvice(outlook(13 to null, 14 to 80), at(13, 0)))
    }

    @Test fun `there is no advice before the day starts or once it is over`() {
        assertNull(nowAdvice(outlook(9 to 80, 10 to 80), at(6, 0)))
        assertNotNull(nowAdvice(outlook(9 to 80, 10 to 80), at(8, 45)))
        assertNull(nowAdvice(outlook(), at(19, 0)))
    }
}
