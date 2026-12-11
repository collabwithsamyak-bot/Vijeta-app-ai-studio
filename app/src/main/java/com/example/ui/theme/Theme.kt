package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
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

private val VijetaShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(16.dp)
)

@Composable
fun VijetaTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = VijetaDarkColorScheme,
        typography = VijetaTypography,
        shapes = VijetaShapes,
        content = content
    )
}
