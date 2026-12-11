package de.scriptknight.drollery.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Gold = Color(0xFFFFB800)
private val Ink = Color(0xFF2B2115)
private val DarkGold = Color(0xFF7D5700)

private val Light = lightColorScheme(
    primary = DarkGold, onPrimary = Color.White, primaryContainer = Gold, onPrimaryContainer = Ink,       // gold text on cream is unreadable
    secondaryContainer = Color(0xFFFFE29A), onSecondaryContainer = Ink,
    background = Color(0xFFFFF8E8), onBackground = Ink, surface = Color(0xFFFFF8E8), onSurface = Ink,
    surfaceVariant = Color(0xFFF3E6C8), onSurfaceVariant = Color(0xFF5C503C), outline = Color(0xFF8A7B60),
)
private val Dark = darkColorScheme(
    primary = Gold, onPrimary = Ink, primaryContainer = Color(0xFF5C4300), onPrimaryContainer = Color(0xFFFFE29A),
    secondaryContainer = Color(0xFF5C4300), onSecondaryContainer = Color(0xFFFFE29A),
    background = Color(0xFF17140F), onBackground = Color(0xFFF0E8D8), surface = Color(0xFF17140F), onSurface = Color(0xFFF0E8D8),
    surfaceVariant = Color(0xFF2C271D), onSurfaceVariant = Color(0xFFCFC3AA), outline = Color(0xFF8A7B60),
)

@Composable
fun DrolleryTheme(content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
