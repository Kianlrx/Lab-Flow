package com.example.labflow

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RevisionScheduleTest {
    private val now = 1_000_000L

    @Test
    fun newCardsRepeatBeforeGraduating() {
        val again = planReview(null, ReviewRating.AGAIN, now)
        assertEquals("1 min", again.intervalLabel)
        assertEquals(now + 60_000L, again.schedule.dueAt)
        val good = planReview(again.schedule, ReviewRating.GOOD, again.schedule.dueAt)
        assertEquals(ReviewPhase.FINAL_LEARNING_STEP, good.schedule.phase)
        assertEquals("10 min", good.intervalLabel)
        val graduated = planReview(good.schedule, ReviewRating.GOOD, good.schedule.dueAt)
        assertEquals(ReviewPhase.REVIEW, graduated.schedule.phase)
        assertEquals("1 day", graduated.intervalLabel)
        assertEquals("4 days", planReview(null, ReviewRating.EASY, now).intervalLabel)
    }

    @Test
    fun reviewsSpaceOutByRecallAndMissesReturnToRelearning() {
        val current = ReviewSchedule(now, ReviewPhase.REVIEW, intervalDays = 12)
        val plans = ReviewRating.entries.map { planReview(current, it, now) }
        assertTrue(plans.zipWithNext().all { (first, second) -> first.delayMinutes < second.delayMinutes })
        val missed = plans.first().schedule
        assertEquals(ReviewPhase.RELEARNING, missed.phase)
        assertEquals("10 min", plans.first().intervalLabel)
        assertEquals(6, planReview(missed, ReviewRating.GOOD, missed.dueAt).schedule.intervalDays)
        assertEquals(
            365,
            planReview(current.copy(intervalDays = 365), ReviewRating.EASY, now).schedule.intervalDays
        )
    }

    @Test
    fun batchesPrioritizeDueLearningThenDueReviewAndExcludeFutureCards() {
        val ids = listOf("new-1", "future", "older", "new-2", "retry", "new-3", "new-4")
        val schedules = mapOf(
            "older" to ReviewSchedule(now - 100, ReviewPhase.REVIEW, intervalDays = 3),
            "retry" to ReviewSchedule(now, ReviewPhase.RELEARNING, intervalDays = 1),
            "future" to ReviewSchedule(now + 1, ReviewPhase.REVIEW, intervalDays = 3)
        )
        assertEquals(listOf("retry", "older", "new-1", "new-2", "new-3"), reviewBatch(ids, schedules, now))
        assertEquals(listOf("retry", "older", "future", "new-1", "new-2"), reviewBatch(ids, schedules, now + 1))
    }
}
