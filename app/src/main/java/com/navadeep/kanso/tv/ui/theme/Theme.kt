package com.navadeep.kanso.tv.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

object KansoColors {
    // Higher contrast for older eyes
    val Background = Color(0xFF000000)
    val GlowA = Color(0xFF3B3FD8)
    val GlowB = Color(0xFF0E8F8A)
    val GlowC = Color(0xFF8A3FD8)
    val GlowD = Color(0xFF1B4FD8)
    val Surface = Color(0xFF0A0A0A)
    val SurfaceRaised = Color(0xFF1A1A1A)
    val OnSurface = Color(0xFFFFFFFF)
    val OnSurfaceMuted = Color(0xFFCCCCCC)
    val Accent = Color(0xFFB0C4FF)
    val Danger = Color(0xFFFF6B6B)
    val FocusRing = Color(0xFFFFFFFF) // thicker usage elsewhere
}

@Composable
fun KansoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = KansoColors.Accent,
            onPrimary = Color(0xFF000000),
            secondary = KansoColors.GlowB,
            background = KansoColors.Background,
            onBackground = KansoColors.OnSurface,
            surface = KansoColors.Surface,
            onSurface = KansoColors.OnSurface,
            surfaceVariant = KansoColors.SurfaceRaised,
            onSurfaceVariant = KansoColors.OnSurfaceMuted,
            error = KansoColors.Danger,
            border = KansoColors.FocusRing,
        ),
        typography = Typography,
        content = content,
    )
}
