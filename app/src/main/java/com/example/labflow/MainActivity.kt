package com.example.labflow

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.labflow.ui.theme.LabFlowTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.Theme_LabFlow)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )
        val sessionPreferences = getSharedPreferences("prototype_session", MODE_PRIVATE)
        val completionKey = "completed_experiments"
        val legacyProgressPrefix = "biology_experiment_"
        val initialCompletedExperiments = sessionPreferences.getStringSet(completionKey, null)?.toSet()
            ?: sessionPreferences.all.filter { (key, value) ->
                key.startsWith(legacyProgressPrefix) && value == "Completed"
            }.keys.map { it.removePrefix(legacyProgressPrefix) }.toSet()
        setContent {
            LabFlowTheme(dynamicColor = false) {
                LabFlowApp(
                    initialCompletedExperiments = initialCompletedExperiments,
                    onCompletionChanged = { completed ->
                        sessionPreferences.edit().putStringSet(completionKey, completed).apply()
                    }
                )
            }
        }
    }
}

internal enum class Screen(val title: String, val browse: Boolean = false) {
    Home("Home", true),
    Practicals("Experiments", true),
    Revision("Revision Hub", true),
    Profile("Profile & Settings", true),
    Overview("Experiment Overview"),
    Stopwatch("Stopwatch"),
    LightSensor("Light sensor"),
    AcousticPeak("Acoustic peak")
}

@Composable
private fun LabFlowApp(
    initialCompletedExperiments: Set<String> = emptySet(),
    onCompletionChanged: (Set<String>) -> Unit = {}
) {
    val context = LocalContext.current
    val records = remember(context) {
        ExperimentRecordStore(context.getSharedPreferences("experiment_records", Context.MODE_PRIVATE))
    }
    val reviewProgress = remember(context) {
        RevisionProgressStore(context.getSharedPreferences("revision_progress", Context.MODE_PRIVATE))
    }
    val assets = context.assets
    val experimentCatalog by produceState<Result<List<Experiment>>?>(null, assets) {
        value = withContext(Dispatchers.IO) { runCatching { loadExperiments(assets) } }
    }
    val screenStates = rememberSaveableStateHolder()
    var completedExperiments by remember { mutableStateOf(initialCompletedExperiments) }
    var selectedExperimentId by rememberSaveable { mutableStateOf<String?>(null) }
    var backStack by rememberSaveable { mutableStateOf(arrayListOf(Screen.Home.name)) }
    var subjectShortcut by rememberSaveable { mutableStateOf<String?>(null) }
    var searchRequested by remember { mutableStateOf(false) }
    val activeStack = backStack.filter { name -> Screen.entries.any { it.name == name } }
    val screen = Screen.valueOf(activeStack.lastOrNull() ?: Screen.Home.name)
    val previousScreen = activeStack.getOrNull(activeStack.lastIndex - 1)
    val fromPracticals = previousScreen == Screen.Practicals.name
    val fromRevision = previousScreen == Screen.Revision.name

    fun open(destination: Screen) {
        if (screen == destination) return
        backStack = ArrayList(activeStack + destination.name)
    }
    fun openExperiment(id: String) {
        selectedExperimentId = id
        open(Screen.Overview)
    }
    fun openCatalog(initialSubject: String?) {
        subjectShortcut = initialSubject
        screenStates.removeState(Screen.Practicals.name)
        open(Screen.Practicals)
    }
    fun goBack() {
        if (activeStack.size <= 1) return
        if (screen == Screen.Overview) {
            selectedExperimentId = null
        }
        backStack = ArrayList(activeStack.dropLast(1))
    }
    val selectTab: (Screen) -> Unit = { destination ->
        when {
            destination == Screen.Home -> {
                selectedExperimentId = null
                backStack = arrayListOf(Screen.Home.name)
            }
            destination == screen -> Unit
            screen == Screen.Overview && destination.name == previousScreen -> goBack()
            else -> {
                selectedExperimentId = null
                backStack = arrayListOf(Screen.Home.name, destination.name)
            }
        }
    }

    BackHandler(enabled = activeStack.size > 1) { goBack() }

    var reviewSize by rememberSaveable { mutableStateOf(0) }
    val reviewing = screen == Screen.Revision && reviewSize > 0
    Scaffold(
        containerColor = LabPalette.Background,
        topBar = {
            if (reviewing) {
                androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().background(LabPalette.Ink).statusBarsPadding())
            } else if (screen.browse) {
                BrowseHeader(
                    onHome = { selectTab(Screen.Home) },
                    onSearch = {
                        searchRequested = true
                        if (screen != Screen.Practicals) openCatalog(null)
                    },
                    onProfile = { open(Screen.Profile) }
                )
            } else {
                Row(
                    Modifier.fillMaxWidth().background(LabPalette.Ink)
                        .statusBarsPadding().padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = ::goBack) {
                        LabIcon(LabGlyph.Back, Color.White, description = "Back")
                    }
                    LabText(screen.title, 20, Color.White, bold = true, modifier = Modifier.semantics { heading() })
                }
            }
        },
        bottomBar = {
            if (screen.browse && !reviewing) BrowseNavigation(screen, selectTab)
        }
    ) { padding ->
        val contentModifier = Modifier.fillMaxSize().padding(padding)
        if (screen == Screen.Home) {
            HomeScreen(
                modifier = contentModifier,
                onSubject = ::openCatalog,
                onOpen = ::open,
                onOpenExperiment = ::openExperiment,
                completedExperiments = completedExperiments
            )
        } else if (screen == Screen.Practicals) {
            screenStates.SaveableStateProvider(Screen.Practicals.name) {
                PracticalsScreen(
                    catalog = experimentCatalog,
                    completedExperiments = completedExperiments,
                    records = records,
                    initialSubject = subjectShortcut,
                    searchRequested = searchRequested,
                    onSearchHandled = { searchRequested = false },
                    onOpen = ::openExperiment,
                    modifier = contentModifier
                )
            }
        } else if (screen == Screen.Revision) {
            screenStates.SaveableStateProvider(Screen.Revision.name) {
                RevisionHubScreen(
                    catalog = experimentCatalog,
                    completedExperiments = completedExperiments,
                    records = records,
                    progress = reviewProgress,
                    sessionSize = reviewSize,
                    onSessionSizeChange = { reviewSize = it },
                    onOpenExperiment = ::openExperiment,
                    modifier = contentModifier
                )
            }
        } else if (screen == Screen.Overview) {
            val experimentId = selectedExperimentId ?: "PHYS_07"
            ExperimentOverviewScreen(
                experiment = experimentCatalog?.getOrNull()?.firstOrNull { it.id == experimentId },
                records = records,
                catalogLoading = experimentCatalog == null,
                completed = experimentId in completedExperiments,
                backLabel = when {
                    fromPracticals -> "Back to experiments"
                    fromRevision -> "Back to revision hub"
                    else -> "Back to home"
                },
                onBack = ::goBack,
                onToggleCompleted = {
                    completedExperiments = if (experimentId in completedExperiments) {
                        completedExperiments - experimentId
                    } else {
                        completedExperiments + experimentId
                    }
                    onCompletionChanged(completedExperiments)
                },
                modifier = contentModifier
            )
        } else {
            when (screen) {
                Screen.Stopwatch -> StandaloneMeasurementScreen(MeasurementKind.Stopwatch, contentModifier)
                Screen.LightSensor -> StandaloneMeasurementScreen(MeasurementKind.Light, contentModifier)
                Screen.AcousticPeak -> StandaloneMeasurementScreen(MeasurementKind.Acoustic, contentModifier)
                else -> Box(contentModifier.padding(16.dp)) {
                    LabText(screen.title, 24, bold = true, modifier = Modifier.semantics { heading() })
                }
            }
        }
    }

}

@Preview(showBackground = true, widthDp = 412, heightDp = 892)
@Composable
private fun LabFlowPreview() {
    LabFlowTheme(dynamicColor = false) { LabFlowApp() }
}

@Preview
@Composable
private fun MicrophoneAccessPreview() {
    LabFlowTheme(dynamicColor = false) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Allow microphone access?") },
            text = { Text("Acoustic peak uses your microphone to measure sound levels.") },
            confirmButton = { TextButton(onClick = {}) { Text("Continue") } },
            dismissButton = { TextButton(onClick = {}) { Text("Not now") } }
        )
    }
}

@Preview
@Composable
private fun LightSensorUnavailablePreview() {
    LabFlowTheme(dynamicColor = false) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Light sensor unavailable") },
            text = { Text("This device doesn’t have an ambient light sensor.") },
            confirmButton = { TextButton(onClick = {}) { Text("OK") } }
        )
    }
}

