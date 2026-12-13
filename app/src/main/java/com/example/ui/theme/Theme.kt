package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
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
    primary = Color(0xFF1D4ED8),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF1E3A8A),
    secondary = Color(0xFF0F766E),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCCFBF1),
    onSecondaryContainer = Color(0xFF134E4A),
    tertiary = Color(0xFFB45309),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFEF3C7),
    onTertiaryContainer = Color(0xFF78350F),
    background = Color(0xFFF8FAFC),
    onBackground = Color(0xFF0F172A),
    surface = Color.White,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = Color(0xFF475569),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF8FAFC),
    surfaceContainer = Color(0xFFF1F5F9),
    surfaceContainerHigh = Color(0xFFE2E8F0),
    outline = Color(0xFFCBD5E1),
    outlineVariant = Color(0xFFE2E8F0),
    error = Color(0xFFDC2626),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D)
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
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) VijetaDarkColorScheme else VijetaLightColorScheme,
        typography = VijetaTypography,
        shapes = VijetaShapes,
        content = content
    )
}
