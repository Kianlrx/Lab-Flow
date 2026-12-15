package com.example.labflow

import android.content.SharedPreferences
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.math.BigDecimal
import java.math.MathContext
import kotlin.math.sin

internal data class ApparatusItem(val name: String, val quantity: String)

internal data class ResultColumn(
    val key: String,
    val label: String,
    val unit: String,
    val numeric: Boolean,
    val calculation: ResultCalculation?
)

internal enum class ResultOperation(val inputCount: Int) {
    SUBTRACT(2), MULTIPLY(2), DIVIDE(2), RECIPROCAL(1), SCALE(1),
    ACCELERATION(3), COMBINED_MOMENTUM(3), RESONANCE_WAVELENGTH(2),
    FOCAL_LENGTH(2), SQUARE_ROOT(1), SINE_DEGREES(1)
}

internal data class ResultCalculation(
    val operation: ResultOperation,
    val inputs: List<String>,
    val factor: BigDecimal = BigDecimal.ONE
) {
    fun evaluate(row: Map<String, String>, columns: List<ResultColumn>): String? {
        val values = inputs.map { key ->
            val unit = columns.firstOrNull { it.key == key }?.unit.orEmpty()
            val number = row[key]?.trim()?.removeSuffix(unit)?.trim()
                ?.replace(',', '.')?.toBigDecimalOrNull() ?: return null
            // Bound the exponent of pasted scientific notation before doing arithmetic.
            number.takeIf { it.scale() in -1000..1000 } ?: return null
        }
        val context = MathContext.DECIMAL64
        val result = when (operation) {
            ResultOperation.SUBTRACT -> values[0].subtract(values[1], context)
            ResultOperation.MULTIPLY -> values[0].multiply(values[1], context)
            ResultOperation.DIVIDE -> divide(values[0], values[1], context)
            ResultOperation.RECIPROCAL -> divide(BigDecimal.ONE, values[0], context)
            ResultOperation.SCALE -> values[0].multiply(factor, context)
            ResultOperation.ACCELERATION -> {
                val (initial, final, separation) = values
                val speedDifference = final.pow(2, context).subtract(initial.pow(2, context), context)
                divide(speedDifference, separation.multiply(BigDecimal("2"), context), context)
            }
            ResultOperation.COMBINED_MOMENTUM -> {
                val (firstMass, secondMass, velocity) = values
                firstMass.add(secondMass, context).multiply(velocity, context)
            }
            ResultOperation.RESONANCE_WAVELENGTH -> {
                val (length, diameter) = values
                length.add(diameter.multiply(BigDecimal("0.3"), context), context)
                    .multiply(BigDecimal("4"), context)
            }
            ResultOperation.FOCAL_LENGTH -> {
                val (objectDistance, imageDistance) = values
                divide(
                    objectDistance.multiply(imageDistance, context),
                    objectDistance.add(imageDistance, context),
                    context
                )
            }
            ResultOperation.SQUARE_ROOT -> values[0].takeIf { it.signum() >= 0 }?.sqrt(context)
            ResultOperation.SINE_DEGREES -> {
                val radians = Math.toRadians(values[0].toDouble())
                if (radians.isFinite()) BigDecimal.valueOf(sin(radians)).round(context) else null
            }
        }?.stripTrailingZeros() ?: return null
        val exponent = result.precision() - result.scale() - 1
        return if (exponent in -6..12) result.toPlainString() else result.toString()
    }

    private fun divide(numerator: BigDecimal, denominator: BigDecimal, context: MathContext): BigDecimal? =
        denominator.takeUnless { it.signum() == 0 }?.let { numerator.divide(it, context) }
}

internal data class ResultRowMeasurement(val heading: String, val column: ResultColumn)

internal data class ExperimentResultTable(
    val id: String,
    val title: String?,
    val columns: List<ResultColumn>,
    val defaultRows: List<Map<String, String>>,
    val entryLabel: String,
    val setupColumns: List<ResultColumn>,
    val rowMeasurements: List<ResultRowMeasurement?>
) {
    val titleColumn: ResultColumn? = columns.firstOrNull()?.takeIf { column ->
        columns.size > 1 && column.unit.isBlank() && column.calculation == null &&
            defaultRows.any { !it[column.key].isNullOrBlank() }
    }

    fun calculatedValues(row: Map<String, String>, setup: Map<String, String>): Map<String, String> {
        val values = (setup + row).toMutableMap()
        val byKey = columns.associateBy(ResultColumn::key)
        val allColumns = setupColumns + columns
        val evaluating = mutableSetOf<String>()

        fun resolve(column: ResultColumn) {
            val calculation = column.calculation ?: return
            if (!values[column.key].isNullOrBlank() || !evaluating.add(column.key)) return
            calculation.inputs.forEach { key -> byKey[key]?.let(::resolve) }
            calculation.evaluate(values, allColumns)?.let { values[column.key] = it }
            evaluating.remove(column.key)
        }

        columns.forEach(::resolve)
        return values
    }
}

internal enum class SavedExperimentWork(val label: String) {
    Results("Results started"),
    Apparatus("Apparatus checked")
}

internal class ExperimentRecordStore(private val preferences: SharedPreferences) {
    fun savedWork(experiment: Experiment): SavedExperimentWork? {
        val hasResults = experiment.resultTables.any { table ->
            setup(experiment.id, table.id).values.any(String::isNotBlank) ||
                results(experiment.id, table).withIndex().any { (index, row) ->
                    val defaults = table.defaultRows.getOrNull(index).orEmpty()
                    table.columns.any { column ->
                        val entry = row[column.key].orEmpty().trim()
                        column != table.titleColumn && entry.isNotBlank() &&
                            entry != defaults[column.key].orEmpty().trim()
                    }
                }
        }
        if (hasResults || preferences.getBoolean("${experiment.id}/tools_used", false)) {
            return SavedExperimentWork.Results
        }

        val checked = checkedApparatus(experiment.id)
        return SavedExperimentWork.Apparatus.takeIf { experiment.apparatus.any { it.name in checked } }
    }

    fun checkedApparatus(experimentId: String): Set<String> =
        preferences.getStringSet("$experimentId/checklist", null).orEmpty().toSet()

    fun saveCheckedApparatus(experimentId: String, checkedItems: Set<String>) {
        preferences.edit { putStringSet("$experimentId/checklist", checkedItems.toSet()) }
    }

    fun results(experimentId: String, table: ExperimentResultTable): List<Map<String, String>> {
        val saved = preferences.getString("$experimentId/results/${table.id}", null)
        if (saved != null) {
            try {
                val rows = JSONArray(saved)
                return List(rows.length()) { index ->
                    val row = rows.getJSONObject(index)
                    row.keys().asSequence().associateWith(row::getString)
                }
            } catch (_: JSONException) {
                // Use the dataset's starter rows if the saved table cannot be read.
            }
        }
        return table.defaultRows.ifEmpty { listOf(emptyMap()) }
    }

    fun setup(experimentId: String, tableId: String): Map<String, String> {
        val saved = preferences.getString("$experimentId/setup/$tableId", null) ?: return emptyMap()
        return try {
            val setup = JSONObject(saved)
            setup.keys().asSequence().associateWith(setup::getString)
        } catch (_: JSONException) {
            emptyMap()
        }
    }

    fun saveSetup(experimentId: String, tableId: String, values: Map<String, String>) {
        preferences.edit { putString("$experimentId/setup/$tableId", JSONObject(values).toString()) }
    }

    fun saveResults(experimentId: String, tableId: String, rows: List<Map<String, String>>) {
        preferences.edit { putString("$experimentId/results/$tableId", encodeRows(rows)) }
    }

    fun protocolReading(experimentId: String, key: String): ProtocolReading? {
        val value = preferences.getString("$experimentId/tools/$key", null) ?: return null
        return try {
            val json = JSONObject(value)
            ProtocolReading(json.getString("latest"), json.optInt("count"), json.optDouble("sum", 0.0))
        } catch (_: JSONException) {
            null
        }
    }

    fun saveProtocolReading(
        experimentId: String,
        key: String,
        reading: ProtocolReading,
        tableId: String?,
        updatedRows: List<Map<String, String>>?
    ) {
        val value = JSONObject()
            .put("latest", reading.latest)
            .put("count", reading.sampleCount)
            .put("sum", reading.sampleSum)
        preferences.edit {
            putString("$experimentId/tools/$key", value.toString())
            putBoolean("$experimentId/tools_used", true)
            if (tableId != null && updatedRows != null) {
                putString("$experimentId/results/$tableId", encodeRows(updatedRows))
            }
        }
    }

    private fun encodeRows(rows: List<Map<String, String>>): String = JSONArray().apply {
        rows.forEach { put(JSONObject(it)) }
    }.toString()
}
