package com.example.labflow

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ExperimentRevisionTest {
    @Test
    fun catalogProvidesThreeStudyQuestionsAndUsesActualRecordingsForExtraPractice() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preferenceName = "revision-readings-test-${UUID.randomUUID()}"
        val preferences = context.getSharedPreferences(preferenceName, Context.MODE_PRIVATE)
        val records = ExperimentRecordStore(preferences)
        try {
            val experiments = loadExperiments(context.assets)
            assertTrue(experiments.all { it.revision.questions.size == 3 && it.revision.summary.isNotEmpty() })
            val titration = experiments.first { it.id == "CHEM_06" }
            val pendulum = experiments.first { it.id == "PHYS_07" }
            val selection = listOf(titration, pendulum)
            val deck = revisionCards(selection, records)
            assertEquals(6, deck.size)
            assertEquals(listOf(titration.id, pendulum.id), deck.take(2).map { it.experiment.id })

            val table = titration.resultTables.single()
            records.saveResults(titration.id, table.id, listOf(mapOf("initial" to "0.5", "final" to "23.5")))
            val personalCard = revisionCards(selection, records).single { it.question.key.startsWith("readings/") }
            assertTrue(personalCard.question.question.contains("23.5 cm³"))
            assertTrue(personalCard.question.answer.contains("23 cm³"))
        } finally {
            context.deleteSharedPreferences(preferenceName)
        }
    }

    @Test
    fun eachReviewScheduleSurvivesReopeningTheStore() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preferenceName = "revision-progress-test-${UUID.randomUUID()}"
        val preferences = context.getSharedPreferences(preferenceName, Context.MODE_PRIVATE)
        try {
            val cardId = "BIO_18/method"
            val schedule = ReviewSchedule(123_456L, ReviewPhase.REVIEW, intervalDays = 4)
            RevisionProgressStore(preferences).save(cardId, schedule)
            val restored = RevisionProgressStore(preferences).schedules(listOf(cardId, "BIO_18/outcome"))
            assertEquals(mapOf(cardId to schedule), restored)
        } finally {
            context.deleteSharedPreferences(preferenceName)
        }
    }
}
