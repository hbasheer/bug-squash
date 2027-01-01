package com.bugsquash

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewScheduleTest {
    @Test
    fun reviewComesDueAfterTheInterval() {
        val schedule = ReviewSchedule(enabled = true)
        assertFalse(schedule.isDue(REVIEW_INTERVAL_SECONDS - 0.1f))
        assertTrue(schedule.isDue(REVIEW_INTERVAL_SECONDS.toFloat()))
        assertEquals(5f, schedule.secondsLeft(REVIEW_INTERVAL_SECONDS - 5f)!!, 0.001f)
    }

    @Test
    fun restartWaitsAFullIntervalFromWhenTheReviewClosed() {
        val schedule = ReviewSchedule(enabled = true)
        schedule.restart(30f)
        assertFalse(schedule.isDue(30f + REVIEW_INTERVAL_SECONDS - 0.1f))
        assertTrue(schedule.isDue(30f + REVIEW_INTERVAL_SECONDS))
    }

    @Test
    fun disabledScheduleNeverAsksAndHasNoCountdown() {
        val schedule = ReviewSchedule(enabled = false)
        listOf(0f, REVIEW_INTERVAL_SECONDS.toFloat(), 600f).forEach { assertFalse(schedule.isDue(it)) }
        assertNull(schedule.secondsLeft(REVIEW_INTERVAL_SECONDS.toFloat()))
    }
}
