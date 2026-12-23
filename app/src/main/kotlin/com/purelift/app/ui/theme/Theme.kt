package com.purelift.app.ui.theme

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

object PureLiftColors {
    val AmoledBlack = Color(0xFF000000)
    val SurfaceDark = Color(0xFF0D1017)
    val SurfaceElevated = Color(0xFF151B24)
    val SurfaceHighlight = Color(0xFF1E2633)
    val ElectricBlue = Color(0xFF2F81F7)
    val ElectricBlueDim = Color(0xFF1B3A6B)
    val Amber = Color(0xFFF59E0B)
    val AmberDim = Color(0xFF422E07)
    val Emerald = Color(0xFF22C55E)
    val EmeraldDim = Color(0xFF0D331B)
    val WarmupOrange = Color(0xFFF97316)
    val WarmupOrangeDim = Color(0xFF3E1D07)
    val CooldownViolet = Color(0xFFA855F7)
    val CooldownVioletDim = Color(0xFF2E1547)
    val DangerRed = Color(0xFFEF4444)
    val MutedText = Color(0xFF8B949E)
    val BorderDark = Color(0xFF262D38)

    val SupersetPalette = listOf(
        Color(0xFF38BDF8),
        Color(0xFFF59E0B),
        Color(0xFFA855F7),
        Color(0xFF22C55E),
        Color(0xFFFB7185),
    )
}

private val AmoledColorScheme = darkColorScheme(
    primary = PureLiftColors.ElectricBlue,
    onPrimary = Color.White,
    primaryContainer = PureLiftColors.ElectricBlueDim,
    onPrimaryContainer = Color(0xFFD6E6FF),
    secondary = PureLiftColors.Amber,
    onSecondary = Color.Black,
    secondaryContainer = PureLiftColors.AmberDim,
    onSecondaryContainer = Color(0xFFFFE4A8),
    tertiary = PureLiftColors.Emerald,
    onTertiary = Color.Black,
    background = PureLiftColors.AmoledBlack,
    onBackground = Color(0xFFF0F6FC),
    surface = PureLiftColors.SurfaceDark,
    onSurface = Color(0xFFF0F6FC),
    surfaceVariant = PureLiftColors.SurfaceElevated,
    onSurfaceVariant = PureLiftColors.MutedText,
    surfaceContainerLowest = PureLiftColors.AmoledBlack,
    surfaceContainerLow = PureLiftColors.SurfaceDark,
    surfaceContainer = PureLiftColors.SurfaceElevated,
    surfaceContainerHigh = PureLiftColors.SurfaceHighlight,
    outline = PureLiftColors.BorderDark,
    error = PureLiftColors.DangerRed,
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF1D6CE0),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD9E7FF),
    onPrimaryContainer = Color(0xFF0A2454),
    secondary = Color(0xFFD97706),
    onSecondary = Color.White,
    background = Color(0xFFF5F7FA),
    onBackground = Color(0xFF0F172A),
    surface = Color.White,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE9EEF5),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFCBD5E1),
    error = Color(0xFFDC2626),
)

private val PureLiftTypography = Typography(
    headlineSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp, fontFeatureSettings = "tnum"),
    labelSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp, fontFeatureSettings = "tnum"),
)

@Composable
fun PureLiftTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) AmoledColorScheme else LightColorScheme,
        typography = PureLiftTypography,
        content = content,
    )
}
