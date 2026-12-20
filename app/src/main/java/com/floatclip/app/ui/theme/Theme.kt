package com.floatclip.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val FloatClipBackground = Color(0xFF14171D)
val FloatClipSurface = Color(0xFF1B2029)
val FloatClipSurfaceVariant = Color(0xFF242B37)
val FloatClipAccent = Color(0xFF38BDF8)
val FloatClipOnAccent = Color(0xFF06202E)
val FloatClipText = Color(0xFFF3F7FB)
val FloatClipMutedText = Color(0xFFA8B3C2)

private val DarkColors = darkColorScheme(
    primary = FloatClipAccent,
    onPrimary = FloatClipOnAccent,
    primaryContainer = Color(0xFF0C4A6E),
    onPrimaryContainer = Color(0xFFE0F2FE),
    secondary = Color(0xFF7DD3FC),
    onSecondary = Color(0xFF082F49),
    background = FloatClipBackground,
    onBackground = FloatClipText,
    surface = FloatClipSurface,
    onSurface = FloatClipText,
    surfaceVariant = FloatClipSurfaceVariant,
    onSurfaceVariant = FloatClipMutedText,
    outline = Color(0xFF3A4454),
    error = Color(0xFFFCA5A5),
    onError = Color(0xFF450A0A)
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF0284C7),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0F2FE),
    onPrimaryContainer = Color(0xFF0C4A6E),
    secondary = Color(0xFF0369A1),
    onSecondary = Color.White,
    background = Color(0xFFF6F8FB),
    onBackground = Color(0xFF14171D),
    surface = Color.White,
    onSurface = Color(0xFF14171D),
    surfaceVariant = Color(0xFFE7EDF4),
    onSurfaceVariant = Color(0xFF526173),
    outline = Color(0xFFB8C4D2)
)

@Composable
fun FloatClipTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    // FloatClip is intentionally dark-first. The parameter is retained so a
    // future settings screen can opt into the light palette without changing
    // every call site. isSystemInDarkTheme is referenced by preview tooling
    // conventions and documents the intended default if this changes.
    val useDarkTheme = darkTheme || isSystemInDarkTheme()
    MaterialTheme(
        colorScheme = if (useDarkTheme) DarkColors else LightColors,
        content = content
    )
}
