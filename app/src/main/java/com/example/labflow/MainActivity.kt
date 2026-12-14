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
import androidx.compose.foundation.lazy.rememberLazyListState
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
    Practicals("Practicals", true),
    Revision("Revision Hub", true),
    Search("Search", true),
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
    val assets = context.assets
    val experimentCatalog by produceState<Result<List<Experiment>>?>(null, assets) {
        value = withContext(Dispatchers.IO) { runCatching { loadExperiments(assets) } }
    }
    val biologyCatalog = remember(experimentCatalog) {
        experimentCatalog?.map { experiments -> experiments.filter { it.subject == "BIOLOGY" } }
    }
    val biologyListState = rememberLazyListState()
    var completedExperiments by remember { mutableStateOf(initialCompletedExperiments) }
    var selectedExperimentId by rememberSaveable { mutableStateOf<String?>(null) }
    var overviewExpanded by rememberSaveable { mutableStateOf(false) }
    var backStack by rememberSaveable { mutableStateOf(arrayListOf(Screen.Home.name)) }
    var subject by rememberSaveable { mutableStateOf<String?>(null) }
    val activeStack = backStack.filter { name -> Screen.entries.any { it.name == name } }
    val screen = Screen.valueOf(activeStack.lastOrNull() ?: Screen.Home.name)

    fun open(destination: Screen) {
        if (screen == destination) return
        backStack = ArrayList(activeStack + destination.name)
    }
    fun openExperiment(id: String) {
        selectedExperimentId = id
        overviewExpanded = id in completedExperiments
        open(Screen.Overview)
    }
    fun selectTab(destination: Screen) {
        if (screen != Screen.Overview || destination != Screen.Practicals) subject = null
        selectedExperimentId = null
        overviewExpanded = false
        backStack = if (destination == Screen.Home) arrayListOf(Screen.Home.name)
        else arrayListOf(Screen.Home.name, destination.name)
    }
    fun goBack() {
        if (activeStack.size <= 1) return
        if (screen == Screen.Overview) {
            selectedExperimentId = null
            overviewExpanded = false
        }
        backStack = ArrayList(activeStack.dropLast(1))
    }

    BackHandler(enabled = activeStack.size > 1) { goBack() }

    Scaffold(
        containerColor = LabPalette.Background,
        topBar = {
            if (screen.browse) {
                BrowseHeader(
                    onHome = { selectTab(Screen.Home) },
                    onSearch = { open(Screen.Search) },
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
            when {
                screen.browse -> BrowseNavigation(screen, ::selectTab)
                screen == Screen.Overview -> {
                    val activeTab = if (subject == "Biology") Screen.Practicals else Screen.Home
                    BrowseNavigation(activeTab, ::selectTab)
                }
            }
        }
    ) { padding ->
        val contentModifier = Modifier.fillMaxSize().padding(padding)
        if (screen == Screen.Home) {
            HomeScreen(
                modifier = contentModifier,
                onSubject = {
                    subject = it
                    open(Screen.Practicals)
                },
                onOpen = ::open,
                onOpenExperiment = ::openExperiment,
                completedExperiments = completedExperiments
            )
        } else if (screen == Screen.Practicals && subject == "Biology") {
            BiologyScreen(
                catalog = biologyCatalog,
                completedExperiments = completedExperiments,
                listState = biologyListState,
                onOpen = { openExperiment(it.id) },
                modifier = contentModifier
            )
        } else if (screen == Screen.Overview) {
            val experimentId = selectedExperimentId ?: "PHYS_07"
            ExperimentOverviewScreen(
                experiment = experimentCatalog?.getOrNull()?.firstOrNull { it.id == experimentId },
                records = records,
                catalogLoading = experimentCatalog == null,
                expanded = overviewExpanded,
                completed = experimentId in completedExperiments,
                onStart = { overviewExpanded = true },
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
        } else if (screen.browse) {
            Box(contentModifier.padding(16.dp)) {
                val title = if (screen == Screen.Practicals) subject ?: screen.title else screen.title
                LabText(title, 24, bold = true, modifier = Modifier.semantics { heading() })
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

