package com.example.labflow

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

private data class BiologyTopic(val title: String, val experimentIds: List<String>)

private val biologyTopics = listOf(
    BiologyTopic("Food tests", listOf("BIO_01", "BIO_03", "BIO_04", "BIO_02")),
    BiologyTopic("Microscopy and cell structure", listOf("BIO_09", "BIO_11", "BIO_10")),
    BiologyTopic("Osmosis", listOf("BIO_18")),
    BiologyTopic("Enzyme activity", listOf("BIO_14", "BIO_13", "BIO_12", "BIO_15")),
    BiologyTopic("Photosynthesis", listOf("BIO_16")),
    BiologyTopic("Respiration", listOf("BIO_17", "BIO_22")),
    BiologyTopic("DNA extraction", listOf("BIO_19")),
    BiologyTopic("Microbiology", listOf("BIO_20")),
    BiologyTopic("Plant biology and germination", listOf("BIO_24", "BIO_21", "BIO_23")),
    BiologyTopic("Ecology and fieldwork", listOf("BIO_05", "BIO_06", "BIO_07", "BIO_08"))
)

@Composable
internal fun BiologyScreen(
    catalog: Result<List<Experiment>>?,
    completedExperiments: Set<String>,
    listState: LazyListState,
    onOpen: (Experiment) -> Unit,
    modifier: Modifier = Modifier
) {
    val experiments = catalog?.getOrNull().orEmpty()
    val topics = remember(experiments) {
        val byId = experiments.associateBy(Experiment::id)
        val assigned = biologyTopics.flatMap(BiologyTopic::experimentIds).toSet()
        val groups = biologyTopics.map { topic -> topic.title to topic.experimentIds.mapNotNull(byId::get) }
        groups + ("Other practicals" to experiments.filter { it.id !in assigned })
    }

    LazyColumn(
        modifier = modifier,
        state = listState,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item("biology") {
            LabText("Biology", 24, bold = true, modifier = Modifier.semantics { heading() })
        }
        if (experiments.isEmpty()) {
            item("catalog-status") {
                val message = when {
                    catalog == null -> "Loading biology practicals…"
                    catalog.isFailure -> "Biology practicals couldn’t be loaded."
                    else -> "No biology practicals available."
                }
                LabText(message, 14, LabPalette.Muted)
            }
        }
        for ((title, practicals) in topics) {
            if (practicals.isEmpty()) continue
            item(title) {
                Row(
                    modifier = Modifier.padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.width(4.dp).height(20.dp).background(LabPalette.Pink, CircleShape))
                    SectionTitle(title)
                }
            }
            items(practicals, key = Experiment::id) { experiment ->
                ExperimentCard(
                    name = experiment.name,
                    subtitle = experiment.level,
                    completed = experiment.id in completedExperiments,
                    onClick = { onOpen(experiment) }
                )
            }
        }
    }
}
