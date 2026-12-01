package com.example.labflow

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.labflow.ui.theme.LabFlowTheme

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
        val activeExperimentKey = "experiment_in_progress"
        setContent {
            LabFlowTheme(dynamicColor = false) {
                LabFlowApp(
                    initialExperimentInProgress = sessionPreferences.getBoolean(activeExperimentKey, true),
                    onExperimentChanged = { inProgress ->
                        sessionPreferences.edit().putBoolean(activeExperimentKey, inProgress).apply()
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
    Preparation("Pre-Experiment"),
    Execution("Guided Execution"),
    WrapUp("Experiment Wrap-Up"),
    Results("Results & Analysis"),
    Review("Results & Analysis"),
    Stopwatch("Stopwatch"),
    LightSensor("Light sensor"),
    AcousticPeak("Acoustic peak")
}

@Composable
private fun LabFlowApp(
    initialExperimentInProgress: Boolean = true,
    onExperimentChanged: (Boolean) -> Unit = {}
) {
    var backStack by rememberSaveable { mutableStateOf(arrayListOf(Screen.Home.name)) }
    var subject by rememberSaveable { mutableStateOf<String?>(null) }
    var showRestart by rememberSaveable { mutableStateOf(false) }
    var showCancel by rememberSaveable { mutableStateOf(false) }
    var experimentInProgress by rememberSaveable { mutableStateOf(initialExperimentInProgress) }
    val screen = Screen.valueOf(backStack.last())
    fun updateExperiment(inProgress: Boolean) {
        experimentInProgress = inProgress
        onExperimentChanged(inProgress)
    }
    fun open(destination: Screen) {
        if (screen == destination) return
        if (screen == Screen.Preparation && destination == Screen.Execution) updateExperiment(true)
        if (destination == Screen.Results) updateExperiment(false)
        backStack = ArrayList(backStack + destination.name)
    }
    fun selectTab(destination: Screen) {
        subject = null
        backStack = if (destination == Screen.Home) arrayListOf(Screen.Home.name)
        else arrayListOf(Screen.Home.name, destination.name)
    }
    fun goBack() {
        if (backStack.size > 1) backStack = ArrayList(backStack.dropLast(1))
    }

    BackHandler(enabled = backStack.size > 1) { goBack() }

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
            if (screen.browse) BrowseNavigation(screen, ::selectTab)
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
                experimentInProgress = experimentInProgress,
                onCancelExperiment = { showCancel = true }
            )
        } else {
            PlaceholderScreen(
                screen = screen,
                subject = subject,
                modifier = contentModifier,
                onOpen = ::open,
                onRestart = { showRestart = true }
            )
        }
    }

    if (showCancel) {
        AlertDialog(
            onDismissRequest = { showCancel = false },
            title = { Text("Cancel current experiment?") },
            text = { Text("This will discard your current session.") },
            confirmButton = {
                TextButton(onClick = {
                    updateExperiment(false)
                    showCancel = false
                }) { Text("Discard experiment", color = LabPalette.Berry) }
            },
            dismissButton = {
                TextButton(onClick = { showCancel = false }) { Text("Keep experiment") }
            }
        )
    }

    if (showRestart) {
        AlertDialog(
            onDismissRequest = { showRestart = false },
            title = { Text("Reset current experiment?") },
            text = { Text("All unsaved trial data for this session will be cleared.") },
            confirmButton = {
                TextButton(onClick = {
                    showRestart = false
                    val previous = backStack.dropLast(1)
                    backStack = if (previous.last() == Screen.Preparation.name) {
                        ArrayList(previous)
                    } else {
                        ArrayList(previous + Screen.Overview.name + Screen.Preparation.name)
                    }
                }) { Text("Reset") }
            },
            dismissButton = {
                TextButton(onClick = { showRestart = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun PlaceholderScreen(
    screen: Screen,
    subject: String?,
    modifier: Modifier,
    onOpen: (Screen) -> Unit,
    onRestart: () -> Unit
) {
    val next = when (screen) {
        Screen.Overview -> "Start" to Screen.Preparation
        Screen.Preparation -> "Start Experiment" to Screen.Execution
        Screen.Execution -> "Continue to wrap-up" to Screen.WrapUp
        Screen.WrapUp -> "Complete & Analyse" to Screen.Results
        else -> null
    }
    Box(modifier.padding(16.dp)) {
        if (screen.browse) {
            val title = if (screen == Screen.Practicals) subject ?: screen.title else screen.title
            LabText(title, 24, bold = true, modifier = Modifier.semantics { heading() })
        }
        if (next != null) {
            Column(
                Modifier.align(Alignment.BottomCenter),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (screen == Screen.Execution) {
                    TextButton(onClick = onRestart) { Text("Restart", color = LabPalette.Berry) }
                }
                Button(
                    onClick = { onOpen(next.second) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LabPalette.Pink,
                        contentColor = Color(0xFF1B1F20)
                    )
                ) {
                    Text(next.first, fontSize = 16.sp)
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

