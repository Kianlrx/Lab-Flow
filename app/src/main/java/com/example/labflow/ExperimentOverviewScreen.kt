package com.example.labflow

import android.content.res.AssetManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.json.JSONObject

internal data class Experiment(
    val id: String,
    val subject: String,
    val name: String,
    val level: String,
    val unit: String,
    val apparatus: List<ApparatusItem>,
    val preparation: List<ExperimentSection>,
    val resultTables: List<ExperimentResultTable>,
    val analysis: List<ExperimentSection>
)

internal data class ExperimentSection(val title: String, val paragraphs: List<String>)

internal fun loadExperiments(assets: AssetManager): List<Experiment> {
    val catalog = assets.open("labflow_lc_sciences_dataset.json").bufferedReader().use { it.readText() }
    return JSONObject(catalog).objects("experiments").map { experiment ->
        val level = when (experiment.getString("level")) {
            "BOTH" -> "Higher & Ordinary"
            "HL_ONLY" -> "Higher only"
            "OL_ONLY" -> "Ordinary only"
            else -> "Level unavailable"
        }
        Experiment(
            id = experiment.getString("id"),
            subject = experiment.getString("subject"),
            name = experiment.getString("title").removeSuffix(" [HL]").removeSuffix(" [OL]"),
            level = level,
            unit = experiment.optString("sectionOrUnit"),
            apparatus = experiment.objects("apparatusList").map {
                ApparatusItem(it.getString("name"), it.optString("quantityOrSpec"))
            },
            preparation = experiment.preparationSections(),
            resultTables = experiment.resultTables(),
            analysis = experiment.analysisSections()
        )
    }
}

private fun JSONObject.preparationSections(): List<ExperimentSection> = buildList {
    section("Safety precautions", objects("safetyPrecautions").map {
        val rule = it.getString("rule")
        if (it.optString("severity") == "CRITICAL") "Critical: $rule" else rule
    })
    section("Control setup", listOf(optString("controlSetup")))
    section("Procedure", objects("steps").map {
        "${it.getInt("stepNumber")}. ${it.getString("instruction")}"
    })
}

private fun JSONObject.analysisSections(): List<ExperimentSection> = buildList {
    optJSONObject("graphConfig")?.takeIf { it.optBoolean("hasGraph") }?.let { graph ->
        section("Graph", listOf(
            "X-axis: ${valueWithUnit(graph.getString("xAxisLabel"), graph.optString("xAxisUnit"))}",
            "Y-axis: ${valueWithUnit(graph.getString("yAxisLabel"), graph.optString("yAxisUnit"))}",
            graph.optString("expectedRelationship"),
            if (graph.isNull("slopeFormula")) "" else graph.optString("slopeFormula")
        ))
    }
    section("Formulae", objects("formulae").map {
        "${it.getString("name")}\n${it.getString("displayText")}"
    })
    optJSONObject("expectedOutcome")?.let { outcome ->
        val observations = outcome.optJSONArray("observations")
        val observationText = if (observations == null) emptyList()
        else List(observations.length(), observations::getString)
        val constants = outcome.objects("theoreticalConstants").map {
            "${it.getString("name")} · ${valueWithUnit(it.get("value").toString(), it.optString("unit"))}"
        }
        section("Expected outcome", listOf(outcome.optString("summary")) + observationText + constants)
    }
}

private fun MutableList<ExperimentSection>.section(title: String, paragraphs: List<String>) {
    val content = paragraphs.filter(String::isNotBlank)
    if (content.isNotEmpty()) add(ExperimentSection(title, content))
}

private fun JSONObject.resultTables(): List<ExperimentResultTable> = buildList {
    val alternatives = optJSONObject("additionalTrialTables")
    val variantLabels = objects("procedureVariants").associate { it.getString("key") to it.getString("label") }
    val mainTitle = if (alternatives == null) null else {
        variantLabels.entries.firstOrNull { !alternatives.has(it.key) }?.value ?: "Main trial table"
    }
    optJSONObject("trialTableTemplate")?.let { add(it.resultTable("default", mainTitle)) }
    alternatives?.keys()?.forEach { key ->
        val title = variantLabels[key] ?: key.replaceFirstChar(Char::uppercaseChar)
        add(alternatives.getJSONObject(key).resultTable(key, title))
    }
}.filter { it.columns.isNotEmpty() }

private fun JSONObject.resultTable(id: String, title: String?): ExperimentResultTable {
    val columns = objects("columns").map {
        ResultColumn(it.getString("key"), it.getString("header"), it.optString("unit"))
    }
    val rows = objects("defaultRows").map { row ->
        columns.associate { it.key to row.optString(it.key) }
    }
    return ExperimentResultTable(id, title, columns, rows)
}

private fun JSONObject.objects(key: String): List<JSONObject> {
    val array = optJSONArray(key) ?: return emptyList()
    return List(array.length(), array::getJSONObject)
}

private fun valueWithUnit(value: String, unit: String): String =
    if (unit.isBlank()) value else "$value $unit"

@Composable
internal fun ExperimentOverviewScreen(
    experiment: Experiment?,
    records: ExperimentRecordStore,
    catalogLoading: Boolean,
    expanded: Boolean,
    completed: Boolean,
    onStart: () -> Unit,
    onToggleCompleted: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (expanded && experiment != null) {
        LazyColumn(
            modifier = modifier.imePadding(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            item("experiment") {
                OverviewTitle(experiment, showUnit = true)
            }
            if (experiment.apparatus.isNotEmpty()) {
                item("apparatus") { ApparatusChecklist(experiment, records) }
            }
            detailSections("preparation", experiment.preparation)
            if (experiment.resultTables.isNotEmpty()) {
                item("results") { ExperimentResultsEditor(experiment, records) }
            }
            detailSections("analysis", experiment.analysis)
            item("completion") {
                val labelColor = if (completed) Color.White else LabPalette.Slate
                Button(
                    onClick = onToggleCompleted,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (completed) LabPalette.Berry else LabPalette.Incomplete,
                        contentColor = labelColor
                    )
                ) {
                    val label = if (completed) "Incomplete" else "Complete"
                    LabText(label, 16, color = labelColor, bold = true)
                }
            }
        }
    } else {
        Column(modifier.padding(16.dp)) {
            if (experiment != null) {
                OverviewTitle(experiment)
            } else {
                val message = if (catalogLoading) "Loading experiment…" else "Experiment details couldn’t be loaded."
                LabText(message, 15, LabPalette.Muted)
            }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Button(
                    onClick = onStart,
                    enabled = experiment != null,
                    modifier = Modifier.widthIn(max = 300.dp).fillMaxWidth().heightIn(min = 68.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LabPalette.Pink,
                        contentColor = LabPalette.Ink
                    )
                ) {
                    LabText("Start", 24, bold = true)
                }
            }
        }
    }
}

private fun LazyListScope.detailSections(key: String, sections: List<ExperimentSection>) {
    if (sections.isEmpty()) return
    item(key) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            sections.forEachIndexed { index, section ->
                if (index > 0) {
                    HorizontalDivider(color = LabPalette.Berry.copy(alpha = 0.12f))
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle(section.title)
                    section.paragraphs.forEach { LabText(it, 15) }
                }
            }
        }
    }
}

@Composable
private fun OverviewTitle(experiment: Experiment, showUnit: Boolean = false) {
    val foodTestCategory = "Qualitative Food Test"
    val title = experiment.name.removePrefix("$foodTestCategory: ")
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (title != experiment.name) {
            LabText(foodTestCategory.uppercase(), 12, LabPalette.Berry, bold = true)
        }
        LabText(title, 24, bold = true, modifier = Modifier.semantics { heading() })
        LabText(experiment.level, 14, LabPalette.Muted)
        if (showUnit && experiment.unit.isNotBlank()) {
            LabText(experiment.unit, 14, LabPalette.Muted)
        }
    }
}
