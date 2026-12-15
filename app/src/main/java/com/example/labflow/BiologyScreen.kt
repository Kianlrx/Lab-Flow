package com.example.labflow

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

internal fun biologyGroups(experiments: List<Experiment>): List<Pair<String, List<Experiment>>> {
    val byId = experiments.associateBy(Experiment::id)
    val assigned = biologyTopics.flatMap(BiologyTopic::experimentIds).toSet()
    val groups = biologyTopics.map { topic -> topic.title to topic.experimentIds.mapNotNull(byId::get) }
    return groups + ("Other experiments" to experiments.filter { it.id !in assigned })
}
