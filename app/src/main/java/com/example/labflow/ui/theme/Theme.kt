package com.example.labflow.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme = darkColorScheme(
    primary = AntiqueGold,
    onPrimary = MidnightInk,
    secondary = ChalkWhite,
    onSecondary = MidnightInk,
    tertiary = MineralGrey,
    onTertiary = MidnightInk,
    background = MidnightInk,
    onBackground = ChalkWhite,
    surface = MidnightInk,
    onSurface = ChalkWhite,
    surfaceVariant = OxfordBlue,
    onSurfaceVariant = MineralGrey,
    surfaceContainerHigh = OxfordBlue,
    surfaceTint = AntiqueGold,
    outline = MineralGrey,
    outlineVariant = OxfordBlue
)

private val LightColorScheme = lightColorScheme(
    primary = ForestGreen,
    onPrimary = ChalkWhite,
    secondary = OxfordBlue,
    onSecondary = ChalkWhite,
    tertiary = AntiqueGold,
    onTertiary = MidnightInk,
    background = ChalkWhite,
    onBackground = MidnightInk,
    surface = CardSurface,
    onSurface = MidnightInk,
    surfaceVariant = GoldTint,
    onSurfaceVariant = OxfordBlue,
    surfaceContainerHigh = ChalkWhite,
    surfaceTint = ForestGreen,
    outline = OxfordBlue,
    outlineVariant = MineralGrey
)

@Composable
fun LabFlowTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Dynamic color is available on Android 12+
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}