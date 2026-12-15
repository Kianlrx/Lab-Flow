package com.example.labflow

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.ceil

@Composable
internal fun ResultTableEditor(
    experimentId: String,
    table: ExperimentResultTable,
    records: ExperimentRecordStore,
    worksheet: ExperimentWorksheet
) {
    val rows = worksheet.rows(table)

    var setup by remember(experimentId, table.id, records) {
        mutableStateOf(records.setup(experimentId, table.id))
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        table.title?.let { SectionTitle(it) }
        if (table.setupColumns.isNotEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth()
                    .background(LabPalette.Background, RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SectionTitle("Shared setup")
                LabText("These measurements apply to every trial below.", 13, LabPalette.Muted)
                ResultInputs(table.setupColumns, setup, "Shared setup") { key, value ->
                    setup = setup + (key to value)
                    records.saveSetup(experimentId, table.id, setup)
                }
            }
        }
        rows.forEachIndexed { index, row ->
            key(index) {
                ResultEntryCard(
                    table = table,
                    index = index,
                    row = row,
                    setup = setup,
                    onChange = { columnKey, value -> worksheet.setCell(table, index, columnKey, value) }
                )
            }
        }
    }
}

@Composable
private fun ResultEntryCard(
    table: ExperimentResultTable,
    index: Int,
    row: Map<String, String>,
    setup: Map<String, String>,
    onChange: (String, String) -> Unit
) {
    val titleColumn = table.titleColumn
    val name = titleColumn?.let { row[it.key] }.orEmpty().trim()
    val measurement = table.rowMeasurements.getOrNull(index)
    val defaultName = titleColumn?.let { table.defaultRows.getOrNull(index)?.get(it.key) }
    val title = when {
        name.isBlank() -> "${table.entryLabel} ${index + 1}"
        measurement != null && name == defaultName -> measurement.heading
        titleColumn != null && name.toBigDecimalOrNull() != null -> "${titleColumn.label} $name"
        else -> name
    }
    var renaming by rememberSaveable { mutableStateOf(false) }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, LabPalette.Berry.copy(alpha = 0.20f)),
        color = LabPalette.Paper
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth()
                    .background(LabPalette.Berry)
                    .heightIn(min = 48.dp)
                    .padding(start = 12.dp, end = if (titleColumn == null) 12.dp else 2.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LabText(
                    title,
                    17,
                    Color.White,
                    bold = true,
                    modifier = Modifier.weight(1f).padding(vertical = 8.dp).semantics { heading() }
                )
                if (titleColumn != null) {
                    IconButton(onClick = { renaming = true }) {
                        LabIcon(LabGlyph.Edit, Color.White, description = "Edit ${titleColumn.label} for $title")
                    }
                }
            }

            val fields = table.columns.filter { it != titleColumn }
            val (inputs, calculations) = fields.partition { it.calculation == null }
            val calculated = remember(table, row, setup) {
                if (calculations.isEmpty()) emptyMap() else table.calculatedValues(row, setup)
            }
            Column(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (inputs.isNotEmpty()) {
                    val measuredInputs = if (measurement == null) inputs else listOf(measurement.column)
                    ResultInputs(measuredInputs, row, title, onChange)
                }
                for (column in calculations) {
                    val savedValue = row[column.key].orEmpty()
                    if (savedValue.isNotBlank()) {
                        ResultInput(
                            column = column,
                            entryTitle = title,
                            value = savedValue,
                            onChange = { onChange(column.key, it) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        LabText("Clear to use the calculated value.", 12, LabPalette.Muted)
                    } else {
                        CalculatedResult(column, calculated[column.key])
                    }
                }
            }
        }
    }
    if (renaming && titleColumn != null) {
        ResultNameDialog(
            column = titleColumn,
            value = row[titleColumn.key].orEmpty(),
            onDismiss = { renaming = false },
            onDone = {
                onChange(titleColumn.key, it)
                renaming = false
            }
        )
    }
}

@Composable
private fun ResultInputs(
    inputs: List<ResultColumn>,
    row: Map<String, String>,
    title: String,
    onChange: (String, String) -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val compactKeys = inputs.filter { it.numeric && it.unit.length <= 7 }.map { it.key }.toSet()
        val gap = 10.dp
        val minimumFieldWidth = 136.dp * density.fontScale.coerceAtLeast(1f)
        val maxColumns = compactKeys.size.coerceIn(1, 3)
        val columns = ((maxWidth + gap) / (minimumFieldWidth + gap)).toInt().coerceIn(1, maxColumns)
        val availableWidth = maxWidth
        val fieldWidth = with(density) {
            // Match FlowRow's pixel rounding so the last field fits at every density.
            val gapPx = ceil(gap.toPx()).toInt()
            ((constraints.maxWidth - gapPx * (columns - 1)) / columns).toDp()
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalArrangement = Arrangement.spacedBy(gap),
            maxItemsInEachRow = columns
        ) {
            for (column in inputs) {
                val width = if (column.key in compactKeys) fieldWidth else availableWidth
                ResultInput(
                    column = column,
                    entryTitle = title,
                    value = row[column.key].orEmpty(),
                    onChange = { onChange(column.key, it) },
                    modifier = Modifier.width(width).align(Alignment.Bottom)
                )
            }
        }
    }
}

@Composable
private fun ResultNameDialog(
    column: ResultColumn,
    value: String,
    onDismiss: () -> Unit,
    onDone: (String) -> Unit
) {
    var draft by rememberSaveable { mutableStateOf(value) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { SectionTitle("Edit entry name") },
        text = {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                label = { LabText(column.label, 14) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = { onDone(draft) }) { LabText("Save", 14, LabPalette.Berry, bold = true) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { LabText("Cancel", 14, LabPalette.Berry) }
        },
        containerColor = LabPalette.Paper
    )
}

@Composable
private fun ResultInput(
    column: ResultColumn,
    entryTitle: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier
) {
    val shape = RoundedCornerShape(10.dp)
    var focused by remember { mutableStateOf(false) }
    val measurement = if (column.unit.isBlank()) column.label else "${column.label}, ${column.unit}"
    val keyboard = when {
        !column.numeric -> KeyboardType.Text
        column.unit in decimalKeyboardUnits && column.calculation == null -> KeyboardType.Decimal
        else -> KeyboardType.Ascii
    }
    val placeholder = when {
        column.numeric -> "Enter value"
        column.unit.isNotBlank() && column.label.contains("range", ignoreCase = true) -> "Enter a range"
        else -> null
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        LabText(column.label, 14, bold = true)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = column.numeric,
            maxLines = 4,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = LabPalette.Ink),
            cursorBrush = SolidColor(LabPalette.Berry),
            keyboardOptions = KeyboardOptions(
                keyboardType = keyboard,
                capitalization = if (column.numeric) KeyboardCapitalization.None else KeyboardCapitalization.Sentences,
                autoCorrectEnabled = !column.numeric,
                imeAction = if (column.numeric) ImeAction.Next else ImeAction.Default
            ),
            modifier = Modifier.fillMaxWidth()
                .onFocusChanged { focused = it.isFocused }
                .semantics { contentDescription = "$measurement, $entryTitle" },
            decorationBox = { input ->
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                        .background(if (focused) LabPalette.Background else LabPalette.Paper, shape)
                        .border(
                            if (focused) 2.dp else 1.dp,
                            if (focused) LabPalette.Berry else LabPalette.Berry.copy(alpha = 0.53f),
                            shape
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.weight(1f)) {
                        if (placeholder != null && value.isEmpty()) {
                            LabText(placeholder, 14, LabPalette.Muted, modifier = Modifier.clearAndSetSemantics { })
                        }
                        input()
                    }
                    if (column.unit.isNotBlank()) {
                        LabText(column.unit, 13, LabPalette.Slate, modifier = Modifier.clearAndSetSemantics { })
                    }
                }
            }
        )
    }
}

private val decimalKeyboardUnits = setOf("g", "kg", "cm³", "s", "Hz")

@Composable
private fun CalculatedResult(column: ResultColumn, value: String?) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .background(LabPalette.Blush.copy(alpha = 0.38f), RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LabText(column.label, 14, bold = true, modifier = Modifier.weight(1f))
        val display = listOf(value ?: "—", column.unit).filter(String::isNotBlank).joinToString(" ")
        LabText(
            display,
            16,
            LabPalette.Berry,
            bold = true,
            modifier = Modifier.widthIn(max = 132.dp).semantics {
                if (value == null) contentDescription = "No calculated value yet"
            },
            align = TextAlign.End
        )
    }
}
