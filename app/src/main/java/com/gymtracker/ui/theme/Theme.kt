package com.gymtracker.ui.theme

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = Orange,
    onPrimary = Color.Black,
    primaryContainer = OrangeDeep,
    onPrimaryContainer = Color.White,
    secondary = Amber,
    onSecondary = Color.Black,
    secondaryContainer = AmberDeep,
    onSecondaryContainer = Color.White,
    tertiary = OrangeLight,
    onTertiary = Color.Black,
    background = DarkBackground,
    surface = DarkSurface,
    onBackground = Color.White,
    onSurface = Color.White,
    surfaceVariant = DarkCard,
    onSurfaceVariant = Color(0xFFCCCCCC),
    outline = Color(0xFF5A5A5A)
)

@Composable
fun GymTrackerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        typography = Typography(),
        content = content
    )
}
