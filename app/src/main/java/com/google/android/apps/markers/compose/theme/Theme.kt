package com.google.android.apps.markers.compose.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

private val DarkStudioColorScheme = darkColorScheme(
    primary = AccentCyan,
    onPrimary = Color(0xFF082F49),
    primaryContainer = Color(0xFF075985),
    onPrimaryContainer = Color(0xFFE0F2FE),
    secondary = AccentCoral,
    onSecondary = Color(0xFF4C0519),
    background = StudioDarkBg,
    onBackground = StudioDarkOnSurface,
    surface = StudioDarkSurface,
    onSurface = StudioDarkOnSurface,
    surfaceVariant = StudioDarkSurfaceElevated,
    onSurfaceVariant = StudioDarkOnSurfaceMuted,
    outline = StudioDarkOutline,
    outlineVariant = Color(0xFF334155),
    error = AccentCoral
)

private val LightStudioColorScheme = lightColorScheme(
    primary = AccentCyanDark,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFBAE6FD),
    onPrimaryContainer = Color(0xFF082F49),
    secondary = Color(0xFFE11D48),
    onSecondary = Color.White,
    background = StudioLightBg,
    onBackground = StudioLightOnSurface,
    surface = StudioLightSurface,
    onSurface = StudioLightOnSurface,
    surfaceVariant = StudioLightSurfaceElevated,
    onSurfaceVariant = StudioLightOnSurfaceMuted,
    outline = StudioLightOutline,
    outlineVariant = Color(0xFFCBD5E1),
    error = Color(0xFFDC2626)
)

@Composable
fun MarkersTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkStudioColorScheme else LightStudioColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = MarkersTypography,
        shapes = MarkersShapes
    ) {
        // Ensure LocalContentColor always matches onSurface instead of Compose's default Color.Black
        CompositionLocalProvider(LocalContentColor provides colorScheme.onSurface) {
            content()
        }
    }
}