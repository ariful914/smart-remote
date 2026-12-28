package com.example.smartremote.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColors = darkColorScheme(
    primary = Color(0xFF79F2DC),
    secondary = Color(0xFF9DCCFF),
    background = Color(0xFF080D12),
    surface = Color(0xFF121D27),
    onPrimary = Color(0xFF080D12),
    surfaceContainerHigh = Color(0xFF1A2935),
    surfaceVariant = Color(0xFF23303D),
    onSurfaceVariant = Color(0xFFB8C7D5),
    onBackground = Color.White,
    onSurface = Color.White
)

@Composable
fun SmartRemoteTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = DarkColors, content = content)
}
