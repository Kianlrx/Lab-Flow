package com.example.labflow

import kotlin.math.roundToInt

internal const val REVIEW_BATCH_SIZE = 5

internal enum class ReviewRating(val label: String) {
    AGAIN("Again"), HARD("Hard"), GOOD("Good"), EASY("Easy")
}

internal enum class ReviewPhase {
    LEARNING, FINAL_LEARNING_STEP, REVIEW, RELEARNING
}

internal data class ReviewSchedule(
    val dueAt: Long,
    val phase: ReviewPhase,
    val intervalDays: Int = 0
)

internal data class ReviewPlan(val schedule: ReviewSchedule, val delayMinutes: Int) {
    val intervalLabel: String
        get() = if (delayMinutes < MINUTES_PER_DAY) {
            "$delayMinutes min"
        } else {
            val days = delayMinutes / MINUTES_PER_DAY
            if (days == 1) "1 day" else "$days days"
        }
}

internal fun planReview(current: ReviewSchedule?, rating: ReviewRating, now: Long): ReviewPlan {
    fun later(minutes: Int, phase: ReviewPhase, intervalDays: Int = 0): ReviewPlan =
        ReviewPlan(ReviewSchedule(now + minutes * 60_000L, phase, intervalDays), minutes)

    fun graduate(days: Int): ReviewPlan {
        val interval = days.coerceIn(1, MAX_INTERVAL_DAYS)
        return later(interval * MINUTES_PER_DAY, ReviewPhase.REVIEW, interval)
    }

    return when (current?.phase) {
        ReviewPhase.REVIEW -> {
            val days = current.intervalDays.coerceIn(1, MAX_INTERVAL_DAYS)
            val hard = maxOf(days + 1, (days * 1.25).roundToInt())
            val good = maxOf(hard + 1, days * 2)
            when (rating) {
                ReviewRating.AGAIN -> later(10, ReviewPhase.RELEARNING, maxOf(1, days / 2))
                ReviewRating.HARD -> graduate(hard)
                ReviewRating.GOOD -> graduate(good)
                ReviewRating.EASY -> graduate(maxOf(good + 1, days * 3))
            }
        }
        ReviewPhase.RELEARNING -> {
            val days = current.intervalDays.coerceIn(1, MAX_INTERVAL_DAYS)
            when (rating) {
                ReviewRating.AGAIN -> later(10, ReviewPhase.RELEARNING, days)
                ReviewRating.HARD -> later(15, ReviewPhase.RELEARNING, days)
                ReviewRating.GOOD -> graduate(days)
                ReviewRating.EASY -> graduate(maxOf(4, days + 1))
            }
        }
        ReviewPhase.FINAL_LEARNING_STEP -> when (rating) {
            ReviewRating.AGAIN -> later(1, ReviewPhase.LEARNING)
            ReviewRating.HARD -> later(10, ReviewPhase.FINAL_LEARNING_STEP)
            ReviewRating.GOOD -> graduate(1)
            ReviewRating.EASY -> graduate(4)
        }
        ReviewPhase.LEARNING, null -> when (rating) {
            ReviewRating.AGAIN -> later(1, ReviewPhase.LEARNING)
            ReviewRating.HARD -> later(6, ReviewPhase.LEARNING)
            ReviewRating.GOOD -> later(10, ReviewPhase.FINAL_LEARNING_STEP)
            ReviewRating.EASY -> graduate(4)
        }
    }
}

internal fun reviewBatch(
    cardIds: List<String>,
    schedules: Map<String, ReviewSchedule>,
    now: Long
): List<String> = cardIds
    .filter { id -> schedules[id]?.dueAt?.let { it <= now } ?: true }
    .sortedWith(
        compareBy<String> { id ->
            when (schedules[id]?.phase) {
                ReviewPhase.LEARNING, ReviewPhase.FINAL_LEARNING_STEP, ReviewPhase.RELEARNING -> 0
                ReviewPhase.REVIEW -> 1
                null -> 2
            }
        }.thenBy { id -> schedules[id]?.dueAt ?: Long.MAX_VALUE }
    )
    .take(REVIEW_BATCH_SIZE)

private const val MINUTES_PER_DAY = 24 * 60
private const val MAX_INTERVAL_DAYS = 365
