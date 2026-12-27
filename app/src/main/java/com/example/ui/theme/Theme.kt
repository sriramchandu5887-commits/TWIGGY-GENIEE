package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = SaffronPrimary,
    onPrimary = SaffronOnPrimary,
    primaryContainer = SaffronContainer,
    onPrimaryContainer = SaffronOnContainer,
    secondary = CardamomSecondary,
    onSecondary = CardamomOnSecondary,
    secondaryContainer = CardamomContainer,
    onSecondaryContainer = CardamomOnContainer,
    tertiary = TurmericTertiary,
    onTertiary = TurmericOnTertiary,
    tertiaryContainer = TurmericContainer,
    onTertiaryContainer = TurmericOnContainer,
    background = IvoryBackground,
    onBackground = EspressoOnBackground,
    surface = IvorySurface,
    onSurface = EspressoOnBackground,
    surfaceVariant = SurfaceContainer,
    onSurfaceVariant = EspressoMuted,
    surfaceContainerLowest = SurfaceContainerLowest,
    surfaceContainerLow = SurfaceContainerLow,
    surfaceContainer = SurfaceContainer,
    surfaceContainerHigh = SurfaceContainerHigh,
    surfaceContainerHighest = SurfaceContainerHighest,
    outline = WarmOutline,
    outlineVariant = WarmOutlineVariant,
    error = ErrorCrimson,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
)

private val DarkColorScheme = darkColorScheme(
    primary = SaffronDarkPrimary,
    onPrimary = SaffronDarkOnPrimary,
    primaryContainer = SaffronDarkContainer,
    onPrimaryContainer = SaffronDarkOnContainer,
    secondary = CardamomDarkSecondary,
    onSecondary = CardamomDarkOnSecondary,
    secondaryContainer = CardamomDarkContainer,
    onSecondaryContainer = CardamomDarkOnContainer,
    tertiary = TurmericDarkTertiary,
    onTertiary = TurmericDarkOnTertiary,
    tertiaryContainer = TurmericDarkContainer,
    onTertiaryContainer = TurmericDarkOnContainer,
    background = ObsidianBackground,
    onBackground = ObsidianOnBackground,
    surface = ObsidianBackground,
    onSurface = ObsidianOnBackground,
    surfaceVariant = ObsidianSurfaceContainer,
    onSurfaceVariant = ObsidianMuted,
    surfaceContainerLowest = ObsidianSurfaceContainerLowest,
    surfaceContainerLow = ObsidianSurfaceContainerLow,
    surfaceContainer = ObsidianSurfaceContainer,
    surfaceContainerHigh = ObsidianSurfaceContainerHigh,
    surfaceContainerHighest = ObsidianSurfaceContainerHighest,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineVariant,
)

val TwiggyShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun TwiggyGenieTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    // Intentionally preserve cohesive Warm Saffron & Cardamom brand identity over generic wallpaper hues
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = TwiggyTypography,
        shapes = TwiggyShapes,
        content = content,
    )
}
