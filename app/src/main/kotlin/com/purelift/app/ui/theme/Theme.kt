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
    val SurfaceDark = Color(0xFF0A0D14)
    val SurfaceElevated = Color(0xFF111722)
    val SurfaceHighlight = Color(0xFF1A2232)
    val SurfaceHighest = Color(0xFF232E42)

    val ElectricBlue = Color(0xFF3B82F6)
    val ElectricBlueDim = Color(0xFF172C52)
    val CobaltPillBg = Color(0xFF182742)
    val CobaltPillFg = Color(0xFF93C5FD)

    val Amber = Color(0xFFF59E0B)
    val AmberDim = Color(0xFF3A280A)
    val Emerald = Color(0xFF22C55E)
    val EmeraldDim = Color(0xFF0D2E1A)
    val WarmupOrange = Color(0xFFFB923C)
    val WarmupOrangeDim = Color(0xFF331C0D)
    val CooldownViolet = Color(0xFFA78BFA)
    val CooldownVioletDim = Color(0xFF241B3E)
    val DangerRed = Color(0xFFF43F5E)
    val DangerRedDim = Color(0xFF38141E)

    val MutedText = Color(0xFF8C98AB)
    val BorderDark = Color(0xFF2B3548)
    val BorderHairline = Color(0xFF1D2636)

    val SupersetPalette = listOf(
        Color(0xFF38BDF8),
        Color(0xFFF59E0B),
        Color(0xFFA78BFA),
        Color(0xFF22C55E),
        Color(0xFFFB7185),
    )
}

private val AmoledColorScheme = darkColorScheme(
    primary = PureLiftColors.ElectricBlue,
    onPrimary = Color.White,
    primaryContainer = PureLiftColors.ElectricBlueDim,
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = Color(0xFF94A3B8),
    onSecondary = Color(0xFF0B1220),
    secondaryContainer = PureLiftColors.CobaltPillBg,
    onSecondaryContainer = PureLiftColors.CobaltPillFg,
    tertiary = PureLiftColors.Emerald,
    onTertiary = Color(0xFF052E16),
    tertiaryContainer = PureLiftColors.EmeraldDim,
    onTertiaryContainer = Color(0xFFBBF7D0),
    background = PureLiftColors.AmoledBlack,
    onBackground = Color(0xFFF3F6FB),
    surface = PureLiftColors.SurfaceDark,
    onSurface = Color(0xFFF3F6FB),
    surfaceVariant = PureLiftColors.SurfaceElevated,
    onSurfaceVariant = PureLiftColors.MutedText,
    surfaceContainerLowest = Color(0xFF05070B),
    surfaceContainerLow = Color(0xFF0D1119),
    surfaceContainer = PureLiftColors.SurfaceElevated,
    surfaceContainerHigh = PureLiftColors.SurfaceHighlight,
    surfaceContainerHighest = PureLiftColors.SurfaceHighest,
    outline = PureLiftColors.BorderDark,
    outlineVariant = PureLiftColors.BorderHairline,
    error = PureLiftColors.DangerRed,
    onError = Color.White,
    errorContainer = PureLiftColors.DangerRedDim,
    onErrorContainer = Color(0xFFFFD6DF),
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF2563EB),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF1E3A8A),
    secondary = Color(0xFF475569),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDBEAFE),
    onSecondaryContainer = Color(0xFF1D4ED8),
    tertiary = Color(0xFF16A34A),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFDCFCE7),
    onTertiaryContainer = Color(0xFF14532D),
    background = Color(0xFFF4F6FA),
    onBackground = Color(0xFF0F172A),
    surface = Color.White,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFEEF2F7),
    onSurfaceVariant = Color(0xFF526176),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF8FAFC),
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFEEF2F7),
    surfaceContainerHighest = Color(0xFFE2E8F0),
    outline = Color(0xFFCBD5E1),
    outlineVariant = Color(0xFFE2E8F0),
    error = Color(0xFFE11D48),
    onError = Color.White,
    errorContainer = Color(0xFFFFE4E6),
    onErrorContainer = Color(0xFF881337),
)

private val PureLiftTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.5).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 19.sp,
        lineHeight = 25.sp,
        letterSpacing = (-0.2).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        lineHeight = 17.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontFeatureSettings = "tnum",
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontFeatureSettings = "tnum",
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.3.sp,
        fontFeatureSettings = "tnum",
    ),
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
