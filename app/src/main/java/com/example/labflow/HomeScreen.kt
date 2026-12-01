package com.example.labflow

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal object LabPalette {
    val Background = Color(0xFFFCF4F4)
    val Ink = Color(0xFF1B1F20)
    val Slate = Color(0xFF2E323E)
    val Pink = Color(0xFFEA5D8A)
    val Blush = Color(0xFFFFD6D7)
    val Berry = Color(0xFF89003D)
    val Paper = Color(0xFFFEFDFD)
    val Muted = Color(0xFF505563)
}

@Composable
internal fun BrowseHeader(onHome: () -> Unit, onSearch: () -> Unit, onProfile: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp))
            .background(LabPalette.Ink)
            .statusBarsPadding()
            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            Modifier.clip(RoundedCornerShape(12.dp))
                .clickable(onClickLabel = "Go to Home", role = Role.Button, onClick = onHome)
                .heightIn(min = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(painterResource(R.drawable.labflow_header_logo), null, Modifier.size(28.dp))
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = Color.White)) { append("Lab") }
                    withStyle(SpanStyle(color = LabPalette.Pink)) { append("Flow") }
                },
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
        Spacer(Modifier.weight(1f))
        HeaderAction(LabGlyph.Search, "Search", onSearch)
        HeaderAction(LabGlyph.Profile, "Profile and settings", onProfile)
    }
}

@Composable
private fun HeaderAction(glyph: LabGlyph, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(LabPalette.Slate)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        LabIcon(glyph, LabPalette.Blush, description = label)
    }
}

@Composable
internal fun BrowseNavigation(screen: Screen, onSelect: (Screen) -> Unit) {
    val tabs = listOf(
        Screen.Home to LabGlyph.Home,
        Screen.Practicals to LabGlyph.Flask,
        Screen.Revision to LabGlyph.History
    )
    Box(
        Modifier.fillMaxWidth().background(LabPalette.Background).navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Surface(color = LabPalette.Ink, shape = CircleShape, shadowElevation = 8.dp) {
            Row(
                Modifier.fillMaxWidth().selectableGroup().padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for ((tab, glyph) in tabs) {
                    val selected = screen == tab
                    Column(
                        Modifier.weight(1f).clip(CircleShape)
                            .selectable(selected, role = Role.Tab, onClick = { onSelect(tab) })
                            .padding(vertical = 3.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            Modifier.size(width = 60.dp, height = 32.dp).clip(CircleShape)
                                .background(if (selected) LabPalette.Pink else Color.Transparent),
                            contentAlignment = Alignment.Center
                        ) {
                            LabIcon(glyph, if (selected) LabPalette.Ink else LabPalette.Blush, size = 20)
                        }
                        LabText(
                            tab.title, 12, if (selected) Color.White else LabPalette.Blush,
                            bold = selected, align = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun HomeScreen(
    modifier: Modifier = Modifier,
    onSubject: (String) -> Unit,
    onOpen: (Screen) -> Unit,
    experimentInProgress: Boolean,
    onCancelExperiment: () -> Unit,
    showCompletedSample: Boolean = true
) {
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        if (experimentInProgress) {
            ResumeCard(onResume = { onOpen(Screen.Execution) }, onCancel = onCancelExperiment)
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionTitle("Subjects")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SubjectCard("Biology", 24, LabGlyph.Leaf, LabPalette.Blush, LabPalette.Ink, LabPalette.Berry, Modifier.weight(1f), onSubject)
                SubjectCard("Chemistry", 28, LabGlyph.Flask, LabPalette.Pink, LabPalette.Ink, LabPalette.Ink, Modifier.weight(1f), onSubject)
                SubjectCard("Physics", 24, LabGlyph.Atom, LabPalette.Ink, Color.White, LabPalette.Pink, Modifier.weight(1f), onSubject)
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionTitle("Lab tools")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ToolCard(Screen.Stopwatch, LabGlyph.Timer, Modifier.weight(1f), onOpen)
                ToolCard(Screen.LightSensor, LabGlyph.Sun, Modifier.weight(1f), onOpen)
                ToolCard(Screen.AcousticPeak, LabGlyph.Wave, Modifier.weight(1f), onOpen)
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionTitle("Recent experiments", Modifier.weight(1f))
                if (experimentInProgress || showCompletedSample) {
                    Box(
                        Modifier.clip(RoundedCornerShape(12.dp))
                            .clickable(role = Role.Button) { onOpen(Screen.Revision) }
                            .heightIn(min = 48.dp).padding(start = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        LabText("See all", 14, LabPalette.Berry, bold = true)
                    }
                }
            }
            if (experimentInProgress) {
                RecentCard("Simple Pendulum", "Physics", completed = false) { onOpen(Screen.Overview) }
            }
            if (showCompletedSample) {
                RecentCard("Acid-Base Titration", "Chemistry", completed = true) { onOpen(Screen.Review) }
            }
            if (!experimentInProgress && !showCompletedSample) {
                LabText("No recent experiments yet.", 14, LabPalette.Muted)
            }
        }
    }
}

@Composable
private fun ResumeCard(onResume: () -> Unit, onCancel: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(LabPalette.Slate)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            LabText("CONTINUE · STEP 3 OF 6", 12, LabPalette.Blush, bold = true, modifier = Modifier.weight(1f))
            LabText("Physics", 12, LabPalette.Blush, bold = true)
        }
        LabText("Simple Pendulum", 22, Color.White, bold = true)
        LinearProgressIndicator(
            progress = { 0.5f },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
            color = LabPalette.Pink,
            trackColor = LabPalette.Ink,
            gapSize = 0.dp,
            drawStopIndicator = {}
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onResume,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                colors = ButtonDefaults.buttonColors(containerColor = LabPalette.Blush, contentColor = LabPalette.Ink)
            ) {
                LabIcon(LabGlyph.Play, LabPalette.Ink, size = 14)
                LabText("Resume experiment", 14, bold = true, modifier = Modifier.padding(start = 6.dp))
            }
            Button(
                onClick = onCancel,
                modifier = Modifier.heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                colors = ButtonDefaults.buttonColors(containerColor = LabPalette.Berry, contentColor = Color.White)
            ) {
                LabText("Cancel", 14, Color.White, bold = true)
            }
        }
    }
}

@Composable
private fun SubjectCard(
    subject: String,
    count: Int,
    glyph: LabGlyph,
    background: Color,
    foreground: Color,
    accent: Color,
    modifier: Modifier,
    onClick: (String) -> Unit
) {
    Column(
        modifier.clip(RoundedCornerShape(24.dp)).background(background)
            .clickable(role = Role.Button) { onClick(subject) }
            .heightIn(min = 128.dp).padding(horizontal = 12.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        LabIcon(glyph, accent, size = 32)
        Column {
            LabText(subject, 16, foreground, bold = true)
            LabText("$count practicals", 13, if (foreground == Color.White) LabPalette.Blush else foreground)
        }
    }
}

@Composable
private fun ToolCard(screen: Screen, glyph: LabGlyph, modifier: Modifier, onOpen: (Screen) -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier.clip(shape).background(LabPalette.Paper).border(1.dp, LabPalette.Blush, shape)
            .clickable(role = Role.Button) { onOpen(screen) }
            .heightIn(min = 72.dp).padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
    ) {
        LabIcon(glyph, LabPalette.Berry, size = 24)
        LabText(screen.title, 13, bold = true, align = TextAlign.Center)
    }
}

@Composable
private fun RecentCard(name: String, subject: String, completed: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = LabPalette.Paper,
        shadowElevation = 2.dp
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                LabText(name, 16, bold = true)
                LabText("$subject · Higher & Ordinary", 13, LabPalette.Muted)
            }
            LabText(
                if (completed) "✓ Completed" else "In progress",
                12, if (completed) Color.White else LabPalette.Slate, bold = true,
                modifier = Modifier.clip(CircleShape)
                    .background(if (completed) LabPalette.Berry else Color(0xFFE5E6E8))
                    .padding(horizontal = 11.dp, vertical = 7.dp)
            )
        }
    }
}

@Composable
private fun SectionTitle(title: String, modifier: Modifier = Modifier) {
    LabText(title, 19, bold = true, modifier = modifier.semantics { heading() })
}

@Composable
internal fun LabText(
    text: String,
    size: Int,
    color: Color = LabPalette.Ink,
    bold: Boolean = false,
    modifier: Modifier = Modifier,
    align: TextAlign? = null
) {
    Text(
        text, modifier, color, fontSize = size.sp,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
        textAlign = align,
        lineHeight = (size + 5).sp
    )
}

internal enum class LabGlyph(val path: String, val filled: Boolean = false) {
    Flask("M9 3H15M10 3V9L5 19Q4 21 6 21H18Q20 21 19 19L14 9V3M7 16H17"),
    Home("M2 11L12 2L22 11H19V21H14V14H10V21H5V11Z", true),
    Search("M17 10A7 7 0 1 1 3 10A7 7 0 1 1 17 10M15 15L21 21"),
    Profile("M16 8A4 4 0 1 1 8 8A4 4 0 1 1 16 8M4 21A8 7 0 0 1 20 21"),
    History("M3 4V10H9M3 10A9 9 0 1 1 3 15M12 7V12L16 15"),
    Leaf("M4 20C4 8 12 4 21 3C21 13 17 20 4 20ZM4 20Q9 12 16 9"),
    Atom("M22 12A10 4 0 1 1 2 12A10 4 0 1 1 22 12M17 21A10 4 60 1 1 7 3A10 4 60 1 1 17 21M7 21A10 4 120 1 1 17 3A10 4 120 1 1 7 21M12 12H12.1"),
    Timer("M9 2H15M12 8V13M20 14A8 8 0 1 1 4 14A8 8 0 1 1 20 14"),
    Sun("M16 12A4 4 0 1 1 8 12A4 4 0 1 1 16 12M12 1V4M12 20V23M1 12H4M20 12H23M4 4L6 6M18 18L20 20M20 4L18 6M6 18L4 20"),
    Wave("M3 12H3.1M7 8V16M12 4V20M17 8V16M21 12H21.1"),
    Play("M6 3L21 12L6 21Z", true),
    Back("M20 12H4M4 12L12 4M4 12L12 20")
}

@Composable
internal fun LabIcon(glyph: LabGlyph, color: Color, size: Int = 20, description: String? = null) {
    val path = remember(glyph) { PathParser().parsePathString(glyph.path).toPath() }
    val semantics = if (description == null) Modifier else Modifier.semantics { contentDescription = description }
    Canvas(Modifier.size(size.dp).then(semantics)) {
        scale(this.size.width / 24f, this.size.height / 24f, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            if (glyph.filled) drawPath(path, color)
            else drawPath(path, color, style = Stroke(1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFFCF4F4)
@Composable
private fun HomePreview() {
    HomeScreen(onSubject = {}, onOpen = {}, experimentInProgress = true, onCancelExperiment = {})
}

@Preview(showBackground = true, backgroundColor = 0xFFFCF4F4)
@Composable
private fun EmptyHomePreview() {
    HomeScreen(
        onSubject = {}, onOpen = {}, experimentInProgress = false,
        onCancelExperiment = {}, showCompletedSample = false
    )
}
