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

@Immutable
data class FinCheckSemanticColors(
    val greenFlagAccent: Color,
    val greenFlagBg: Color,
    val greenFlagBorder: Color,
    val redFlagAccent: Color,
    val redFlagBg: Color,
    val redFlagBorder: Color,
    val summaryAccent: Color,
    val summaryBg: Color,
    val summaryBorder: Color
)

private val LightSemanticColors = FinCheckSemanticColors(
    greenFlagAccent = GreenFlagAccentLight,
    greenFlagBg = GreenFlagBgLight,
    greenFlagBorder = GreenFlagBorderLight,
    redFlagAccent = RedFlagAccentLight,
    redFlagBg = RedFlagBgLight,
    redFlagBorder = RedFlagBorderLight,
    summaryAccent = SummaryAccentLight,
    summaryBg = SummaryBgLight,
    summaryBorder = SummaryBorderLight
)

private val DarkSemanticColors = FinCheckSemanticColors(
    greenFlagAccent = GreenFlagAccentDark,
    greenFlagBg = GreenFlagBgDark,
    greenFlagBorder = GreenFlagBorderDark,
    redFlagAccent = RedFlagAccentDark,
    redFlagBg = RedFlagBgDark,
    redFlagBorder = RedFlagBorderDark,
    summaryAccent = SummaryAccentDark,
    summaryBg = SummaryBgDark,
    summaryBorder = SummaryBorderDark
)

val LocalFinCheckColors = staticCompositionLocalOf { LightSemanticColors }

private val LightColorScheme = lightColorScheme(
    primary = ForestEmerald,
    onPrimary = Color.White,
    primaryContainer = SoftMintSurface,
    onPrimaryContainer = DeepMintText,
    secondary = WarmGold,
    onSecondary = Color.White,
    secondaryContainer = SoftGoldSurface,
    onSecondaryContainer = InkDark,
    tertiary = SlateTeal,
    onTertiary = Color.White,
    tertiaryContainer = SoftSlateSurface,
    onTertiaryContainer = SlateTeal,
    background = ParchmentBg,
    onBackground = InkDark,
    surface = CrispSurface,
    onSurface = InkDark,
    surfaceVariant = SoftSurfaceVariant,
    onSurfaceVariant = MutedInk,
    outline = SubtleOutline,
    error = RedFlagAccentLight,
    onError = Color.White,
    errorContainer = RedFlagBgLight,
    onErrorContainer = RedFlagAccentLight
)

private val DarkColorScheme = darkColorScheme(
    primary = MintEmerald,
    onPrimary = ForestEmeraldDark,
    primaryContainer = ForestEmerald,
    onPrimaryContainer = SoftMintSurface,
    secondary = LightGoldAccent,
    onSecondary = ObsidianBg,
    secondaryContainer = Color(0xFF42310B),
    onSecondaryContainer = SoftGoldSurface,
    tertiary = LightBlueAccent,
    onTertiary = ObsidianBg,
    tertiaryContainer = SummaryBgDark,
    onTertiaryContainer = SummaryBorderLight,
    background = ObsidianBg,
    onBackground = CrispIvory,
    surface = ObsidianSurface,
    onSurface = CrispIvory,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = MutedIvory,
    outline = DarkOutline,
    error = RedFlagAccentDark,
    onError = ObsidianBg,
    errorContainer = RedFlagBgDark,
    onErrorContainer = RedFlagBorderLight
)

val FinCheckShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun FinCheckTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val semanticColors = if (darkTheme) DarkSemanticColors else LightSemanticColors

    CompositionLocalProvider(LocalFinCheckColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = FinCheckTypography,
            shapes = FinCheckShapes,
            content = content
        )
    }
}
