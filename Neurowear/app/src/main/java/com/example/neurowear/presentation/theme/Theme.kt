package com.example.neurowear.presentation.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material.Colors
import androidx.wear.compose.material.MaterialTheme

/**
 * NeuroPal color scheme for Wear OS
 */
private val NeuroPalColors = Colors(
    primary = Color(0xFF6200EE),
    primaryVariant = Color(0xFF3700B3),
    secondary = Color(0xFF03DAC6),
    secondaryVariant = Color(0xFF018786),
    background = Color.Black,
    surface = Color(0xFF121212),
    error = Color(0xFFCF6679),
    onPrimary = Color.White,
    onSecondary = Color.Black,
    onBackground = Color.White,
    onSurface = Color.White,
    onSurfaceVariant = Color(0xFFBBBBBB),
    onError = Color.Black
)

/**
 * Emergency color scheme with red accents
 */
val EmergencyRed = Color(0xFFFF5252)
val WarningRed = Color(0xFFFF1744)

@Composable
fun NeuroPalTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colors = NeuroPalColors,
        content = content
    )
}