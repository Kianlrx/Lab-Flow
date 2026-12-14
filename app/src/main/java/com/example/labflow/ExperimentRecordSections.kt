package com.example.labflow

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
internal fun ApparatusChecklist(experiment: Experiment, records: ExperimentRecordStore) {
    var checkedItems by remember(experiment.id, records) {
        mutableStateOf(records.checkedApparatus(experiment.id))
    }
    RecordPanel("Apparatus and materials") {
        experiment.apparatus.forEachIndexed { index, item ->
            if (index > 0) {
                HorizontalDivider(color = LabPalette.Blush.copy(alpha = 0.6f))
            }
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .toggleable(
                        value = item.name in checkedItems,
                        role = Role.Checkbox,
                        onValueChange = { checked ->
                            checkedItems = if (checked) checkedItems + item.name else checkedItems - item.name
                            records.saveCheckedApparatus(experiment.id, checkedItems)
                        }
                    )
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = item.name in checkedItems,
                    onCheckedChange = null,
                    colors = CheckboxDefaults.colors(
                        checkedColor = LabPalette.Berry,
                        uncheckedColor = LabPalette.Muted,
                        checkmarkColor = Color.White
                    )
                )
                LabText(item.name, 15, modifier = Modifier.weight(1f))
                if (item.quantity.isNotBlank()) {
                    LabText(
                        item.quantity,
                        13,
                        LabPalette.Muted,
                        modifier = Modifier.widthIn(max = 112.dp)
                            .background(LabPalette.Background, CircleShape)
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun ExperimentResultsEditor(experiment: Experiment, records: ExperimentRecordStore) {
    RecordPanel("Results to record") {
        LabText(
            "Entries are saved on this device as you type.",
            13,
            LabPalette.Muted,
            modifier = Modifier.padding(vertical = 8.dp)
        )
        experiment.resultTables.forEach { table ->
            ResultTableEditor(experiment.id, table, records)
        }
    }
}

@Composable
private fun ResultTableEditor(experimentId: String, table: ExperimentResultTable, records: ExperimentRecordStore) {
    var rows by remember(experimentId, table.id, records) {
        mutableStateOf(records.results(experimentId, table))
    }
    fun save(updatedRows: List<Map<String, String>>) {
        rows = updatedRows
        records.saveResults(experimentId, table.id, updatedRows)
    }

    table.title?.let { SectionTitle(it, Modifier.padding(top = 8.dp, bottom = 8.dp)) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cellWidth = (maxWidth / table.columns.size).coerceIn(92.dp, 176.dp)
        Column(
            Modifier.clip(RoundedCornerShape(12.dp)).horizontalScroll(rememberScrollState())
                .width(cellWidth * table.columns.size)
        ) {
            Row(
                Modifier.fillMaxWidth().background(LabPalette.Berry),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (column in table.columns) {
                    val header = if (column.unit.isBlank()) column.label else "${column.label} (${column.unit})"
                    LabText(
                        header,
                        13,
                        Color.White,
                        bold = true,
                        modifier = Modifier.width(cellWidth).padding(horizontal = 8.dp, vertical = 10.dp)
                    )
                }
            }
            rows.forEachIndexed { rowIndex, row ->
                val rowLabel = row[table.columns.first().key].orEmpty().ifBlank { "Row ${rowIndex + 1}" }
                Row(Modifier.height(IntrinsicSize.Min)) {
                    for (column in table.columns) {
                        ResultCell(
                            value = row[column.key].orEmpty(),
                            label = "${column.label}, $rowLabel",
                            modifier = Modifier.width(cellWidth).fillMaxHeight(),
                            onChange = { value ->
                                val updated = rows.toMutableList()
                                updated[rowIndex] = updated[rowIndex] + (column.key to value)
                                save(updated)
                            }
                        )
                    }
                }
            }
        }
    }
    TextButton(onClick = { save(rows + listOf(emptyMap())) }) {
        LabText("Add row", 14, LabPalette.Berry, bold = true)
    }
}

@Composable
private fun ResultCell(value: String, label: String, modifier: Modifier, onChange: (String) -> Unit) {
    var focused by remember { mutableStateOf(false) }
    BasicTextField(
        value = value,
        onValueChange = onChange,
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = LabPalette.Ink),
        cursorBrush = SolidColor(LabPalette.Berry),
        modifier = modifier
            .onFocusChanged { focused = it.isFocused }
            .background(if (focused) LabPalette.Blush.copy(alpha = 0.35f) else LabPalette.Paper)
            .border(0.5.dp, if (focused) LabPalette.Berry else LabPalette.Blush)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .semantics { contentDescription = label },
        decorationBox = { input ->
            Box(Modifier.heightIn(min = 36.dp), contentAlignment = Alignment.CenterStart) { input() }
        }
    )
}

@Composable
private fun RecordPanel(title: String, content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = LabPalette.Paper,
        shadowElevation = 2.dp
    ) {
        Column(Modifier.padding(10.dp)) {
            SectionTitle(
                title,
                Modifier.fillMaxWidth()
                    .background(LabPalette.Blush.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            )
            content()
        }
    }
}
