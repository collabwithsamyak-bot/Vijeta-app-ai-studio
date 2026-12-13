package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val VijetaDarkColorScheme = darkColorScheme(
    primary = VijetaPrimary,
    onPrimary = VijetaOnPrimary,
    primaryContainer = VijetaPrimaryContainer,
    onPrimaryContainer = VijetaOnPrimaryContainer,
    secondary = VijetaSecondary,
    onSecondary = VijetaOnSecondary,
    secondaryContainer = VijetaSecondaryContainer,
    onSecondaryContainer = VijetaOnSecondaryContainer,
    tertiary = VijetaTertiary,
    onTertiary = VijetaOnTertiary,
    tertiaryContainer = VijetaTertiaryContainer,
    onTertiaryContainer = VijetaOnTertiaryContainer,
    background = VijetaBackground,
    onBackground = VijetaOnSurface,
    surface = VijetaSurface,
    onSurface = VijetaOnSurface,
    surfaceVariant = VijetaSurfaceVariant,
    onSurfaceVariant = VijetaOnSurfaceVariant,
    surfaceContainerLowest = VijetaBackground,
    surfaceContainerLow = VijetaSurface,
    surfaceContainer = VijetaSurfaceContainer,
    surfaceContainerHigh = VijetaSurfaceVariant,
    outline = VijetaOutline,
    outlineVariant = VijetaOutlineVariant,
    error = VijetaError,
    onError = VijetaOnPrimary,
    errorContainer = VijetaErrorContainer,
    onErrorContainer = VijetaOnSurface
)

private val VijetaLightColorScheme = lightColorScheme(
    primary = Color(0xFF0284C7),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE0F2FE),
    onPrimaryContainer = Color(0xFF0369A1),
    secondary = Color(0xFF0EA5E9),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF1F5F9),
    onSecondaryContainer = Color(0xFF1E293B),
    tertiary = VijetaTertiary,
    onTertiary = VijetaOnTertiary,
    tertiaryContainer = Color(0xFFFEF3C7),
    onTertiaryContainer = Color(0xFF92400E),
    background = Color(0xFFF8FAFC),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = Color(0xFF475569),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8FAFC),
    surfaceContainer = Color(0xFFF1F5F9),
    surfaceContainerHigh = Color(0xFFE2E8F0),
    outline = Color(0xFFCBD5E1),
    outlineVariant = Color(0xFFE2E8F0),
    error = VijetaError,
    onError = VijetaOnPrimary,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF991B1B)
)

private val VijetaShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(16.dp)
)

@Composable
fun VijetaTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) VijetaDarkColorScheme else VijetaLightColorScheme,
        typography = VijetaTypography,
        shapes = VijetaShapes,
        content = content
    )
}
