package com.example.labflow

import androidx.compose.runtime.mutableStateMapOf
import org.json.JSONObject
import java.math.RoundingMode

internal data class ProtocolStep(
    val number: Int,
    val instruction: String,
    val tools: List<ProtocolTool>
)

internal enum class MeasurementKind(val action: String, val defaultUnit: String) {
    Stopwatch("Stopwatch", "s"),
    Countdown("Countdown", "s"),
    Light("Light sensor", "lux"),
    Acoustic("Acoustic peak", "dBFS")
}

internal data class ProtocolTarget(val tableId: String, val columnKey: String?, val fixedRow: Int?)

internal data class ProtocolTool(
    val id: String,
    val kind: MeasurementKind,
    val title: String,
    val unit: String = kind.defaultUnit,
    val durationSeconds: Int? = null,
    val intervalSeconds: Int? = null,
    val minimumSamples: Int = 1,
    val target: ProtocolTarget? = null
) {
    fun readingKey(row: Int): String = if (target == null) id else "$id/${target.fixedRow ?: row}"
}

internal data class ProtocolReading(
    val latest: String,
    val sampleCount: Int = 0,
    val sampleSum: Double = 0.0
)

internal fun JSONObject.protocolSteps(tables: List<ExperimentResultTable>): List<ProtocolStep> =
    objects("steps").map { step ->
        val number = step.getInt("stepNumber")
        val fields = step.objects("inputFields")
        val tools = step.objects("controls").mapIndexedNotNull { index, control ->
            val kind = when (control.getString("type")) {
                "STOPWATCH" -> MeasurementKind.Stopwatch
                "COUNTDOWN" -> MeasurementKind.Countdown
                "AMBIENT_LIGHT_SENSOR" -> MeasurementKind.Light
                "ACOUSTIC_PEAK" -> MeasurementKind.Acoustic
                else -> return@mapIndexedNotNull null
            }
            val field = fields.firstOrNull { it.optString("symbol") == control.optString("field") }
            val duration = control.optInt("durationSeconds").takeIf { it > 0 }
            if (kind == MeasurementKind.Countdown && duration == null) return@mapIndexedNotNull null

            val target = field?.optJSONObject("destination")?.trialTarget(tables)
                ?: if (kind == MeasurementKind.Acoustic) {
                    // The microphone measures signal level. Keep it alongside the selected trial.
                    fields.firstNotNullOfOrNull {
                        it.optJSONObject("destination")?.trialTarget(tables)
                    }?.copy(columnKey = null)
                } else {
                    null
                }
            val samples = control.optJSONObject("capture")?.takeIf { it.optString("aggregate") == "MEAN" }
                ?.optInt("minimumSamples", 1)?.coerceAtLeast(1) ?: 1
            ProtocolTool(
                id = "$number/$index",
                kind = kind,
                title = control.optString("label").ifBlank { field?.optString("label").orEmpty() }
                    .ifBlank { kind.action },
                unit = field?.optString("unit").orEmpty().ifBlank { kind.defaultUnit },
                durationSeconds = duration,
                intervalSeconds = control.optInt("intervalSeconds").takeIf { it > 0 },
                minimumSamples = samples,
                target = target
            )
        }
        ProtocolStep(number, step.getString("instruction"), tools)
    }

private fun JSONObject.trialTarget(tables: List<ExperimentResultTable>): ProtocolTarget? {
    if (optString("scope") != "TRIAL_TABLE") return null
    val table = tables.firstOrNull { it.id == optString("tableKey", "default") } ?: return null
    val column = optString("columnKey")
    if (table.columns.none { it.key == column && it.calculation == null }) return null
    val row = optJSONObject("row") ?: return null
    return when (row.optString("mode")) {
        "ACTIVE" -> ProtocolTarget(table.id, column, null)
        "FIXED" -> {
            val match = row.optJSONObject("match")?.takeIf { it.length() > 0 } ?: return null
            val index = table.defaultRows.indexOfFirst { defaults ->
                match.keys().asSequence().all { defaults[it] == match.optString(it) }
            }
            if (index >= 0) ProtocolTarget(table.id, column, index) else null
        }
        else -> null
    }
}

internal fun measurementValue(value: Double): String =
    value.toBigDecimal().setScale(3, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

internal class ExperimentWorksheet(
    private val experiment: Experiment,
    private val records: ExperimentRecordStore
) {
    private val rows = mutableStateMapOf<String, List<Map<String, String>>>().apply {
        experiment.resultTables.forEach { table ->
            val saved = records.results(experiment.id, table)
            put(table.id, saved + table.defaultRows.drop(saved.size))
        }
    }
    private val readings = mutableStateMapOf<String, ProtocolReading>()

    fun table(tool: ProtocolTool): ExperimentResultTable? =
        experiment.resultTables.firstOrNull { it.id == tool.target?.tableId }

    fun rows(table: ExperimentResultTable): List<Map<String, String>> = rows.getValue(table.id)

    fun setCell(table: ExperimentResultTable, index: Int, key: String, value: String) {
        val updated = rows(table).mapIndexed { rowIndex, row ->
            if (index == rowIndex) row + (key to value) else row
        }
        records.saveResults(experiment.id, table.id, updated)
        rows[table.id] = updated
    }

    fun reading(tool: ProtocolTool, row: Int): ProtocolReading? {
        val key = tool.readingKey(row)
        return readings[key] ?: records.protocolReading(experiment.id, key)
    }

    fun initialRow(tool: ProtocolTool): Int {
        val table = table(tool) ?: return 0
        tool.target?.fixedRow?.let { return it }
        val candidates = selectableRows(tool)
        return candidates.firstOrNull { (reading(tool, it)?.sampleCount ?: 0) > 0 }
            ?: candidates.firstOrNull {
                val column = tool.target?.columnKey
                if (column == null || tool.intervalSeconds != null) reading(tool, it) == null
                else rows(table)[it][column].isNullOrBlank()
            }
            ?: candidates.firstOrNull() ?: 0
    }

    fun selectableRows(tool: ProtocolTool): List<Int> {
        val table = table(tool) ?: return emptyList()
        val target = tool.target ?: return emptyList()
        return rows(table).indices.filter { row ->
            (target.fixedRow == null || target.fixedRow == row) &&
                !(tool.intervalSeconds != null && table.defaultRows.getOrNull(row)?.get(target.columnKey) == "0")
        }
    }

    fun capture(tool: ProtocolTool, row: Int, value: Double): ProtocolReading {
        val key = tool.readingKey(row)
        val table = table(tool)
        val targetRow = tool.target?.fixedRow ?: row
        val column = tool.target?.columnKey
        val previous = reading(tool, row)
        val count = (previous?.sampleCount ?: 0) + 1
        val sum = (previous?.sampleSum ?: 0.0) + value
        val ready = count >= tool.minimumSamples
        val latest = measurementValue(if (ready) sum / count else value)
        val reading = if (ready) ProtocolReading(latest) else ProtocolReading(latest, count, sum)
        val updatedRows = if (ready && table != null && column != null) {
            rows(table).mapIndexed { index, cells ->
                if (index == targetRow) cells + (column to latest) else cells
            }
        } else {
            null
        }
        records.saveProtocolReading(experiment.id, key, reading, table?.id, updatedRows)
        if (table != null && updatedRows != null) rows[table.id] = updatedRows
        readings[key] = reading
        return reading
    }
}
