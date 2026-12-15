package com.example.labflow

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Alignment
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.util.Date
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private data class LoadedRevision(val cards: List<RevisionCard>, val schedules: Map<String, ReviewSchedule>)

@Composable
internal fun RevisionHubScreen(
    catalog: Result<List<Experiment>>?,
    completedExperiments: Set<String>,
    records: ExperimentRecordStore,
    progress: RevisionProgressStore,
    sessionSize: Int,
    onSessionSizeChange: (Int) -> Unit,
    onOpenExperiment: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val experiments = remember(catalog, completedExperiments) {
        catalog?.getOrNull().orEmpty().filter { it.id in completedExperiments }
    }
    var revision by remember(experiments, records, progress) { mutableStateOf<LoadedRevision?>(null) }
    LaunchedEffect(experiments, records, progress) {
        revision = withContext(Dispatchers.IO) {
            val cards = revisionCards(experiments, records)
            LoadedRevision(cards, progress.schedules(cards.map(RevisionCard::id)))
        }
    }

    var subject by rememberSaveable { mutableStateOf<String?>(null) }
    var summaryId by rememberSaveable { mutableStateOf<String?>(null) }
    var queue by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var revealedCardId by rememberSaveable { mutableStateOf<String?>(null) }

    fun closeSession() {
        onSessionSizeChange(0)
        queue = arrayListOf()
        revealedCardId = null
    }

    val summary = experiments.firstOrNull { it.id == summaryId }
    BackHandler(enabled = sessionSize > 0 || summary != null) {
        if (sessionSize > 0) closeSession() else summaryId = null
    }

    val loaded = revision
    val status = when {
        catalog == null -> "Loading experiments…"
        catalog.isFailure -> "Experiments couldn’t be loaded."
        experiments.isEmpty() -> "Mark an experiment as complete to add it to your revision hub."
        loaded == null -> "Preparing your review cards…"
        else -> null
    }
    if (status != null || loaded == null) {
        LazyColumn(modifier, contentPadding = revisionPadding, verticalArrangement = revisionSpacing) {
            item { SectionTitle("Revision Hub") }
            item { LabText(status.orEmpty(), 15, LabPalette.Muted) }
        }
        return
    }

    val availableSubjects = remember(experiments) { experiments.map(Experiment::subject).distinct().sorted() }
    val selectedSubject = subject?.takeIf(availableSubjects::contains)
    val visibleExperiments = remember(experiments, selectedSubject) {
        experiments.filter { selectedSubject == null || it.subject == selectedSubject }
    }
    val visibleCards = remember(loaded.cards, selectedSubject) {
        loaded.cards.filter { selectedSubject == null || it.experiment.subject == selectedSubject }
    }
    val schedules = loaded.schedules
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(schedules) {
        while (true) {
            val current = System.currentTimeMillis()
            now = current
            val nextDue = schedules.values.asSequence().map(ReviewSchedule::dueAt)
                .filter { it > current }.minOrNull()
            delay((nextDue?.minus(current)?.coerceIn(1L, 60_000L) ?: 60_000L).milliseconds)
        }
    }

    val activeCards = remember(loaded.cards, queue) {
        val byId = loaded.cards.associateBy(RevisionCard::id)
        queue.mapNotNull(byId::get)
    }
    if (sessionSize > 0) {
        val card = activeCards.firstOrNull()
        if (card == null) {
            LazyColumn(modifier, contentPadding = revisionPadding, verticalArrangement = revisionSpacing) {
                item { SectionTitle("Review complete") }
                item { LabText("Your next reviews are scheduled.", 15, LabPalette.Muted) }
                item { RevisionAction("Back to revision hub", ::closeSession) }
            }
        } else {
            key(card.id) {
                ReviewCardPage(
                    card = card,
                    position = sessionSize - activeCards.size + 1,
                    total = sessionSize,
                    revealed = revealedCardId == card.id,
                    schedule = schedules[card.id],
                    now = now,
                    onReveal = { if (card.id in queue) revealedCardId = card.id },
                    onEnd = ::closeSession,
                    onRate = { rating ->
                        if (revealedCardId == card.id && card.id in queue) {
                            val schedule = planReview(schedules[card.id], rating, System.currentTimeMillis()).schedule
                            progress.save(card.id, schedule)
                            revision = loaded.copy(schedules = schedules + (card.id to schedule))
                            queue = ArrayList(queue.dropWhile { it != card.id }.drop(1))
                            revealedCardId = null
                        }
                    },
                    modifier = modifier
                )
            }
        }
    } else if (summary != null) {
        StudySummaryPage(
            experiment = summary,
            onBack = { summaryId = null },
            onOpen = { onOpenExperiment(summary.id) },
            modifier = modifier
        )
    } else {
        val visibleIds = remember(visibleCards) { visibleCards.map(RevisionCard::id) }
        val batch = remember(visibleIds, schedules, now) { reviewBatch(visibleIds, schedules, now) }
        val newCount = visibleIds.count { it !in schedules }
        val dueCount = visibleIds.count { id -> schedules[id]?.dueAt?.let { it <= now } == true }
        val nextDue = visibleIds.asSequence().mapNotNull { schedules[it]?.dueAt }.filter { it > now }.minOrNull()
        LazyColumn(modifier, contentPadding = revisionPadding, verticalArrangement = revisionSpacing) {
            item { SectionTitle("Revision Hub") }
            if (availableSubjects.size > 1) {
                item {
                    val colors = FilterChipDefaults.filterChipColors(
                        containerColor = LabPalette.Paper,
                        labelColor = LabPalette.Ink,
                        selectedContainerColor = LabPalette.Blush,
                        selectedLabelColor = LabPalette.Ink
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            colors = colors,
                            selected = selectedSubject == null,
                            onClick = { subject = null },
                            label = { LabText("All subjects", 13) }
                        )
                        availableSubjects.forEach { name ->
                            FilterChip(
                                colors = colors,
                                selected = selectedSubject == name,
                                onClick = { subject = name },
                                label = { LabText(subjectLabel(name), 13) }
                            )
                        }
                    }
                }
            }
            item {
                RevisionPanel("Today's review") {
                    LabText("$dueCount due · $newCount new", 16, LabPalette.Berry, bold = true)
                    if (batch.isNotEmpty()) {
                        LabText("Reveal each answer, then rate your recall to schedule the next review.", 14, LabPalette.Muted)
                        val cardWord = if (batch.size == 1) "card" else "cards"
                        RevisionAction("Review ${batch.size} $cardWord", onClick = {
                            val next = reviewBatch(visibleIds, schedules, System.currentTimeMillis())
                            if (next.isNotEmpty()) {
                                queue = ArrayList(next)
                                onSessionSizeChange(next.size)
                                revealedCardId = null
                            }
                        })
                    } else {
                        LabText("You’re caught up.", 15, bold = true)
                        nextDue?.let {
                            val next = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it))
                            LabText("Next review: $next", 14, LabPalette.Muted)
                        }
                    }
                }
            }
            item { SectionTitle("Study summaries") }
            items(visibleExperiments, key = Experiment::id) { experiment ->
                Surface(
                    onClick = { summaryId = experiment.id },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = LabPalette.Paper,
                    border = BorderStroke(1.dp, LabPalette.Blush)
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        LabText(experiment.name, 16, bold = true)
                        LabText(subjectLabel(experiment.subject), 13, LabPalette.Muted)
                    }
                }
            }
        }
    }
}

@Composable
private fun StudySummaryPage(
    experiment: Experiment,
    onBack: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier
) {
    LazyColumn(modifier, contentPadding = revisionPadding, verticalArrangement = revisionSpacing) {
        item { RevisionBack("Back to revision hub", onBack) }
        item { SectionTitle(experiment.name) }
        item {
            RevisionPanel("Study summary") {
                experiment.revision.summary.forEachIndexed { index, section ->
                    if (index > 0) HorizontalDivider(color = LabPalette.Blush)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LabText(section.title, 15, LabPalette.Berry, bold = true)
                        section.paragraphs.forEach { LabText(it, 15) }
                    }
                }
            }
        }
        item { RevisionAction("Open full experiment", onOpen) }
    }
}

@Composable
private fun ReviewCardPage(
    card: RevisionCard,
    position: Int,
    total: Int,
    revealed: Boolean,
    schedule: ReviewSchedule?,
    now: Long,
    onReveal: () -> Unit,
    onEnd: () -> Unit,
    onRate: (ReviewRating) -> Unit,
    modifier: Modifier
) {
    BoxWithConstraints(modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight.coerceAtLeast(480.dp)),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                RevisionBack("End review", onEnd)
                LabText("Card $position of $total", 14, LabPalette.Muted, bold = true)
            }
            LinearProgressIndicator(
                progress = { position.toFloat() / total },
                modifier = Modifier.fillMaxWidth(),
                color = LabPalette.Berry, trackColor = LabPalette.Blush
            )
            Surface(
                modifier = Modifier.fillMaxWidth().weight(1f).heightIn(min = 220.dp),
                shape = RoundedCornerShape(24.dp),
                color = LabPalette.Paper,
                border = BorderStroke(1.dp, LabPalette.Blush)
            ) {
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    LabText(subjectLabel(card.experiment.subject), 14, LabPalette.Berry, bold = true)
                    LabText(card.experiment.name, 16, LabPalette.Muted, align = TextAlign.Center)
                    LabText(card.question.question, 22, bold = true, align = TextAlign.Center)
                    AnimatedVisibility(visible = revealed) {
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            HorizontalDivider(color = LabPalette.Blush)
                            LabText("Answer", 14, LabPalette.Berry, bold = true)
                            card.question.answer.forEach { answer ->
                                LabText(reviewLabel(answer), 17)
                            }
                        }
                    }
                }
            }
            if (revealed) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LabText("How well did you remember?", 15, bold = true)
                    ReviewRating.entries.chunked(2).forEach { ratings ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ratings.forEach { rating ->
                                val interval = planReview(schedule, rating, now).intervalLabel
                                val tint = when (rating) {
                                    ReviewRating.AGAIN -> Color(0xFFF6DEDC)
                                    ReviewRating.HARD -> Color(0xFFF9EACB)
                                    ReviewRating.GOOD -> Color(0xFFDCEDE1)
                                    ReviewRating.EASY -> Color(0xFFDDEAF7)
                                }
                                OutlinedButton(
                                    onClick = { onRate(rating) },
                                    modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(containerColor = tint),
                                    border = null
                                ) {
                                    Column {
                                        LabText(
                                            rating.label, 15, LabPalette.Berry, bold = true,
                                            modifier = Modifier.fillMaxWidth(), align = TextAlign.Center
                                        )
                                        LabText(
                                            interval, 13, LabPalette.Muted,
                                            modifier = Modifier.fillMaxWidth(), align = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                RevisionAction("Show answer", onReveal)
            }
        }
    }
}

@Composable
private fun RevisionPanel(title: String, content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = LabPalette.Paper,
        border = BorderStroke(1.dp, LabPalette.Blush)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionTitle(title)
            content()
        }
    }
}

@Composable
private fun RevisionAction(label: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        colors = ButtonDefaults.buttonColors(containerColor = LabPalette.Berry, contentColor = Color.White)
    ) {
        LabText(label, 16, Color.White, bold = true, align = TextAlign.Center)
    }
}

@Composable
private fun RevisionBack(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)) {
        LabText(label, 14, LabPalette.Berry, bold = true)
    }
}

internal fun subjectLabel(subject: String): String = subject.lowercase().replaceFirstChar(Char::uppercaseChar)

private val revisionPadding = PaddingValues(horizontal = 16.dp, vertical = 20.dp)
private val revisionSpacing = Arrangement.spacedBy(14.dp)
