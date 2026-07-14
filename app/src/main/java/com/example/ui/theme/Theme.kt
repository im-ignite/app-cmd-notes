package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val DarkColorPalette = darkColorScheme(
    primary = Color(0xFF4FC3FF),       // Cyan accent
    onPrimary = Color(0xFF052033),     // Deep blue text on cyan
    secondary = Color(0xFF8A97B8),     // Light slate
    background = Color(0xFF0A0E17),    // Deep dark space background
    surface = Color(0xFF10192C),       // Cards/modal surfaces
    onBackground = Color(0xFFE6EBF5),  // Primary text
    onSurface = Color(0xFFE6EBF5),
    outline = Color(0xFF22304F),       // Borders
    error = Color(0xFFFF6B6B),
    surfaceVariant = Color(0xFF172441)  // Hover state / alternative card surface
)

@Composable
fun CmdNotesTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColorPalette,
        content = content
    )
}
