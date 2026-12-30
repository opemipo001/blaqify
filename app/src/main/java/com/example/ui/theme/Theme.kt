package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = EditorialCrimson,
    onPrimary = Color.White,
    primaryContainer = EditorialCrimsonContainer,
    onPrimaryContainer = OnEditorialCrimsonContainer,
    secondary = SlateTeal,
    onSecondary = Color.White,
    secondaryContainer = SlateTealContainer,
    onSecondaryContainer = OnSlateTealContainer,
    tertiary = WarmAmber,
    onTertiary = Color.White,
    tertiaryContainer = WarmAmberContainer,
    onTertiaryContainer = OnWarmAmberContainer,
    background = AlabasterBg,
    onBackground = DeepInkText,
    surface = CrispPaperSurface,
    onSurface = DeepInkText,
    surfaceVariant = WarmSandSurface,
    onSurfaceVariant = MutedInkText,
    surfaceContainerLowest = CrispPaperSurface,
    surfaceContainerLow = Color(0xFFF7F4EE),
    surfaceContainer = WarmSandSurface,
    surfaceContainerHigh = SoftStoneSurface,
    outline = SubtleOutline,
    outlineVariant = Color(0xFFE6DFD4),
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkCrimson,
    onPrimary = Color(0xFF3E0A07),
    primaryContainer = DarkCrimsonContainer,
    onPrimaryContainer = OnDarkCrimsonContainer,
    secondary = DarkTeal,
    onSecondary = Color(0xFF04262E),
    secondaryContainer = DarkTealContainer,
    onSecondaryContainer = OnDarkTealContainer,
    tertiary = DarkAmber,
    onTertiary = Color(0xFF352000),
    tertiaryContainer = DarkAmberContainer,
    onTertiaryContainer = OnDarkAmberContainer,
    background = DarkDeskBg,
    onBackground = WarmCreamText,
    surface = DarkElevatedSurface,
    onSurface = WarmCreamText,
    surfaceVariant = DarkCardSurface,
    onSurfaceVariant = MutedCreamText,
    surfaceContainerLowest = DarkDeskBg,
    surfaceContainerLow = DarkElevatedSurface,
    surfaceContainer = DarkCardSurface,
    surfaceContainerHigh = Color(0xFF2B2F38),
    outline = DarkOutline,
    outlineVariant = Color(0xFF2D313A),
)

val FolioShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

val LocalFolioAccents = staticCompositionLocalOf { LightFolioAccents }

@Composable
fun FolioCraftTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val accents = if (darkTheme) DarkFolioAccents else LightFolioAccents

    CompositionLocalProvider(LocalFolioAccents provides accents) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = FolioShapes,
            content = content,
        )
    }
}
