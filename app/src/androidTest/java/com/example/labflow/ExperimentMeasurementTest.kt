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
class ExperimentMeasurementTest {
    @Test
    fun stopwatchAveragesRepeatedTimingsInTheSelectedTrialAcrossReopening() = withRecords { catalog, records ->
        val experiment = catalog.getValue("PHYS_07")
        val tool = experiment.protocol.flatMap(ProtocolStep::tools).single()
        val table = experiment.resultTables.single()
        val worksheet = ExperimentWorksheet(experiment, records)
        worksheet.setCell(table, 1, "l", "0.91")

        assertEquals(1, worksheet.capture(tool, 1, 21.0).sampleCount)
        assertEquals("", records.results(experiment.id, table)[1]["t20"])

        val reopened = ExperimentWorksheet(experiment, records)
        assertEquals(1, reopened.initialRow(tool))
        assertEquals(ProtocolReading("22"), reopened.capture(tool, 1, 23.0))
        val rows = records.results(experiment.id, table)
        assertEquals("", rows[0]["t20"])
        assertEquals("22", rows[1]["t20"])
        assertEquals("0.91", rows[1]["l"])
        assertEquals("1.1", table.calculatedValues(rows[1], emptyMap())["T"])
    }

    @Test
    fun readingsRouteToTheirFixedSiteOrAlternativeTable() = withRecords { catalog, records ->
        val fieldwork = catalog.getValue("BIO_07")
        val light = fieldwork.protocol.flatMap(ProtocolStep::tools).filter { it.kind == MeasurementKind.Light }
        val worksheet = ExperimentWorksheet(fieldwork, records)
        light.forEachIndexed { index, tool -> worksheet.capture(tool, 0, 100.0 + index) }
        val lightRow = records.results(fieldwork.id, fieldwork.resultTables.single()).single {
            it["factor"] == "Light Intensity (lux)"
        }
        assertEquals("100", lightRow["site1"])
        assertEquals("101", lightRow["site2"])

        val kinetics = catalog.getValue("CHEM_15")
        val kineticsSheet = ExperimentWorksheet(kinetics, records)
        val temperatureTimer = kinetics.protocol.flatMap(ProtocolStep::tools).single {
            it.target?.tableId == "temperature"
        }
        kineticsSheet.capture(temperatureTimer, 2, 4.0)
        val temperatureTable = requireNotNull(kineticsSheet.table(temperatureTimer))
        assertEquals("4", records.results(kinetics.id, temperatureTable)[2]["time"])
        assertEquals("", records.results(kinetics.id, kinetics.resultTables.first())[2]["time"])
    }

    @Test
    fun countdownsAndRelativeAcousticPeaksDoNotOverwriteScientificReadings() = withRecords { catalog, records ->
        val calorimetry = catalog.getValue("PHYS_20")
        val countdown = calorimetry.protocol.flatMap(ProtocolStep::tools).single()
        val countdownSheet = ExperimentWorksheet(calorimetry, records)
        assertEquals(180, countdown.durationSeconds)
        assertNull(countdown.target)
        countdownSheet.capture(countdown, 0, 180.0)
        assertEquals("180", countdownSheet.reading(countdown, 0)?.latest)
        assertEquals(SavedExperimentWork.Results, records.savedWork(calorimetry))

        val resonance = catalog.getValue("PHYS_12")
        val acoustic = resonance.protocol.flatMap(ProtocolStep::tools).single()
        val acousticSheet = ExperimentWorksheet(resonance, records)
        acousticSheet.capture(acoustic, 2, -15.75)
        assertEquals("-15.75", acousticSheet.reading(acoustic, 2)?.latest)
        assertEquals("", records.results(resonance.id, resonance.resultTables.single())[2]["l1"])
    }

    private fun withRecords(test: (Map<String, Experiment>, ExperimentRecordStore) -> Unit) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "protocol-test-${UUID.randomUUID()}"
        val records = ExperimentRecordStore(context.getSharedPreferences(name, Context.MODE_PRIVATE))
        try {
            test(loadExperiments(context.assets).associateBy(Experiment::id), records)
        } finally {
            context.deleteSharedPreferences(name)
        }
    }
}
