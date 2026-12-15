package com.example.labflow

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

@Composable
internal fun ApparatusChecklist(experiment: Experiment, records: ExperimentRecordStore) {
    var checkedItems by remember(experiment.id, records) {
        mutableStateOf(records.checkedApparatus(experiment.id))
    }
    val total = experiment.apparatus.size
    val ready = experiment.apparatus.count { it.name in checkedItems }
    RecordPanel("Apparatus and materials") {
        LabText("$ready of $total ready", 14, LabPalette.Berry, bold = true)
        androidx.compose.material3.LinearProgressIndicator(
            progress = { ready.toFloat() / total.coerceAtLeast(1) },
            modifier = Modifier.fillMaxWidth(),
            color = LabPalette.Berry,
            trackColor = LabPalette.Blush
        )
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
internal fun ExperimentResultsEditor(
    experiment: Experiment,
    records: ExperimentRecordStore,
    worksheet: ExperimentWorksheet
) {
    RecordPanel("Results to record") {
        LabText(
            "Entries are saved on this device as you type.",
            13,
            LabPalette.Muted,
            modifier = Modifier.padding(vertical = 8.dp)
        )
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            experiment.resultTables.forEach { table ->
                key(table.id) { ResultTableEditor(experiment.id, table, records, worksheet) }
            }
        }
    }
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
