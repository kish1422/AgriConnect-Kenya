package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val LightColors = lightColorScheme(
    primary = ForestDeep,
    onPrimary = PureWhite,
    primaryContainer = ForestContainer,
    onPrimaryContainer = OnForestContainer,
    secondary = FreshGreen,
    onSecondary = PureWhite,
    secondaryContainer = FreshGreenContainer,
    onSecondaryContainer = OnFreshGreenContainer,
    tertiary = HarvestGold,
    onTertiary = CharcoalText,
    tertiaryContainer = HarvestGoldSoft,
    onTertiaryContainer = OnHarvestGoldSoft,
    background = WarmCanvas,
    onBackground = CharcoalText,
    surface = SurfaceCard,
    onSurface = CharcoalText,
    surfaceVariant = EarthSand,
    onSurfaceVariant = MutedText,
    outline = OutlineStrong,
    outlineVariant = OutlineSubtle,
    error = BelowCostRed,
    onError = PureWhite,
    errorContainer = BelowCostBg,
    onErrorContainer = BelowCostRed,
    surfaceContainerLowest = PureWhite,
    surfaceContainerLow = WarmCanvas,
    surfaceContainer = SurfaceMuted,
    surfaceContainerHigh = EarthSand,
)

private val DarkColors = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = ForestDeep,
    onPrimaryContainer = ForestContainer,
    secondary = DarkSecondary,
    onSecondary = DarkOnPrimary,
    secondaryContainer = DarkSurfaceVariant,
    onSecondaryContainer = ForestContainer,
    tertiary = DarkTertiary,
    onTertiary = CharcoalText,
    tertiaryContainer = OnHarvestGoldSoft,
    onTertiaryContainer = HarvestGoldSoft,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnBackground,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = DarkSurfaceVariant,
    error = BelowCostRed,
    onError = PureWhite,
    surfaceContainerLowest = DarkBackground,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurfaceVariant,
    surfaceContainerHigh = DarkSurfaceVariant,
)

val AgriShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun AgriConnectTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColors else LightColors
    MaterialTheme(
        colorScheme = colorScheme,
        typography = AgriTypography,
        shapes = AgriShapes,
        content = content,
    )
}
