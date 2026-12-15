package com.example.labflow

import android.content.SharedPreferences
import androidx.core.content.edit
import org.json.JSONException
import org.json.JSONObject

internal class RevisionProgressStore(private val preferences: SharedPreferences) {
    fun schedules(cardIds: List<String>): Map<String, ReviewSchedule> = buildMap {
        for (id in cardIds) {
            val json = preferences.getString(id, null) ?: continue
            try {
                val data = JSONObject(json)
                val phase = ReviewPhase.entries.firstOrNull { it.name == data.optString("phase") } ?: continue
                val dueAt = data.optLong("dueAt", -1)
                if (dueAt >= 0) put(id, ReviewSchedule(dueAt, phase, data.optInt("intervalDays")))
            } catch (_: JSONException) {
                // A malformed entry can start over without affecting other cards.
            }
        }
    }

    fun save(cardId: String, schedule: ReviewSchedule) {
        val data = JSONObject().apply {
            put("dueAt", schedule.dueAt)
            put("phase", schedule.phase.name)
            put("intervalDays", schedule.intervalDays)
        }
        preferences.edit { putString(cardId, data.toString()) }
    }
}
