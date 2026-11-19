package com.example.pulse.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val PulseColors = darkColorScheme(
    primary = Color(0xFFE5484D),
    onPrimary = Color.White,
    secondary = Color(0xFF58A6FF),
    onSecondary = Color.White,
    tertiary = Color(0xFF4CC38A),
    onTertiary = Color.White,
    background = Color(0xFF0B0F14),
    onBackground = Color(0xFFE6EAF0),
    surface = Color(0xFF121821),
    onSurface = Color(0xFFE6EAF0),
    surfaceVariant = Color(0xFF1B2430),
    onSurfaceVariant = Color(0xFF9AA4B2),
    outline = Color(0xFF3A4656)
)

@Composable
fun PulseTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = PulseColors, content = content)
}