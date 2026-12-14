package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.model.ThemeMode

@Immutable
data class DropThingExtendedColors(
    val emerald: Color,
    val emeraldContainer: Color,
    val onEmeraldContainer: Color,
    val amber: Color,
    val amberContainer: Color,
    val onAmberContainer: Color,
    val rose: Color,
    val roseContainer: Color,
    val onRoseContainer: Color,
    val cardSurface: Color,
    val cardBorder: Color,
    val isDark: Boolean
)

private val DarkExtendedColors = DropThingExtendedColors(
    emerald = EmeraldAccent,
    emeraldContainer = EmeraldDarkContainer,
    onEmeraldContainer = EmeraldAccent,
    amber = AmberAccent,
    amberContainer = AmberDarkContainer,
    onAmberContainer = AmberAccent,
    rose = RoseAccent,
    roseContainer = RoseDarkContainer,
    onRoseContainer = RoseAccent,
    cardSurface = DarkElevated,
    cardBorder = DarkBorder,
    isDark = true
)

private val LightExtendedColors = DropThingExtendedColors(
    emerald = EmeraldAccent,
    emeraldContainer = EmeraldLightContainer,
    onEmeraldContainer = EmeraldOnLightContainer,
    amber = AmberAccent,
    amberContainer = AmberLightContainer,
    onAmberContainer = AmberOnLightContainer,
    rose = RoseAccent,
    roseContainer = RoseLightContainer,
    onRoseContainer = RoseOnLightContainer,
    cardSurface = LightSurface,
    cardBorder = LightBorder,
    isDark = false
)

val LocalDropThingColors = staticCompositionLocalOf { DarkExtendedColors }

private val DropThingDarkScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = Color.White,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = EmeraldAccent,
    onSecondary = DarkBackground,
    secondaryContainer = EmeraldDarkContainer,
    onSecondaryContainer = EmeraldAccent,
    tertiary = AmberAccent,
    onTertiary = DarkBackground,
    tertiaryContainer = AmberDarkContainer,
    onTertiaryContainer = AmberAccent,
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkElevated,
    onSurfaceVariant = DarkTextSecondary,
    surfaceContainerLowest = DarkBackground,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkElevated,
    surfaceContainerHigh = DarkElevatedHigh,
    surfaceContainerHighest = DarkElevatedHigh,
    outline = DarkBorder,
    outlineVariant = DarkBorder,
    error = RoseAccent,
    onError = Color.White,
    errorContainer = RoseDarkContainer,
    onErrorContainer = RoseAccent
)

private val DropThingLightScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = Color.White,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    secondary = EmeraldAccent,
    onSecondary = Color.White,
    secondaryContainer = EmeraldLightContainer,
    onSecondaryContainer = EmeraldOnLightContainer,
    tertiary = AmberAccent,
    onTertiary = Color.White,
    tertiaryContainer = AmberLightContainer,
    onTertiaryContainer = AmberOnLightContainer,
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightElevated,
    onSurfaceVariant = LightTextSecondary,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightBackground,
    surfaceContainer = LightElevated,
    surfaceContainerHigh = LightElevatedHigh,
    surfaceContainerHighest = LightElevatedHigh,
    outline = LightBorder,
    outlineVariant = LightBorder,
    error = RoseAccent,
    onError = Color.White,
    errorContainer = RoseLightContainer,
    onErrorContainer = RoseOnLightContainer
)

private val DropThingShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

object DropThingTheme {
    val extended: DropThingExtendedColors
        @Composable get() = LocalDropThingColors.current
}

@Composable
fun DropThingTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

    val colorScheme = if (useDark) DropThingDarkScheme else DropThingLightScheme
    val extendedColors = if (useDark) DarkExtendedColors else LightExtendedColors

    CompositionLocalProvider(LocalDropThingColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = DropThingTypography,
            shapes = DropThingShapes,
            content = content
        )
    }
}
