package com.example.labflow

import android.content.res.AssetManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.json.JSONObject

internal enum class ExperimentLevel(val label: String) {
    BOTH("Higher & Ordinary"),
    HL_ONLY("Higher only"),
    OL_ONLY("Ordinary only"),
    UNKNOWN("Level unavailable")
}

internal data class Experiment(
    val id: String,
    val subject: String,
    val name: String,
    val aim: String,
    val level: ExperimentLevel,
    val unit: String,
    val apparatus: List<ApparatusItem>,
    val preparation: List<ExperimentSection>,
    val resultTables: List<ExperimentResultTable>,
    val analysis: List<ExperimentSection>,
    val revision: RevisionMaterial
)

internal data class ExperimentSection(val title: String, val paragraphs: List<String>)

internal fun loadExperiments(assets: AssetManager): List<Experiment> {
    val catalog = assets.open("labflow_lc_sciences_dataset.json").bufferedReader().use { it.readText() }
    return JSONObject(catalog).objects("experiments").map { experiment ->
        val levelCode = experiment.getString("level")
        val level = ExperimentLevel.entries.firstOrNull { it.name == levelCode }
            ?: ExperimentLevel.UNKNOWN
        val tables = experiment.resultTables()
        Experiment(
            id = experiment.getString("id"),
            subject = experiment.getString("subject"),
            name = experiment.getString("title").removeSuffix(" [HL]").removeSuffix(" [OL]"),
            aim = experiment.optString("aim"),
            level = level,
            unit = experiment.optString("sectionOrUnit"),
            apparatus = experiment.objects("apparatusList").map {
                ApparatusItem(it.getString("name"), it.optString("quantityOrSpec"))
            },
            preparation = experiment.preparationSections(),
            resultTables = tables,
            analysis = experiment.analysisSections(),
            revision = experiment.revisionMaterial(tables)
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
    val fields = objects("steps").flatMap { it.objects("inputFields") }
    val mainTitle = if (alternatives == null) null else {
        variantLabels.entries.firstOrNull { !alternatives.has(it.key) }?.value ?: "Main trial table"
    }
    val defaultEntryLabel = if (optString("subject") == "PHYSICS") "Trial" else "Entry"
    optJSONObject("trialTableTemplate")?.let { add(it.resultTable("default", mainTitle, fields, defaultEntryLabel)) }
    alternatives?.keys()?.forEach { key ->
        val title = variantLabels[key] ?: key.replaceFirstChar(Char::uppercaseChar)
        add(alternatives.getJSONObject(key).resultTable(key, title, fields, defaultEntryLabel))
    }
}.filter { it.columns.isNotEmpty() }

private fun JSONObject.resultTable(
    id: String,
    title: String?,
    fields: List<JSONObject>,
    defaultEntryLabel: String
): ExperimentResultTable {
    val definitions = objects("columns")
    val tableFields = fields.filter { it.optJSONObject("destination")?.optString("scope") == "TRIAL_TABLE" }
    val byColumn = tableFields.groupBy { it.getJSONObject("destination").optString("columnKey") }
    val columnKeys = definitions.map { it.getString("key") }.toSet()
    val setupBySymbol = fields.filter {
        it.optString("type") == "NUMBER" && it.optJSONObject("destination")?.optString("scope") == "STEP"
    }.associateBy { it.optString("symbol") }
    val setupColumns = strings("setupInputs").distinct().filterNot(columnKeys::contains).mapNotNull { symbol ->
        val field = setupBySymbol[symbol] ?: return@mapNotNull null
        ResultColumn(symbol, field.getString("label"), field.optString("unit"), numeric = true, calculation = null)
    }
    val inputKeys = columnKeys + setupColumns.map(ResultColumn::key)
    val columns = definitions.map { column ->
        val key = column.getString("key")
        val unit = column.optString("unit")
        val header = column.getString("header").removeSuffix(" ($unit)").trimEnd()
        ResultColumn(
            key = key,
            label = header,
            unit = unit,
            numeric = byColumn[key]?.all { it.optString("type") == "NUMBER" }
                ?: (unit.isNotBlank() && !header.contains("range", ignoreCase = true)),
            calculation = column.optJSONObject("calculation")
                ?.takeIf { column.optBoolean("isCalculated") }
                ?.resultCalculation(inputKeys - key)
        )
    }
    val rows = objects("defaultRows").map { row ->
        columns.associate { it.key to row.optString(it.key) }
    }
    val entryLabel = optString("entryLabel").ifBlank {
        if (columns.firstOrNull()?.label == "Trial") "Trial" else defaultEntryLabel
    }
    val rowMeasurements = if (columns.size == 2 && columns[1].key in setOf("value", "result")) {
        val valueColumn = columns[1]
        rows.map { row ->
            val heading = row[columns[0].key].orEmpty()
            val fixedField = byColumn[valueColumn.key].orEmpty().firstOrNull { field ->
                val match = field.getJSONObject("destination").optJSONObject("row")?.optJSONObject("match")
                match != null && match.length() > 0 &&
                    match.keys().asSequence().all { key -> row[key] == match.optString(key) }
            }
            rowMeasurement(heading, valueColumn, fixedField)
        }
    } else {
        emptyList()
    }
    return ExperimentResultTable(id, title, columns, rows, entryLabel, setupColumns, rowMeasurements)
}

private val headingUnit = Regex(""" \((kg|g|K|°C|k?Pa|m³|cm³|mol(?: L⁻¹)?|k?J(?: (?:mol⁻¹|kg⁻¹(?: K⁻¹)?))?|mg L⁻¹)\)$""")

private fun rowMeasurement(heading: String, column: ResultColumn, field: JSONObject?): ResultRowMeasurement? {
    if (heading.isBlank() || !column.numeric && field?.optString("type") != "NUMBER") return null
    val documentedUnit = headingUnit.find(heading)
    val unit = documentedUnit?.groupValues?.get(1) ?: field?.optString("unit").orEmpty().ifBlank { column.unit }
    val name = documentedUnit?.let { heading.substring(0, it.range.first) } ?: heading
    val title = if (documentedUnit != null && ' ' !in name) field?.optString("label").orEmpty().ifBlank { name }
        else name
    return ResultRowMeasurement(title, column.copy(unit = unit, numeric = true))
}

private fun JSONObject.resultCalculation(inputKeys: Set<String>): ResultCalculation? {
    val operation = ResultOperation.entries.firstOrNull { it.name == optString("operation") }
        ?: return null
    val inputs = strings("inputs")
    if (inputs.size != operation.inputCount || !inputs.all(inputKeys::contains)) return null
    val factor = optString("factor", "1").toBigDecimalOrNull() ?: return null
    return ResultCalculation(operation, inputs, factor)
}

private fun JSONObject.strings(key: String): List<String> {
    val array = optJSONArray(key) ?: return emptyList()
    return List(array.length(), array::getString)
}

private fun JSONObject.revisionMaterial(tables: List<ExperimentResultTable>): RevisionMaterial {
    val steps = objects("steps")
    val setup = optString("controlSetup").ifBlank { steps.firstOrNull()?.optString("instruction").orEmpty() }
    val measurements = steps.flatMap { it.objects("inputFields") }
        .filter { it.optJSONObject("destination")?.optString("scope") == "TRIAL_TABLE" }
        .mapNotNull { field ->
            val label = field.optString("label")
            label.takeIf(String::isNotBlank)?.let { valueWithUnit(it, field.optString("unit")) }
        }.distinct().ifEmpty {
            tables.firstOrNull()?.let { table ->
                table.columns.filter { it != table.titleColumn && it.calculation == null }
                    .map { valueWithUnit(it.label, it.unit) }
            }.orEmpty()
        }.take(4)

    val graph = optJSONObject("graphConfig")?.takeIf { it.optBoolean("hasGraph") }
    val graphFacts = if (graph == null) emptyList() else listOf(
        "X-axis: ${valueWithUnit(graph.optString("xAxisLabel"), graph.optString("xAxisUnit"))}",
        "Y-axis: ${valueWithUnit(graph.optString("yAxisLabel"), graph.optString("yAxisUnit"))}",
        graph.optString("expectedRelationship")
    ).filter(String::isNotBlank)
    val formulae = objects("formulae").take(2).map { it.optString("displayText") }.filter(String::isNotBlank)
    val expected = optJSONObject("expectedOutcome")
    val outcome = listOfNotNull(
        expected?.optString("summary")?.takeIf(String::isNotBlank),
        expected?.strings("observations")?.firstOrNull(String::isNotBlank)
    ).distinct()
    val summary = buildList {
        section("Key setup", listOf(setup))
        section("What to record", measurements)
        section("Graph", graphFacts)
        section("Formulae", formulae)
        section("Expected result", outcome)
    }
    val questions = buildList {
        if (measurements.isNotEmpty()) {
            add(RevisionQuestion("measurements", "What measurements or observations should you record?", measurements))
        }
        val subject = optString("subject")
        when {
            subject != "BIOLOGY" && graphFacts.isNotEmpty() -> add(
                RevisionQuestion("method", "What goes on each axis, and what pattern should the graph show?", graphFacts)
            )
            subject != "BIOLOGY" && formulae.isNotEmpty() -> add(
                RevisionQuestion("method", "How do you calculate the result from the readings?", formulae)
            )
            setup.isNotBlank() -> add(
                RevisionQuestion("method", "What is the key setup or control for this experiment?", listOf(setup))
            )
        }
        if (outcome.isNotEmpty()) {
            add(RevisionQuestion("outcome", "What result should you expect, and what does it show?", outcome))
        }
    }
    return RevisionMaterial(summary, questions)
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
    completed: Boolean,
    backLabel: String,
    onBack: () -> Unit,
    onToggleCompleted: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (experiment == null) {
        val message = if (catalogLoading) "Loading experiment…" else "Experiment details couldn’t be loaded."
        LabText(message, 15, LabPalette.Muted, modifier = modifier.padding(16.dp))
        return
    }

    LazyColumn(
        modifier = modifier.imePadding(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        item("experiment") {
            OverviewTitle(experiment)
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
            val buttonPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onBack,
                    modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp),
                    contentPadding = buttonPadding
                ) {
                    LabText(backLabel, 16, LabPalette.Berry, bold = true, align = TextAlign.Center)
                }
                val labelColor = if (completed) Color.White else LabPalette.Slate
                Button(
                    onClick = onToggleCompleted,
                    modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (completed) LabPalette.Berry else LabPalette.Incomplete,
                        contentColor = labelColor
                    ),
                    contentPadding = buttonPadding
                ) {
                    val label = if (completed) "Complete" else "Mark as complete"
                    LabText(label, 16, color = labelColor, bold = true, align = TextAlign.Center)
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
private fun OverviewTitle(experiment: Experiment) {
    val foodTestCategory = "Qualitative Food Test"
    val title = experiment.name.removePrefix("$foodTestCategory: ")
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (title != experiment.name) {
            LabText(foodTestCategory.uppercase(), 12, LabPalette.Berry, bold = true)
        }
        LabText(title, 24, bold = true, modifier = Modifier.semantics { heading() })
        LabText(experiment.level.label, 14, LabPalette.Muted)
        if (experiment.unit.isNotBlank()) {
            LabText(experiment.unit, 14, LabPalette.Muted)
        }
    }
}
