package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val IronlockDarkColorScheme = darkColorScheme(
    primary = AmberGold,
    onPrimary = AmberGoldDark,
    primaryContainer = AmberContainer,
    onPrimaryContainer = AmberOnContainer,
    secondary = VaultEmerald,
    onSecondary = EmeraldDark,
    secondaryContainer = EmeraldContainer,
    onSecondaryContainer = EmeraldOnContainer,
    tertiary = AmberGoldBright,
    onTertiary = AmberGoldDark,
    error = SignalCrimson,
    onError = ObsidianBg,
    errorContainer = CrimsonContainer,
    onErrorContainer = CrimsonOnContainer,
    background = ObsidianBg,
    onBackground = ObsidianTextPrimary,
    surface = ObsidianSurface,
    onSurface = ObsidianTextPrimary,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = ObsidianTextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceElevated,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    surfaceContainerHighest = ObsidianSurfaceHigh,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineSubtle,
)

private val IronlockLightColorScheme = lightColorScheme(
    primary = AmberBronzeLight,
    onPrimary = SlateSurface,
    primaryContainer = AmberLightContainer,
    onPrimaryContainer = AmberLightOnContainer,
    secondary = EmeraldLight,
    onSecondary = SlateSurface,
    secondaryContainer = EmeraldLightContainer,
    onSecondaryContainer = EmeraldLightOnContainer,
    tertiary = AmberGold,
    onTertiary = AmberGoldDark,
    error = CrimsonLight,
    onError = SlateSurface,
    errorContainer = CrimsonLightContainer,
    onErrorContainer = CrimsonLightOnContainer,
    background = SlateBg,
    onBackground = SlateTextPrimary,
    surface = SlateSurface,
    onSurface = SlateTextPrimary,
    surfaceVariant = SlateSurfaceElevated,
    onSurfaceVariant = SlateTextSecondary,
    surfaceContainerLowest = SlateSurface,
    surfaceContainerLow = SlateBg,
    surfaceContainer = SlateSurfaceElevated,
    surfaceContainerHigh = SlateSurfaceHigh,
    surfaceContainerHighest = SlateSurfaceHigh,
    outline = SlateOutline,
    outlineVariant = SlateOutlineSubtle,
)

private val IronlockShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun IronlockTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) IronlockDarkColorScheme else IronlockLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = IronlockShapes,
        content = content,
    )
}
