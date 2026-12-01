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
    primary = LunaBluePrimary,
    onPrimary = Color.White,
    primaryContainer = LunaBlueContainerDark,
    onPrimaryContainer = Color(0xFFBAE6FD),
    secondary = LunaSuccessGreen,
    onSecondary = Color.White,
    secondaryContainer = LunaSuccessContainerDark,
    onSecondaryContainer = Color(0xFFBBF7D0),
    tertiary = LunaWarningAmber,
    onTertiary = Color.White,
    tertiaryContainer = LunaWarningContainerDark,
    onTertiaryContainer = Color(0xFFFDE68A),
    background = LunaBgDark,
    onBackground = LunaTextDark,
    surface = LunaSurfaceDark,
    onSurface = LunaTextDark,
    surfaceVariant = LunaSurfaceVariantDark,
    onSurfaceVariant = LunaMutedTextDark,
    outline = LunaOutlineDark,
    error = Color(0xFFEF4444),
    onError = Color.White,
    errorContainer = LunaErrorContainerDark,
    onErrorContainer = Color(0xFFFECACA)
)

private val LightColorScheme = lightColorScheme(
    primary = LunaBluePrimary,
    onPrimary = Color.White,
    primaryContainer = LunaBlueContainerLight,
    onPrimaryContainer = Color(0xFF075985),
    secondary = LunaSuccessGreen,
    onSecondary = Color.White,
    secondaryContainer = LunaSuccessContainerLight,
    onSecondaryContainer = Color(0xFF14532D),
    tertiary = LunaWarningAmber,
    onTertiary = Color.White,
    tertiaryContainer = LunaWarningContainerLight,
    onTertiaryContainer = Color(0xFF78350F),
    background = LunaBgLight,
    onBackground = LunaNavyText,
    surface = LunaSurfaceLight,
    onSurface = LunaNavyText,
    surfaceVariant = LunaSurfaceVariantLight,
    onSurfaceVariant = LunaMutedTextLight,
    outline = LunaOutlineLight,
    error = LunaErrorRed,
    onError = Color.White,
    errorContainer = LunaErrorContainerLight,
    onErrorContainer = Color(0xFF7F1D1D)
)

val StayOsShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp)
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
