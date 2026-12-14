package com.example.labflow

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ExperimentResultCardsTest {
    @Test
    fun osmosisUsesPreviouslySavedMeasurementsAndKeepsManualEntries() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preferenceName = "result-cards-test-${UUID.randomUUID()}"
        val records = ExperimentRecordStore(
            context.getSharedPreferences(preferenceName, Context.MODE_PRIVATE)
        )
        try {
            val experiment = loadExperiments(context.assets).first { it.id == "BIO_18" }
            val table = experiment.resultTables.single()
            val calculation = requireNotNull(table.columns.single { it.key == "deltaM" }.calculation)
            val first = mapOf("bag" to "Tube A (Sucrose)", "m1" to "10,25 g", "m2" to "9.75")
            val second = mapOf("bag" to "Tube B (Water Control)", "m1" to "10", "m2" to "10", "deltaM" to "0.5")
            records.saveResults(experiment.id, table.id, listOf(first, second, emptyMap()))

            val saved = records.results(experiment.id, table)
            assertEquals("bag", table.titleColumn?.key)
            assertEquals(listOf(first, second, emptyMap()), saved)
            assertEquals("-0.5", calculation.evaluate(saved[0], table.columns))
            assertEquals("0", calculation.evaluate(saved[1], table.columns))
            assertNull(calculation.evaluate(saved[2], table.columns))
        } finally {
            context.deleteSharedPreferences(preferenceName)
        }
    }

    @Test
    fun physicsSharesSetupAcrossTrialsAndUpdatesDependentResults() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preferenceName = "physics-results-test-${UUID.randomUUID()}"
        val preferences = context.getSharedPreferences(preferenceName, Context.MODE_PRIVATE)
        val records = ExperimentRecordStore(preferences)
        try {
            val table = loadExperiments(context.assets).first { it.id == "PHYS_02" }.resultTables.single()
            assertEquals(listOf("l", "s"), table.setupColumns.map(ResultColumn::key))
            val trial = mapOf("t1" to "2e-2 s", "t2" to "0,01")
            assertNull(table.calculatedValues(trial, emptyMap())["a"])

            records.saveSetup("PHYS_02", table.id, mapOf("l" to "0.02", "s" to "0.50"))
            records.saveResults("PHYS_02", table.id, listOf(trial, trial + ("u" to "1.5")))
            val reopened = ExperimentRecordStore(preferences)
            val setup = reopened.setup("PHYS_02", table.id)
            val rows = reopened.results("PHYS_02", table)
            val first = table.calculatedValues(rows[0], setup)
            assertEquals("1", first["u"])
            assertEquals("2", first["v"])
            assertEquals("3", first["a"])
            assertEquals("1.75", table.calculatedValues(rows[1], setup)["a"])
            assertNull(table.calculatedValues(trial + ("t2" to "0"), setup)["a"])
            assertEquals("1.5", table.calculatedValues(trial, setup + ("s" to "1"))["a"])
        } finally {
            context.deleteSharedPreferences(preferenceName)
        }
    }

    @Test
    fun savedWorkDistinguishesUserEntriesFromStarterRows() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preferenceName = "saved-work-test-${UUID.randomUUID()}"
        val preferences = context.getSharedPreferences(preferenceName, Context.MODE_PRIVATE)
        val records = ExperimentRecordStore(preferences)
        try {
            val catalog = loadExperiments(context.assets).associateBy(Experiment::id)
            val osmosis = catalog.getValue("BIO_18")
            val table = osmosis.resultTables.single()
            assertNull(records.savedWork(osmosis))
            records.saveResults(osmosis.id, table.id, table.defaultRows)
            assertNull(records.savedWork(osmosis))

            records.saveCheckedApparatus(osmosis.id, setOf(osmosis.apparatus.first().name))
            assertEquals(SavedExperimentWork.Apparatus, records.savedWork(osmosis))

            val editedRows = table.defaultRows.toMutableList()
            editedRows[0] = editedRows[0] + ("m1" to "12.5")
            records.saveResults(osmosis.id, table.id, editedRows)
            assertEquals(SavedExperimentWork.Results, ExperimentRecordStore(preferences).savedWork(osmosis))

            records.saveResults(osmosis.id, table.id, table.defaultRows)
            records.saveCheckedApparatus(osmosis.id, emptySet())
            assertNull(records.savedWork(osmosis))

            val acceleration = catalog.getValue("PHYS_02")
            val setupTable = acceleration.resultTables.single()
            records.saveSetup(acceleration.id, setupTable.id, mapOf("l" to "0.02"))
            assertEquals(SavedExperimentWork.Results, records.savedWork(acceleration))
        } finally {
            context.deleteSharedPreferences(preferenceName)
        }
    }

    @Test
    fun chemistryKeepsBuretteReadingsAndMixedUnitMeasurementsDistinct() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val catalog = loadExperiments(context.assets).associateBy(Experiment::id)
        val titration = catalog.getValue("CHEM_06").resultTables.single()
        assertEquals("Initial burette reading", titration.columns.first { it.key == "initial" }.label)
        val readings = mapOf("initial" to "1,50 cm³", "final" to "14.00")
        assertEquals("12.5", titration.calculatedValues(readings, emptyMap())["titre"])

        val molecularMass = catalog.getValue("CHEM_04").resultTables.single()
        val temperatureIndex = molecularMass.defaultRows.indexOfFirst { it["parameter"] == "Temperature T (K)" }
        assertEquals("K", molecularMass.rowMeasurements[temperatureIndex]?.column?.unit)
        assertEquals("g", molecularMass.rowMeasurements.first()?.column?.unit)
        val flameTest = catalog.getValue("CHEM_01").resultTables.single()
        assertEquals(false, flameTest.columns.first { it.key == "observedColour" }.numeric)
    }
}
