package com.example.labflow

internal data class RevisionQuestion(val key: String, val question: String, val answer: List<String>)

internal data class RevisionMaterial(
    val summary: List<ExperimentSection>,
    val questions: List<RevisionQuestion>
)

internal data class RevisionCard(val experiment: Experiment, val question: RevisionQuestion) {
    val id: String = "${experiment.id}/${question.key}"
}

internal fun revisionCards(experiments: List<Experiment>, records: ExperimentRecordStore): List<RevisionCard> {
    val decks = experiments.map { experiment ->
        (experiment.revision.questions + listOfNotNull(savedReadingsQuestion(experiment, records))).map {
            RevisionCard(experiment, it)
        }
    }
    // Alternate experiments before showing another new question from the same experiment.
    return (0 until (decks.maxOfOrNull { it.size } ?: 0)).flatMap { index ->
        decks.mapNotNull { it.getOrNull(index) }
    }
}

private fun savedReadingsQuestion(experiment: Experiment, records: ExperimentRecordStore): RevisionQuestion? {
    for (table in experiment.resultTables) {
        val setup = records.setup(experiment.id, table.id)
        val columns = table.columns + table.setupColumns
        val byKey = columns.associateBy(ResultColumn::key)
        val rows = records.results(experiment.id, table)
        for (result in table.columns) {
            val calculation = result.calculation ?: continue
            val inputs = calculation.inputs.mapNotNull(byKey::get)
            if (inputs.size != calculation.inputs.size || inputs.any { it.calculation != null }) continue
            val labels = inputs.map(ResultColumn::label)
            val formula = when (calculation.operation) {
                ResultOperation.SUBTRACT -> "${labels[0]} − ${labels[1]}"
                ResultOperation.MULTIPLY -> "${labels[0]} × ${labels[1]}"
                ResultOperation.DIVIDE -> "${labels[0]} ÷ ${labels[1]}"
                ResultOperation.RECIPROCAL -> "1 ÷ ${labels[0]}"
                ResultOperation.SCALE -> "${labels[0]} × ${calculation.factor.toPlainString()}"
                else -> continue
            }
            rows.forEachIndexed { index, row ->
                val values = setup + row
                val starter = table.defaultRows.getOrNull(index).orEmpty()
                if (inputs.none { values[it.key].orEmpty().trim() != starter[it.key].orEmpty().trim() }) {
                    return@forEachIndexed
                }
                val answer = calculation.evaluate(values, columns) ?: return@forEachIndexed
                val readings = inputs.distinctBy(ResultColumn::key).joinToString("\n") { column ->
                    val reading = values.getValue(column.key).trim()
                    val display = if (reading.endsWith(column.unit)) reading else withUnit(reading, column.unit)
                    "${column.label}: $display"
                }
                return RevisionQuestion(
                    key = "readings/${table.id}/${result.key}",
                    question = "What is the value for ${result.label} using your saved readings?\n\n$readings",
                    answer = listOf(formula, withUnit(answer, result.unit))
                )
            }
        }
    }
    return null
}

private fun withUnit(value: String, unit: String): String =
    listOf(value, unit).filter(String::isNotBlank).joinToString(" ")
