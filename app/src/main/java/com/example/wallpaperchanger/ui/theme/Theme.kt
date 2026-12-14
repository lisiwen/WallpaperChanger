package com.example.wallpaperchanger.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = IndigoDarkPrimary,
    onPrimary = IndigoDarkOnPrimary,
    primaryContainer = IndigoDarkPrimaryContainer,
    onPrimaryContainer = IndigoDarkOnPrimaryContainer,
    secondary = SkyDarkSecondary,
    onSecondary = SkyDarkOnSecondary,
    secondaryContainer = SkyDarkSecondaryContainer,
    onSecondaryContainer = SkyDarkOnSecondaryContainer,
    background = DarkBackground,
    onBackground = Color(0xFFECEEF4),
    surface = DarkSurface,
    onSurface = Color(0xFFECEEF4),
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = Color(0xFFA0A8BC),
    outline = Color(0xFF475069),
    outlineVariant = DarkOutlineVariant
)

private val LightColorScheme = lightColorScheme(
    primary = IndigoLightPrimary,
    onPrimary = IndigoLightOnPrimary,
    primaryContainer = IndigoLightPrimaryContainer,
    onPrimaryContainer = IndigoLightOnPrimaryContainer,
    secondary = SkyLightSecondary,
    onSecondary = SkyLightOnSecondary,
    secondaryContainer = SkyLightSecondaryContainer,
    onSecondaryContainer = SkyLightOnSecondaryContainer,
    background = LightBackground,
    onBackground = Color(0xFF111827),
    surface = LightSurface,
    onSurface = Color(0xFF111827),
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = Color(0xFF5A6478),
    outline = Color(0xFF94A3B8),
    outlineVariant = LightOutlineVariant
)

@Composable
fun WallpaperChangerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
