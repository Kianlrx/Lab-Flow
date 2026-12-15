package com.example.labflow

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemClock
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds

@Composable
internal fun ProtocolStepContent(
    step: ProtocolStep,
    hasNext: Boolean,
    worksheet: ExperimentWorksheet,
    onOpenTool: (ProtocolTool) -> Unit
) {
    val diameter = with(LocalDensity.current) { maxOf(34.dp, 32.sp.toDp()) }
    Column(
        Modifier.fillMaxWidth().drawBehind {
            if (hasNext) {
                val x = diameter.toPx() / 2
                drawLine(
                    LabPalette.Berry.copy(alpha = 0.22f),
                    Offset(x, diameter.toPx() + 4.dp.toPx()),
                    Offset(x, size.height - 4.dp.toPx()),
                    strokeWidth = 2.dp.toPx()
                )
            }
        }.padding(bottom = if (hasNext) 20.dp else 0.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                Modifier.size(diameter).background(LabPalette.Berry, CircleShape)
                    .clearAndSetSemantics { contentDescription = "Step ${step.number}" },
                contentAlignment = Alignment.Center
            ) {
                LabText(step.number.toString(), 16, Color.White, bold = true)
            }
            LabText(step.instruction, 16, modifier = Modifier.padding(top = 5.dp))
        }
        step.tools.forEach { tool ->
            val saved = tool.target?.fixedRow?.let { worksheet.reading(tool, it) }
                ?: if (tool.target == null) worksheet.reading(tool, 0) else null
            OutlinedButton(
                onClick = { onOpenTool(tool) },
                modifier = Modifier.fillMaxWidth().padding(start = diameter + 12.dp, top = 8.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LabIcon(tool.kind.glyph, LabPalette.Berry, size = 21)
                    Column(Modifier.weight(1f)) {
                        LabText(tool.title, 14, LabPalette.Ink, bold = true)
                        val subtitle = when {
                            saved != null -> "Last saved · ${saved.latest} ${tool.unit}"
                            tool.durationSeconds != null -> "Countdown · ${clockText(tool.durationSeconds * 1_000L)}"
                            else -> tool.kind.action
                        }
                        if (subtitle != tool.title) LabText(subtitle, 12, LabPalette.Muted)
                    }
                }
            }
        }
    }
}

@Composable
internal fun ProtocolMeasurementDialog(
    tool: ProtocolTool,
    worksheet: ExperimentWorksheet,
    onClose: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onClose,
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { SectionTitle(tool.title) },
        text = {
            MeasurementControls(tool, worksheet, Modifier.verticalScroll(rememberScrollState()))
        },
        confirmButton = { TextButton(onClick = onClose) { LabText("Close", 14, LabPalette.Berry, bold = true) } },
        containerColor = LabPalette.Paper
    )
}

@Composable
internal fun StandaloneMeasurementScreen(kind: MeasurementKind, modifier: Modifier = Modifier) {
    val tool = remember(kind) { ProtocolTool(kind.name, kind, kind.action) }
    Box(
        modifier.verticalScroll(rememberScrollState()).padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        MeasurementControls(tool, null, Modifier.widthIn(max = 400.dp).fillMaxWidth())
    }
}

@Composable
private fun ToolDisplay(
    kind: MeasurementKind,
    elapsed: Long,
    current: Double?,
    peak: Double?,
    busy: Boolean
) {
    val (label, reading, caption) = when (kind) {
        MeasurementKind.Stopwatch, MeasurementKind.Countdown -> Triple(
            "Elapsed time", clockText(elapsed, fractions = true),
            if (!busy && elapsed > 0) "${measurementValue(elapsed / 1_000.0)} seconds"
            else "Minutes, seconds and hundredths"
        )
        MeasurementKind.Light -> Triple(
            "Ambient light", current?.let { measurementValue(it) } ?: "\u2014",
            if (busy && current == null) "Waiting for a reading" else "Illuminance in lux"
        )
        MeasurementKind.Acoustic -> Triple(
            if (busy) "Sound level" else "Peak level",
            (if (busy) current else peak)?.let { measurementValue(it) } ?: "\u2014",
            if (busy && peak != null) "Peak: ${measurementValue(peak)} dBFS" else "Relative microphone level in dBFS"
        )
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = LabPalette.Paper,
        shadowElevation = 2.dp
    ) {
        Column(
            Modifier.padding(horizontal = 12.dp, vertical = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            LabIcon(kind.glyph, LabPalette.Berry, size = 38)
            LabText(label, 17, LabPalette.Berry, bold = true, align = TextAlign.Center)
            BasicText(
                text = reading,
                modifier = Modifier.fillMaxWidth(),
                style = TextStyle(color = LabPalette.Ink, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 18.sp, maxFontSize = 46.sp)
            )
            LabText(caption, 15, LabPalette.Muted, align = TextAlign.Center)
        }
    }
}

@Composable
private fun MeasurementControls(
    tool: ProtocolTool,
    worksheet: ExperimentWorksheet?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val view = LocalView.current
    val table = worksheet?.table(tool)
    val choices = worksheet?.selectableRows(tool).orEmpty()
    var row by rememberSaveable(tool.id) { mutableStateOf(worksheet?.initialRow(tool) ?: 0) }
    var feedback by rememberSaveable(tool.id) { mutableStateOf<String?>(null) }
    var startedAt by rememberSaveable(tool.id) { mutableStateOf<Long?>(null) }
    var elapsed by rememberSaveable(tool.id) { mutableLongStateOf(0L) }
    var sensing by remember(tool.id) { mutableStateOf(false) }
    var current by rememberSaveable(tool.id) { mutableStateOf<Double?>(null) }
    var peak by rememberSaveable(tool.id) { mutableStateOf<Double?>(null) }
    var rationale by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var manualEntry by rememberSaveable { mutableStateOf(false) }
    var manualLux by rememberSaveable { mutableStateOf("") }

    val lightAvailable = remember(context) { context.hasLightSensor() }
    val microphoneAvailable = context.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)
    val activity = remember(context) { context.findActivity() }
    val duration = tool.durationSeconds?.times(1_000L)
    val isClock = tool.kind == MeasurementKind.Stopwatch || tool.kind == MeasurementKind.Countdown
    val busy = startedAt != null || sensing
    val saved = worksheet?.reading(tool, row)

    fun save(value: Double, timedOut: Boolean = false) {
        if (worksheet == null) return
        val record = worksheet.capture(tool, row, value)
        val quantity = "${record?.latest ?: measurementValue(value)} ${tool.unit}"
        feedback = when {
            record == null -> if (timedOut) "Time’s up · $quantity" else "Captured $quantity"
            record.sampleCount > 0 ->
                "Sample ${record.sampleCount} of ${tool.minimumSamples} saved · $quantity"
            tool.minimumSamples > 1 -> "Average saved to results · $quantity"
            timedOut -> "Time’s up · $quantity saved"
            tool.target?.columnKey != null -> "Saved to results · $quantity"
            else -> "Saved · $quantity"
        }
    }

    fun saveTime(millis: Long, timedOut: Boolean = false) {
        val divisor = if (tool.unit == "min") 60_000.0 else 1_000.0
        save(millis / divisor, timedOut)
    }

    LaunchedEffect(startedAt) {
        val start = startedAt ?: return@LaunchedEffect
        if (SystemClock.elapsedRealtime() < start) {
            startedAt = null
            elapsed = 0L
            return@LaunchedEffect
        }
        while (true) {
            val now = SystemClock.elapsedRealtime() - start
            elapsed = now
            if (duration != null && now >= duration) {
                elapsed = duration
                startedAt = null
                saveTime(duration, timedOut = true)
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                break
            }
            delay((if (duration == null) 50L else minOf(100L, duration - now)).milliseconds)
        }
    }

    LaunchedEffect(sensing, lifecycle, tool.kind) {
        if (!sensing) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            current = null
            peak = null
            val readings = if (tool.kind == MeasurementKind.Light) lightReadings(context)
                else acousticReadings(context)
            readings.catch { error ->
                feedback = if (tool.kind == MeasurementKind.Light) {
                    "Couldn’t read this device’s light sensor. Enter a lux reading manually."
                } else if (error is SecurityException) {
                    "Microphone access is needed to show the peak."
                } else {
                    "Couldn’t access the microphone. You can still measure resonance by ear."
                }
                sensing = false
            }.collect { value ->
                current = value
                if (value != null) peak = maxOf(peak ?: value, value)
            }
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            showSettings = false
            sensing = true
        } else {
            showSettings = activity?.shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO) == false
            feedback = "Microphone access was denied. You can still measure resonance by ear."
        }
    }

    val standalone = worksheet == null
    val actionModifier = if (standalone) Modifier.fillMaxWidth().heightIn(min = 54.dp) else Modifier
    val actionColors = if (standalone) {
        ButtonDefaults.buttonColors(containerColor = LabPalette.Berry, contentColor = Color.White)
    } else ButtonDefaults.buttonColors()
    Column(
        modifier,
        horizontalAlignment = if (standalone) Alignment.CenterHorizontally else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(if (standalone) 20.dp else 12.dp)
    ) {
        if (standalone) {
            ToolDisplay(tool.kind, elapsed, current, peak, busy)
        }
        if (table != null && choices.isNotEmpty()) {
            TargetEntryPicker(tool, table, worksheet, choices, row, enabled = !busy) {
                row = it
                feedback = null
            }
        }
        if (tool.minimumSamples > 1) {
            LabText("Record ${tool.minimumSamples} timings for this trial. LabFlow saves their average.", 13, LabPalette.Muted)
        }
        if (saved != null && feedback == null) {
            val label = if (saved.sampleCount > 0) {
                "Sample ${saved.sampleCount} of ${tool.minimumSamples}"
            } else if (tool.minimumSamples > 1) {
                "Last saved average"
            } else {
                "Last saved"
            }
            LabText("$label · ${saved.latest} ${tool.unit}", 13, LabPalette.Muted)
        }
        if (isClock) {
            val time = if (duration == null) elapsed else (duration - elapsed).coerceAtLeast(0)
            if (!standalone) LabText(clockText(time, fractions = duration == null), 34, bold = true)
            tool.intervalSeconds?.let { interval ->
                LabText("Reading interval · $interval s", 13, LabPalette.Muted)
            }
            val start = startedAt
            if (start == null) {
                Button(modifier = actionModifier, colors = actionColors, onClick = {
                    feedback = null
                    elapsed = 0L
                    startedAt = SystemClock.elapsedRealtime()
                }) { Text(if (standalone && elapsed > 0) "Start again" else "Start") }
            } else {
                val nextRow = choices.getOrNull(choices.indexOf(row) + 1)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, if (standalone) Alignment.CenterHorizontally else Alignment.Start)) {
                    if (tool.intervalSeconds != null && nextRow != null) {
                        OutlinedButton(onClick = {
                            saveTime(SystemClock.elapsedRealtime() - start)
                            row = nextRow
                        }) { LabText("Lap & next", 14, LabPalette.Berry, bold = true) }
                    }
                    Button(modifier = actionModifier, colors = actionColors, onClick = {
                        val measured = SystemClock.elapsedRealtime() - start
                        elapsed = duration?.let { minOf(it, measured) } ?: measured
                        startedAt = null
                        saveTime(elapsed, timedOut = duration != null && measured >= duration)
                    }) { Text(if (worksheet == null) "Stop" else "Stop & save") }
                }
            }
        } else if (tool.kind == MeasurementKind.Light) {
            if (lightAvailable) {
                if (!standalone) LabText(
                    current?.let { "${measurementValue(it)} lux" } ?: if (sensing) "Waiting for light reading…" else "— lux",
                    26,
                    bold = true
                )
                if (sensing) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, if (standalone) Alignment.CenterHorizontally else Alignment.Start)) {
                        Button(modifier = actionModifier, colors = actionColors, enabled = current != null, onClick = {
                            current?.let { save(it) }
                            sensing = false
                        }) { Text(if (worksheet == null) "Hold reading" else "Capture lux") }
                        TextButton(onClick = { sensing = false }) { LabText("Cancel", 14, LabPalette.Berry) }
                    }
                } else {
                    Button(modifier = actionModifier, colors = actionColors, onClick = {
                        feedback = null
                        manualEntry = false
                        sensing = true
                    }) { Text("Start reading") }
                }
            } else {
                LabText("This device doesn’t have an ambient light sensor.", 14, LabPalette.Muted)
            }
            if (worksheet != null && !sensing) {
                if (manualEntry || !lightAvailable) {
                    val manualValue = manualLux.trim().replace(',', '.').toDoubleOrNull()
                        ?.takeIf { it.isFinite() && it >= 0.0 }
                    OutlinedTextField(
                        value = manualLux,
                        onValueChange = { manualLux = it },
                        label = { LabText("Light reading (lux)", 14) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = LabPalette.Ink,
                            unfocusedTextColor = LabPalette.Ink
                        )
                    )
                    Button(enabled = manualValue != null, onClick = {
                        manualValue?.let { save(it) }
                    }) { Text("Save lux") }
                } else {
                    TextButton(onClick = {
                        manualEntry = true
                        manualLux = saved?.latest.orEmpty()
                    }) { LabText("Enter lux manually", 14, LabPalette.Berry) }
                }
            }
        } else {
            if (!standalone) LabText("Relative microphone level in dBFS. Use the peak to locate the loudest point.", 13, LabPalette.Muted)
            if (worksheet != null) {
                LabText("Measure the resonance length separately and enter it in Results.", 13, LabPalette.Muted)
            }
            if (!microphoneAvailable) {
                LabText("This device has no microphone available.", 14, LabPalette.Muted)
            } else if (sensing) {
                if (!standalone) LabText(current?.let { "${measurementValue(it)} dBFS" } ?: "Listening…", 25, bold = true)
                if (!standalone) peak?.let { LabText("Peak · ${measurementValue(it)} dBFS", 14, LabPalette.Muted) }
                Button(modifier = actionModifier, colors = actionColors, onClick = {
                    val measured = peak
                    sensing = false
                    if (measured == null) feedback = "No sound level was captured." else save(measured)
                }) { Text(if (worksheet == null) "Stop" else "Stop & save peak") }
            } else {
                Button(modifier = actionModifier, colors = actionColors, onClick = {
                    feedback = null
                    when {
                        context.canRecordMeasurementAudio() -> {
                            showSettings = false
                            sensing = true
                        }
                        showSettings -> context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri())
                        )
                        activity?.shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO) == true ->
                            rationale = true
                        else -> permission.launch(Manifest.permission.RECORD_AUDIO)
                    }
                }) {
                    Text(if (showSettings) "Microphone settings" else "Start listening")
                }
            }
        }
        feedback?.let {
            LabText(it, 14, LabPalette.Berry, bold = true, align = TextAlign.Center, modifier = Modifier.semantics {
                liveRegion = LiveRegionMode.Polite
            })
        }
    }

    if (rationale) {
        AlertDialog(
            onDismissRequest = { rationale = false },
            title = { SectionTitle("Allow microphone access?") },
            text = { LabText("LabFlow uses the microphone to show relative sound levels while you listen. It saves only the peak value.", 14) },
            confirmButton = {
                TextButton(onClick = {
                    rationale = false
                    permission.launch(Manifest.permission.RECORD_AUDIO)
                }) { LabText("Continue", 14, LabPalette.Berry, bold = true) }
            },
            dismissButton = { TextButton(onClick = { rationale = false }) { LabText("Not now", 14) } },
            containerColor = LabPalette.Paper
        )
    }
}

@Composable
private fun TargetEntryPicker(
    tool: ProtocolTool,
    table: ExperimentResultTable,
    worksheet: ExperimentWorksheet,
    choices: List<Int>,
    row: Int,
    enabled: Boolean,
    onSelect: (Int) -> Unit
) {
    val entries = worksheet.rows(table)
    val target = tool.target
    fun label(index: Int): String {
        val entry = entries[index]
        val name = table.titleColumn?.let { entry[it.key] }.orEmpty()
        if (name.isNotBlank()) return name
        val rowLabel = "${table.entryLabel} ${index + 1}"
        val detail = if (tool.intervalSeconds != null && target?.columnKey != null) {
            table.defaultRows.getOrNull(index)?.get(target.columnKey)?.let { "scheduled $it ${tool.unit}" }
        } else {
            table.columns.firstNotNullOfOrNull { column ->
                if (column.key == target?.columnKey || column.calculation != null) null
                else entry[column.key]?.takeIf(String::isNotBlank)?.let { value ->
                    "${column.label} $value ${column.unit}".trim()
                }
            }
        }
        return if (detail == null) rowLabel else "$rowLabel · $detail"
    }

    table.title?.let { LabText(it, 13, LabPalette.Muted) }
    val selectedLabel = label(row)
    if (choices.size == 1) {
        LabText(selectedLabel, 14, bold = true)
    } else {
        var expanded by remember { mutableStateOf(false) }
        Column {
            OutlinedButton(enabled = enabled, onClick = { expanded = true }) {
                LabText(selectedLabel, 14, LabPalette.Ink, bold = true)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                choices.forEach { index ->
                    DropdownMenuItem(text = { Text(label(index)) }, onClick = {
                        expanded = false
                        onSelect(index)
                    })
                }
            }
        }
    }
    val result = target?.columnKey?.let { entries[row][it] }
    if (!result.isNullOrBlank() && tool.intervalSeconds == null) {
        LabText("Current result · $result ${tool.unit}", 13, LabPalette.Muted)
    }
}

private fun clockText(millis: Long, fractions: Boolean = false): String {
    val seconds = if (fractions) millis / 1_000 else (millis + 999) / 1_000
    val whole = String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60)
    if (!fractions) return whole
    return whole + String.format(Locale.ROOT, ".%02d", millis / 10 % 100)
}

private val MeasurementKind.glyph: LabGlyph
    get() = when (this) {
        MeasurementKind.Stopwatch, MeasurementKind.Countdown -> LabGlyph.Timer
        MeasurementKind.Light -> LabGlyph.Sun
        MeasurementKind.Acoustic -> LabGlyph.Wave
    }

private fun Context.findActivity(): Activity? =
    generateSequence(this) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull()
