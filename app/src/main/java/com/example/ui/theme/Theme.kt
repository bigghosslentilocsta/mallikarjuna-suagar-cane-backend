package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = CaneEmeraldLight,
    onPrimary = DeepForestInk,
    primaryContainer = CaneEmeraldDark,
    onPrimaryContainer = StalkMint,
    secondary = JaggeryGoldLight,
    onSecondary = RoastedAmberInk,
    secondaryContainer = Color(0xFF4A310B),
    onSecondaryContainer = HarvestCream,
    tertiary = TerracottaLight,
    onTertiary = TerracottaInk,
    tertiaryContainer = Color(0xFF561E13),
    onTertiaryContainer = TerracottaTint,
    background = ForestNight,
    onBackground = MistInk,
    surface = ForestSurface,
    onSurface = MistInk,
    surfaceVariant = ForestSurfaceHigh,
    onSurfaceVariant = MistMuted,
    outline = ForestOutline,
    outlineVariant = Color(0xFF2B3A31),
    error = TerracottaLight,
    onError = TerracottaInk,
    errorContainer = DebitRedDarkBg,
    onErrorContainer = TerracottaTint
)

private val LightColorScheme = lightColorScheme(
    primary = CaneEmerald,
    onPrimary = Color.White,
    primaryContainer = StalkMint,
    onPrimaryContainer = DeepForestInk,
    secondary = JaggeryGold,
    onSecondary = Color.White,
    secondaryContainer = HarvestCream,
    onSecondaryContainer = RoastedAmberInk,
    tertiary = TerracottaDebit,
    onTertiary = Color.White,
    tertiaryContainer = TerracottaTint,
    onTertiaryContainer = TerracottaInk,
    background = LedgerPaper,
    onBackground = InkCharcoal,
    surface = CrispSurface,
    onSurface = InkCharcoal,
    surfaceVariant = SoftParchment,
    onSurfaceVariant = MutedSlate,
    outline = Color(0xFF7B827C),
    outlineVariant = WarmDivider,
    error = DebitRed,
    onError = Color.White,
    errorContainer = DebitRedBg,
    onErrorContainer = TerracottaInk
)

@Composable
fun MallikarjunaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
