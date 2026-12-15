package com.example.labflow

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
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
import com.example.labflow.ui.theme.AntiqueGold
import com.example.labflow.ui.theme.CardSurface
import com.example.labflow.ui.theme.ChalkWhite
import com.example.labflow.ui.theme.ForestGreen
import com.example.labflow.ui.theme.GoldTint
import com.example.labflow.ui.theme.MidnightInk
import com.example.labflow.ui.theme.MineralGrey
import com.example.labflow.ui.theme.OxbloodRed
import com.example.labflow.ui.theme.OxfordBlue

internal object LabPalette {
    val Background = ChalkWhite
    val Ink = MidnightInk
    val Slate = OxfordBlue
    val Accent = AntiqueGold
    val Blush = GoldTint
    val Berry = ForestGreen
    val Incomplete = MineralGrey
    val Paper = CardSurface
    val Muted = OxfordBlue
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
                    withStyle(SpanStyle(color = LabPalette.Accent)) { append("Flow") }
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
        Screen.Practicals to LabGlyph.TestTubes,
        Screen.Revision to LabGlyph.Flashcards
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
                    Box(
                        Modifier.weight(1f).heightIn(min = 52.dp).clip(CircleShape)
                            .selectable(selected, role = Role.Tab, onClick = { onSelect(tab) })
                            .semantics { contentDescription = tab.title },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            Modifier.size(width = 64.dp, height = 42.dp)
                                .background(if (selected) LabPalette.Accent else Color.Transparent, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            LabIcon(
                                glyph,
                                color = if (selected) LabPalette.Ink else LabPalette.Blush,
                                size = 27,
                                strokeWidth = 2.5f
                            )
                        }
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
    onOpenExperiment: (String) -> Unit,
    completedExperiments: Set<String>
) {
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        SubjectPicker(onSubject = onSubject)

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
                Box(
                    Modifier.clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button) { onOpen(Screen.Revision) }
                        .heightIn(min = 48.dp).padding(start = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    LabText("See all", 14, LabPalette.Berry, bold = true)
                }
            }
            val pendulumId = "PHYS_07"
            ExperimentCard("Simple Pendulum", "Physics · Higher & Ordinary", pendulumId in completedExperiments) {
                onOpenExperiment(pendulumId)
            }
            val titrationId = "CHEM_06"
            ExperimentCard("Acid-Base Titration", "Chemistry · Higher & Ordinary", titrationId in completedExperiments) {
                onOpenExperiment(titrationId)
            }
        }
    }
}

@Composable
internal fun SubjectPicker(onSubject: (String) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle("Subjects")
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SubjectCard("Biology", 24, LabGlyph.Leaf, OxbloodRed, Modifier.weight(1f), onSubject)
            SubjectCard("Chemistry", 29, LabGlyph.Flask, ForestGreen, Modifier.weight(1f), onSubject)
            SubjectCard("Physics", 24, LabGlyph.Atom, OxfordBlue, Modifier.weight(1f), onSubject)
        }
    }
}

@Composable
private fun SubjectCard(
    subject: String,
    count: Int,
    glyph: LabGlyph,
    background: Color,
    modifier: Modifier,
    onClick: (String) -> Unit
) {
    val shape = RoundedCornerShape(22.dp)
    val accent = when (glyph) {
        LabGlyph.Leaf -> Color(0xFFFFBEA6)
        LabGlyph.Flask -> Color(0xFF9DE6C6)
        else -> Color(0xFFA6D8FF)
    }
    val gradient = Brush.linearGradient(
        listOf(lerp(background, accent, 0.23f), background, lerp(background, MidnightInk, 0.32f))
    )
    Column(
        modifier.shadow(4.dp, shape).background(gradient)
            .border(1.dp, Color.White.copy(alpha = 0.14f), shape)
            .clickable(role = Role.Button) { onClick(subject) }
            .fillMaxHeight().heightIn(min = 148.dp).padding(horizontal = 4.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            Modifier.size(58.dp)
                .background(
                    Brush.linearGradient(listOf(accent.copy(alpha = 0.25f), Color.White.copy(alpha = 0.04f))),
                    CircleShape
                )
                .border(1.dp, accent.copy(alpha = 0.38f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            SubjectIcon(glyph, accent)
        }
        Spacer(Modifier.height(10.dp))
        LabText(subject, 17, Color.White, bold = true, align = TextAlign.Center)
        Spacer(Modifier.height(2.dp))
        LabText("$count experiments", 13, ChalkWhite, align = TextAlign.Center)
    }
}

@Composable
private fun SubjectIcon(glyph: LabGlyph, accent: Color) {
    val outline = remember(glyph) { PathParser().parsePathString(glyph.path).toPath() }
    val detail = remember(glyph) {
        val path = when (glyph) {
            LabGlyph.Leaf -> "M3 21L15.5 8.5M9 15V10M12 12H16.5"
            LabGlyph.Flask -> "M7.5 14Q10 12.5 12 14T16.5 14L19 19Q19.5 21 17 21H7Q4.5 21 5 19Z"
            else -> null
        }
        path?.let { PathParser().parsePathString(it).toPath() }
    }
    Canvas(Modifier.size(36.dp)) {
        scale(size.width / 24f, size.height / 24f, pivot = Offset.Zero) {
            val stroke = Stroke(1.45f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            when (glyph) {
                LabGlyph.Leaf -> {
                    drawPath(outline, accent.copy(alpha = 0.26f))
                    drawPath(outline, Color.White, style = stroke)
                    detail?.let { drawPath(it, accent, style = stroke) }
                }
                LabGlyph.Flask -> {
                    detail?.let { drawPath(it, accent) }
                    drawPath(outline, Color.White, style = stroke)
                    drawCircle(accent, 0.85f, Offset(11.6f, 10.4f))
                    drawCircle(ForestGreen, 0.8f, Offset(13.5f, 16.8f))
                }
                else -> {
                    drawPath(outline, Color.White, style = Stroke(1.25f))
                    drawCircle(accent, 2f, Offset(12f, 12f))
                    drawCircle(accent, 1.55f, Offset(22f, 12f))
                    drawCircle(accent, 1.55f, Offset(7f, 3.34f))
                }
            }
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
internal fun ExperimentCard(
    name: String,
    subtitle: String,
    completed: Boolean,
    aim: String = "",
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = LabPalette.Paper,
        shadowElevation = 2.dp
    ) {
        Column(
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    LabText(name, 16, bold = true)
                    LabText(subtitle, 13, LabPalette.Muted)
                }
                if (completed) {
                    LabText(
                        "Completed", 12, Color.White, bold = true,
                        modifier = Modifier.clip(CircleShape).background(LabPalette.Berry)
                            .padding(horizontal = 11.dp, vertical = 7.dp)
                    )
                }
            }
            if (aim.isNotBlank()) {
                LabText(aim, 14, LabPalette.Muted)
            }
        }
    }
}

@Composable
internal fun SectionTitle(title: String, modifier: Modifier = Modifier) {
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
    Flask("M8.5 3H15.5M10 3V9L4.8 18.5Q3.8 21 6.7 21H17.3Q20.2 21 19.2 18.5L14 9V3"),
    Home("M10.8 2.7Q12 1.7 13.2 2.7L21.3 9.5Q22 10 22 11Q22 12 21 12H20V20Q20 21 19 21H15V15Q15 14 14 14H10Q9 14 9 15V21H5Q4 21 4 20V12H3Q2 12 2 11Q2 10 2.7 9.5Z", true),
    Search("M17 10A7 7 0 1 1 3 10A7 7 0 1 1 17 10M15 15L21 21"),
    Profile("M16 8A4 4 0 1 1 8 8A4 4 0 1 1 16 8M4 21A8 7 0 0 1 20 21"),
    TestTubes("M2 3H10M4 3V18A2.5 2.5 0 0 0 9 18V3M4 11H9M14 3H22M15 3V18A2.5 2.5 0 0 0 20 18V3M15 8H20"),
    Flashcards("M7 3H17M5 6H19M4 9H20Q22 9 22 11V19Q22 21 20 21H4Q2 21 2 19V11Q2 9 4 9ZM9 15L11 17L15 13"),
    Leaf("M5 19C0 7 12 6 20.5 3.5C20.5 13 19 23 5 19Z"),
    Atom("M22 12A10 4 0 1 1 2 12A10 4 0 1 1 22 12M17 20.66A10 4 60 1 1 7 3.34A10 4 60 1 1 17 20.66M7 20.66A10 4 120 1 1 17 3.34A10 4 120 1 1 7 20.66"),
    Timer("M9 2H15M12 8V13M20 14A8 8 0 1 1 4 14A8 8 0 1 1 20 14"),
    Sun("M16 12A4 4 0 1 1 8 12A4 4 0 1 1 16 12M12 1V4M12 20V23M1 12H4M20 12H23M4 4L6 6M18 18L20 20M20 4L18 6M6 18L4 20"),
    Wave("M3 12H3.1M7 8V16M12 4V20M17 8V16M21 12H21.1"),
    Back("M20 12H4M4 12L12 4M4 12L12 20"),
    Edit("M4 16L15 5L19 9L8 20H4ZM13 7L17 11")
}

@Composable
internal fun LabIcon(
    glyph: LabGlyph,
    color: Color,
    size: Int = 20,
    description: String? = null,
    strokeWidth: Float = 1.8f
) {
    val path = remember(glyph) { PathParser().parsePathString(glyph.path).toPath() }
    val semantics = if (description == null) Modifier else Modifier.semantics { contentDescription = description }
    Canvas(Modifier.size(size.dp).then(semantics)) {
        scale(this.size.width / 24f, this.size.height / 24f, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            if (glyph.filled) drawPath(path, color)
            else drawPath(path, color, style = Stroke(strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF3F2EE)
@Composable
private fun HomePreview() {
    HomeScreen(onSubject = {}, onOpen = {}, onOpenExperiment = {}, completedExperiments = setOf("CHEM_06"))
}
