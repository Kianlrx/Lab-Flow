package com.example.labflow.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

internal val MidnightInk = Color(0xFF0F1118)
internal val OxfordBlue = Color(0xFF293747)
internal val ForestGreen = Color(0xFF344840)
internal val OxbloodRed = Color(0xFF783F43)
internal val MineralGrey = Color(0xFFD5D8D4)
internal val ChalkWhite = Color(0xFFF3F2EE)
internal val AntiqueGold = Color(0xFFC5A059)

internal val CardSurface = lerp(ChalkWhite, Color.White, 0.45f)
internal val GoldTint = lerp(ChalkWhite, AntiqueGold, 0.30f)
