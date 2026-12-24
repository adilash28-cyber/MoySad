package com.adilfarm.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val MoySadColorScheme = lightColorScheme(
    primary = PrimaryGreen,
    onPrimary = SurfaceWhite,
    primaryContainer = LightGreen,
    onPrimaryContainer = DarkGreen,
    secondary = DarkGreen,
    onSecondary = SurfaceWhite,
    background = LightBackground,
    onBackground = PrimaryText,
    surface = SurfaceWhite,
    onSurface = PrimaryText,
    surfaceVariant = LightGreen,
    onSurfaceVariant = SecondaryText,
    error = DangerRed,
    onError = SurfaceWhite,
    outline = CardBorder
)

@Composable
fun MoySadTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = MoySadColorScheme,
        typography = MoySadTypography,
        content = content
    )
}
