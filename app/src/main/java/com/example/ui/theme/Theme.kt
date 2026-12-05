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

private val LightColorScheme = lightColorScheme(
    primary = StrawberryPink,
    onPrimary = Color.White,
    primaryContainer = StrawberryPinkLight,
    onPrimaryContainer = BerryPlumDark,
    secondary = CaramelGold,
    onSecondary = CocoaInk,
    secondaryContainer = CaramelGoldLight,
    onSecondaryContainer = CocoaInk,
    tertiary = MintCream,
    onTertiary = Color.White,
    tertiaryContainer = MintCreamLight,
    onTertiaryContainer = Color(0xFF064434),
    background = CreamWhite,
    onBackground = CocoaInk,
    surface = Color.White,
    onSurface = CocoaInk,
    surfaceVariant = SugarFrost,
    onSurfaceVariant = MutedPlum,
    outline = Color(0xFFE2C6D8),
    error = Color(0xFFD9264B),
    onError = Color.White
)

private val DarkColorScheme = darkColorScheme(
    primary = StrawberryPink,
    onPrimary = Color.White,
    primaryContainer = BerryPlumMid,
    onPrimaryContainer = StrawberryPinkLight,
    secondary = CaramelGold,
    onSecondary = CocoaInk,
    secondaryContainer = Color(0xFF573B00),
    onSecondaryContainer = CaramelGoldLight,
    tertiary = MintCream,
    onTertiary = Color(0xFF00291E),
    tertiaryContainer = Color(0xFF0A4A3A),
    onTertiaryContainer = MintCreamLight,
    background = BerryPlumDark,
    onBackground = CreamWhite,
    surface = BerryPlumSurface,
    onSurface = CreamWhite,
    surfaceVariant = BerryPlumMid,
    onSurfaceVariant = Color(0xFFD6B9E8),
    outline = Color(0xFF6B3C8E),
    error = Color(0xFFFF6685),
    onError = BerryPlumDark
)

val CandyShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp)
)

@Composable
fun ClassicCandyTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = CandyShapes,
        content = content
    )
}
