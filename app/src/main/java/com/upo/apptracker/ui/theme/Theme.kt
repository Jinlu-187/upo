package com.upo.apptracker.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

val upoPurple = Color(0xFF6C4DF6)
val upoPurpleLight = Color(0xFFE6E0FF)
val upoBackground = Color(0xFFF7F5FF)
val upoSurface = Color(0xFFFFFFFF)
val upoTextPrimary = Color(0xFF1E1B2E)
val upoTextSecondary = Color(0xFF6F6B85)

private val LightColors = lightColorScheme(
    primary = upoPurple,
    onPrimary = Color.White,
    primaryContainer = upoPurpleLight,
    onPrimaryContainer = Color(0xFF241B62),
    background = upoBackground,
    onBackground = upoTextPrimary,
    surface = upoSurface,
    onSurface = upoTextPrimary,
    surfaceVariant = Color(0xFFEDE9FA),
    onSurfaceVariant = upoTextSecondary,
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFB6A6FF),
    onPrimary = Color(0xFF241B62),
    primaryContainer = Color(0xFF3A2D7A),
    onPrimaryContainer = Color(0xFFE6E0FF),
    background = Color(0xFF14121F),
    onBackground = Color(0xFFE8E4F5),
    surface = Color(0xFF1E1B2E),
    onSurface = Color(0xFFE8E4F5),
    surfaceVariant = Color(0xFF2A2640),
    onSurfaceVariant = Color(0xFFB9B4CC),
)

@Composable
fun upoTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColors else LightColors
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = Color.Transparent.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
        }
    }
    MaterialTheme(
        colorScheme = colorScheme,
        typography = MaterialTheme.typography,
        content = content,
    )
}
