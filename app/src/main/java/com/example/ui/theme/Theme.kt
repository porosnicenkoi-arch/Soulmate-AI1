package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = DuskPrimary,
    onPrimary = DuskOnPrimary,
    primaryContainer = DuskPrimaryContainer,
    onPrimaryContainer = DuskOnPrimaryContainer,
    secondary = DuskSecondary,
    onSecondary = DuskOnSecondary,
    secondaryContainer = DuskSecondaryContainer,
    onSecondaryContainer = DuskOnSecondaryContainer,
    tertiary = DuskTertiary,
    onTertiary = DuskOnTertiary,
    tertiaryContainer = DuskTertiaryContainer,
    onTertiaryContainer = DuskOnTertiaryContainer,
    background = DuskBackground,
    onBackground = DuskOnBackground,
    surface = DuskSurface,
    onSurface = DuskOnSurface,
    surfaceVariant = DuskSurfaceVariant,
    onSurfaceVariant = DuskOnSurfaceVariant,
    surfaceContainerLowest = DuskSurfaceContainerLowest,
    surfaceContainerLow = DuskSurfaceContainerLow,
    surfaceContainer = DuskSurfaceContainer,
    surfaceContainerHigh = DuskSurfaceContainerHigh,
    surfaceContainerHighest = DuskSurfaceContainerHighest,
    outline = DuskOutline,
    outlineVariant = DuskOutlineVariant,
    error = DuskError,
    onError = DuskOnError,
    errorContainer = DuskErrorContainer,
    onErrorContainer = DuskOnErrorContainer
)

private val LightColorScheme = lightColorScheme(
    primary = PearlPrimary,
    onPrimary = PearlOnPrimary,
    primaryContainer = PearlPrimaryContainer,
    onPrimaryContainer = PearlOnPrimaryContainer,
    secondary = PearlSecondary,
    onSecondary = PearlOnSecondary,
    secondaryContainer = PearlSecondaryContainer,
    onSecondaryContainer = PearlOnSecondaryContainer,
    tertiary = PearlTertiary,
    onTertiary = PearlOnTertiary,
    tertiaryContainer = PearlTertiaryContainer,
    onTertiaryContainer = PearlOnTertiaryContainer,
    background = PearlBackground,
    onBackground = PearlOnBackground,
    surface = PearlSurface,
    onSurface = PearlOnSurface,
    surfaceVariant = PearlSurfaceVariant,
    onSurfaceVariant = PearlOnSurfaceVariant,
    surfaceContainerLowest = PearlSurfaceContainerLowest,
    surfaceContainerLow = PearlSurfaceContainerLow,
    surfaceContainer = PearlSurfaceContainer,
    surfaceContainerHigh = PearlSurfaceContainerHigh,
    surfaceContainerHighest = PearlSurfaceContainerHighest,
    outline = PearlOutline,
    outlineVariant = PearlOutlineVariant,
    error = PearlError,
    onError = PearlOnError,
    errorContainer = PearlErrorContainer,
    onErrorContainer = PearlOnErrorContainer
)

val SoulmateShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

@Composable
fun SoulmateTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = SoulmateTypography,
        shapes = SoulmateShapes,
        content = content
    )
}
