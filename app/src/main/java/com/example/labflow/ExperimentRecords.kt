package com.example.labflow

import android.content.SharedPreferences
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

internal data class ApparatusItem(val name: String, val quantity: String)

internal data class ResultColumn(val key: String, val label: String, val unit: String)

internal data class ExperimentResultTable(
    val id: String,
    val title: String?,
    val columns: List<ResultColumn>,
    val defaultRows: List<Map<String, String>>
)

internal class ExperimentRecordStore(private val preferences: SharedPreferences) {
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

    fun saveResults(experimentId: String, tableId: String, rows: List<Map<String, String>>) {
        val data = JSONArray()
        rows.forEach { data.put(JSONObject(it)) }
        preferences.edit { putString("$experimentId/results/$tableId", data.toString()) }
    }
}
