package com.esnaipah.gymapp.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.esnaipah.gymapp.data.ThemeMode

/** Accent únic de l'app: coure. La resta és gairebé monocrom. */
val Copper = Color(0xFFB4643C)
val CopperLight = Color(0xFFE2956B)

private val Light: ColorScheme = lightColorScheme(
    primary = Color(0xFF1C1B1A),
    onPrimary = Color(0xFFF7F5F2),
    primaryContainer = Color(0xFFE9E5DF),
    onPrimaryContainer = Color(0xFF1C1B1A),
    secondary = Copper,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF4E3D8),
    onSecondaryContainer = Color(0xFF4A2412),
    tertiary = Copper,
    background = Color(0xFFF7F5F2),
    onBackground = Color(0xFF1C1B1A),
    surface = Color(0xFFF7F5F2),
    onSurface = Color(0xFF1C1B1A),
    surfaceVariant = Color(0xFFEDEAE5),
    onSurfaceVariant = Color(0xFF5E5A55),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF2EFEA),
    surfaceContainer = Color(0xFFEDEAE5),
    surfaceContainerHigh = Color(0xFFE7E3DD),
    surfaceContainerHighest = Color(0xFFE1DDD6),
    outline = Color(0xFFCAC4BC),
    outlineVariant = Color(0xFFDDD8D1),
    error = Color(0xFFB3261E),
)

private val Dark: ColorScheme = darkColorScheme(
    primary = Color(0xFFF2EFEA),
    onPrimary = Color(0xFF141414),
    primaryContainer = Color(0xFF2A2927),
    onPrimaryContainer = Color(0xFFF2EFEA),
    secondary = CopperLight,
    onSecondary = Color(0xFF2B1206),
    secondaryContainer = Color(0xFF4A2A1A),
    onSecondaryContainer = Color(0xFFF6DCCB),
    tertiary = CopperLight,
    background = Color(0xFF111111),
    onBackground = Color(0xFFEDEAE5),
    surface = Color(0xFF111111),
    onSurface = Color(0xFFEDEAE5),
    surfaceVariant = Color(0xFF242322),
    onSurfaceVariant = Color(0xFFA9A49D),
    surfaceContainerLowest = Color(0xFF0B0B0B),
    surfaceContainerLow = Color(0xFF181818),
    surfaceContainer = Color(0xFF1D1D1C),
    surfaceContainerHigh = Color(0xFF242322),
    surfaceContainerHighest = Color(0xFF2D2C2A),
    outline = Color(0xFF4A4744),
    outlineVariant = Color(0xFF34322F),
    error = Color(0xFFF2B8B5),
)

/** Xifres tabulars (totes amb la mateixa amplada) per als números grans. */
val Numbers = TextStyle(fontFeatureSettings = "tnum", fontWeight = FontWeight.Light)

private val base = Typography()
private val AppTypography = base.copy(
    displayLarge = base.displayLarge.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Light),
    displayMedium = base.displayMedium.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Light),
    displaySmall = base.displaySmall.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Normal),
    headlineLarge = base.headlineLarge.copy(fontWeight = FontWeight.Normal, letterSpacing = (-0.5).sp),
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Normal, letterSpacing = (-0.3).sp),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.Medium),
    labelSmall = base.labelSmall.copy(letterSpacing = 1.2.sp, fontFamily = FontFamily.Default),
)

@Composable
fun GymTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    MaterialTheme(colorScheme = if (dark) Dark else Light, typography = AppTypography, content = content)
}
