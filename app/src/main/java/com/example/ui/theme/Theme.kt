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

private val DarkColorScheme = darkColorScheme(
    primary = StayGold,
    onPrimary = Color(0xFF2B1700),
    primaryContainer = StayGoldContainerDark,
    onPrimaryContainer = Color(0xFFFDE68A),
    secondary = StayEmerald,
    onSecondary = Color(0xFF002116),
    secondaryContainer = StayEmeraldContainerDark,
    onSecondaryContainer = Color(0xFFA7F3D0),
    tertiary = StaySky,
    onTertiary = Color(0xFF002B3D),
    tertiaryContainer = StaySkyContainerDark,
    onTertiaryContainer = Color(0xFFBAE6FD),
    background = StayNavyBg,
    onBackground = Color(0xFFF1F5F9),
    surface = StayNavySurface,
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = StayNavySurfaceVariant,
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = StayNavyOutline,
    error = StayCoral,
    onError = Color(0xFF4C0519)
)

private val LightColorScheme = lightColorScheme(
    primary = StayGoldDark,
    onPrimary = Color.White,
    primaryContainer = StayGoldContainerLight,
    onPrimaryContainer = Color(0xFF451A03),
    secondary = StayEmeraldDark,
    onSecondary = Color.White,
    secondaryContainer = StayEmeraldContainerLight,
    onSecondaryContainer = Color(0xFF022C22),
    tertiary = StaySkyDark,
    onTertiary = Color.White,
    tertiaryContainer = StaySkyContainerLight,
    onTertiaryContainer = Color(0xFF082F49),
    background = StayWarmBg,
    onBackground = Color(0xFF0F172A),
    surface = StayWarmSurface,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = StayWarmSurfaceVariant,
    onSurfaceVariant = Color(0xFF475569),
    outline = StayWarmOutline,
    error = StayCoralDark,
    onError = Color.White
)

val StayOsShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp)
)

@Composable
fun StayOsTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = StayOsShapes,
        content = content
    )
}
