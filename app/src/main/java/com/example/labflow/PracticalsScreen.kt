package com.example.labflow

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.labflow.ui.theme.ForestGreen
import com.example.labflow.ui.theme.OxbloodRed
import com.example.labflow.ui.theme.OxfordBlue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class CompletionFilter(val label: String) {
    All("Any status"),
    Todo("To do"),
    InProgress("In progress"),
    Completed("Completed");

    fun includes(completed: Boolean, inProgress: Boolean): Boolean = when (this) {
        All -> true
        Todo -> !completed
        InProgress -> !completed && inProgress
        Completed -> completed
    }
}

@Composable
internal fun PracticalsScreen(
    catalog: Result<List<Experiment>>?,
    completedExperiments: Set<String>,
    records: ExperimentRecordStore,
    initialSubject: String?,
    searchRequested: Boolean,
    onSearchHandled: () -> Unit,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var subject by rememberSaveable { mutableStateOf(initialSubject?.uppercase()) }
    var query by rememberSaveable { mutableStateOf("") }
    var completion by rememberSaveable { mutableStateOf(CompletionFilter.All) }
    val listState = rememberLazyListState()
    val searchFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(searchRequested) {
        if (searchRequested) {
            searchFocus.requestFocus()
            keyboard?.show()
            onSearchHandled()
        }
    }

    val experiments = catalog?.getOrNull().orEmpty()
    val subjects = remember(experiments) { experiments.groupBy(Experiment::subject).toSortedMap() }
    val savedWork by produceState<Map<String, SavedExperimentWork>?>(null, experiments, records, completedExperiments) {
        value = withContext(Dispatchers.IO) {
            buildMap {
                experiments.forEach { experiment ->
                    if (experiment.id !in completedExperiments) {
                        records.savedWork(experiment)?.let { put(experiment.id, it) }
                    }
                }
            }
        }
    }

    Column(modifier.imePadding()) {
        Column(
            Modifier.fillMaxWidth().background(LabPalette.Background).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LabText("Experiments", 24, bold = true, modifier = Modifier.semantics { heading() })
            OutlinedTextField(
                value = query,
                onValueChange = {
                    query = it
                    listState.requestScrollToItem(0)
                },
                modifier = Modifier.fillMaxWidth().focusRequester(searchFocus),
                label = { LabText("Search experiments", 14) },
                leadingIcon = { LabIcon(LabGlyph.Search, LabPalette.Muted, size = 20) },
                trailingIcon = if (query.isBlank()) null else {
                    {
                        TextButton(onClick = {
                            query = ""
                            listState.requestScrollToItem(0)
                        }) { LabText("Clear", 13, LabPalette.Berry, bold = true) }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = LabPalette.Berry)
            )
        }

        if (listState.canScrollBackward) {
            androidx.compose.material3.HorizontalDivider(color = LabPalette.Muted.copy(alpha = 0.18f))
        }
        val work = savedWork
        val status = when {
            catalog?.isFailure == true -> "Experiments couldn’t be loaded."
            catalog == null || work == null -> "Loading experiments…"
            experiments.isEmpty() -> "No experiments available."
            else -> null
        }
        if (status != null || work == null) {
            LabText(status.orEmpty(), 14, LabPalette.Muted, modifier = Modifier.padding(16.dp))
            return@Column
        }

        val visible = remember(subject, query, completion, experiments, completedExperiments, work) {
            val words = query.trim().split(Regex("\\s+")).filter(String::isNotBlank)
            experiments.filter { experiment ->
                (subject == null || experiment.subject == subject) &&
                    completion.includes(experiment.id in completedExperiments, experiment.id in work) &&
                    words.all { word ->
                        experiment.name.contains(word, ignoreCase = true) ||
                            experiment.aim.contains(word, ignoreCase = true) ||
                            experiment.subject.contains(word, ignoreCase = true) ||
                            experiment.unit.contains(word, ignoreCase = true)
                    }
            }
        }
        val sections = remember(visible, subject) {
            when (subject) {
                "BIOLOGY" -> biologyGroups(visible)
                null -> visible.groupBy(Experiment::subject).toSortedMap()
                    .map { (name, group) -> subjectLabel(name) to group }
                else -> visible.groupBy { experiment ->
                    experiment.unit.substringAfter(": ").removeSuffix(" (Syllabus Demonstration)")
                        .ifBlank { "Other experiments" }
                }.toList()
            }
        }
        val resumable = if (query.isBlank() && completion == CompletionFilter.All) {
            visible.filter { it.id in work }
        } else {
            emptyList()
        }

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item("subject-progress") {
                if (query.isBlank()) {
                    SubjectProgress(subjects, completedExperiments, subject) { subject = it }
                } else {
                    CatalogFilters(
                        options = listOf(null) + subjects.keys,
                        selected = subject,
                        label = { it?.let(::subjectLabel) ?: "All subjects" },
                        onSelect = { subject = it }
                    )
                }
            }
            item("filters") {
                CatalogFilters(CompletionFilter.entries, completion, CompletionFilter::label) {
                    completion = it
                }
            }
            if (resumable.isNotEmpty()) {
                item("continue") {
                    CatalogHeading("Continue working") {
                        if (resumable.size > 2) {
                            TextButton(onClick = { completion = CompletionFilter.InProgress }) {
                                LabText("See all", 13, LabPalette.Berry, bold = true)
                            }
                        }
                    }
                }
                items(resumable.take(2), key = { "continue-${it.id}" }) { experiment ->
                    ExperimentCard(
                        name = experiment.name,
                        subtitle = subjectLabel(experiment.subject),
                        completed = false,
                        onClick = { onOpen(experiment.id) }
                    )
                }
            }
            item("results") {
                CatalogHeading(subject?.let { "${subjectLabel(it)} experiments" } ?: "Experiment catalog") {
                    val noun = if (visible.size == 1) "experiment" else "experiments"
                    LabText("${visible.size} $noun", 13, LabPalette.Muted)
                }
            }
            if (visible.isEmpty()) {
                item("empty") {
                    LabText("No experiments match your search and filters.", 14, LabPalette.Muted)
                    TextButton(onClick = {
                        subject = null
                        query = ""
                        completion = CompletionFilter.All
                        listState.requestScrollToItem(0)
                    }) { LabText("Clear filters", 14, LabPalette.Berry, bold = true) }
                }
            }
            for ((title, practicals) in sections) {
                if (practicals.isEmpty()) continue
                item("section-$title") {
                    val accent = when (practicals.first().subject) {
                        "BIOLOGY" -> OxbloodRed
                        "CHEMISTRY" -> ForestGreen
                        "PHYSICS" -> OxfordBlue
                        else -> LabPalette.Accent
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(width = 4.dp, height = 20.dp).background(accent, CircleShape))
                        LabText(title, 16, LabPalette.Berry, bold = true, modifier = Modifier.semantics { heading() })
                    }
                }
                items(practicals, key = Experiment::id) { experiment ->
                    CatalogExperimentCard(
                        experiment, subject, experiment.id in completedExperiments, onOpen
                    )
                }
            }
        }
    }
}

@Composable
private fun SubjectProgress(
    subjects: Map<String, List<Experiment>>,
    completedExperiments: Set<String>,
    subject: String?,
    onSelect: (String?) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        CatalogHeading("Subject progress") {
            if (subject != null) {
                TextButton(onClick = { onSelect(null) }) { LabText("All subjects", 13, LabPalette.Berry, bold = true) }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            subjects.forEach { (name, group) ->
                val selected = subject == name
                val count = group.count { it.id in completedExperiments }
                val shape = RoundedCornerShape(16.dp)
                Surface(
                    modifier = Modifier.weight(1f).fillMaxHeight().clip(shape).selectable(selected, role = Role.RadioButton) {
                        onSelect(name)
                    },
                    shape = shape,
                    color = if (selected) LabPalette.Blush else LabPalette.Paper,
                    border = BorderStroke(1.dp, if (selected) LabPalette.Berry else LabPalette.Blush)
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.SpaceBetween) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            LabText(subjectLabel(name), 14, bold = true)
                            LabText("$count of ${group.size} complete", 12, LabPalette.Muted)
                        }
                        LinearProgressIndicator(
                            progress = { count.toFloat() / group.size },
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp).clearAndSetSemantics {},
                            color = LabPalette.Berry,
                            trackColor = LabPalette.Incomplete,
                            drawStopIndicator = {}
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun <T> CatalogFilters(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    val colors = FilterChipDefaults.filterChipColors(
        containerColor = LabPalette.Paper,
        labelColor = LabPalette.Ink,
        selectedContainerColor = LabPalette.Blush,
        selectedLabelColor = LabPalette.Ink
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            FilterChip(
                selected = option == selected,
                onClick = { onSelect(option) },
                label = { LabText(label(option), 13) },
                colors = colors
            )
        }
    }
}

@Composable
private fun CatalogHeading(title: String, action: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SectionTitle(title, Modifier.weight(1f))
        action()
    }
}

@Composable
private fun CatalogExperimentCard(
    experiment: Experiment,
    selectedSubject: String?,
    completed: Boolean,
    onOpen: (String) -> Unit
) {
    val level = experiment.level.label
    ExperimentCard(
        name = experiment.name,
        subtitle = if (selectedSubject == null) "${subjectLabel(experiment.subject)} · $level" else level,
        completed = completed,
        aim = experiment.aim,
        onClick = { onOpen(experiment.id) }
    )
}
