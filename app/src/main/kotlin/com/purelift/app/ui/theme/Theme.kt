package com.purelift.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.purelift.app.R

val SpaceGroteskFamily = FontFamily(
    Font(R.font.space_grotesk_regular, FontWeight.Normal),
    Font(R.font.space_grotesk_medium, FontWeight.Medium),
    Font(R.font.space_grotesk_medium, FontWeight.SemiBold),
    Font(R.font.space_grotesk_bold, FontWeight.Bold),
)

val InterFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

val JetBrainsMonoFamily = FontFamily(
    Font(R.font.jetbrains_mono_regular, FontWeight.Normal),
    Font(R.font.jetbrains_mono_medium, FontWeight.Medium),
    Font(R.font.jetbrains_mono_bold, FontWeight.Bold),
)

val LocalIsDarkTheme = compositionLocalOf { false }

object PureLiftColors {
    // Swiss Editorial Light tokens
    val AlabasterCanvas = Color(0xFFF3F2ED)
    val PaperWhite = Color(0xFFFFFFFF)
    val AlabasterInset = Color(0xFFE9E7DF)
    val HairlineLight = Color(0xFFDCD9CE)
    val InkBlack = Color(0xFF111214)
    val InkMuted = Color(0xFF6B6A65)

    // Monolith Dark tokens
    val MonolithCanvas = Color(0xFF0B0B0D)
    val MonolithBlack = Color(0xFF111214)
    val MonolithSurface = Color(0xFF1D1F24)
    val MonolithCardDark = Color(0xFF16171C)
    val MonolithBorder = Color(0xFF2B2D34)
    val MonolithText = Color(0xFFF7F6F2)
    val MonolithMuted = Color(0xFF8C8E94)

    // Single signal accent: Vermilion
    val Vermilion = Color(0xFFFF4A1C)
    val VermilionLightDim = Color(0xFFFFECE6)
    val VermilionDarkDim = Color(0xFF3A160D)

    // Phase & semantic accents kept restrained to Swiss palette
    val AmoledBlack = MonolithCanvas
    val SurfaceDark = Color(0xFF121316)
    val SurfaceElevated = MonolithCardDark
    val SurfaceHighlight = Color(0xFF202229)
    val SurfaceHighest = Color(0xFF2A2C35)

    val ElectricBlue = Vermilion
    val ElectricBlueDim = VermilionDarkDim
    val CobaltPillBg = Color(0xFF111214)
    val CobaltPillFg = MonolithText

    val Amber = Vermilion
    val AmberDim = VermilionDarkDim
    val Emerald = Color(0xFF16A34A)
    val EmeraldDim = Color(0xFF102A1A)
    val EmeraldLightDim = Color(0xFFE8F7EE)
    val WarmupOrange = Color(0xFFD95B26)
    val WarmupOrangeDim = Color(0xFFFFEFE8)
    val WarmupOrangeDarkDim = Color(0xFF351A10)
    val CooldownViolet = Color(0xFF52525B)
    val CooldownVioletDim = Color(0xFFECEBE6)
    val CooldownVioletDarkDim = Color(0xFF23252C)
    val DangerRed = Color(0xFFDC2626)
    val DangerRedDim = Color(0xFF361518)
    val DangerRedLightDim = Color(0xFFFEECEB)

    val MutedText = InkMuted
    val BorderDark = Color(0xFF323540)
    val BorderHairline = Color(0xFF24262E)

    val SupersetPalette = listOf(
        Vermilion,
        Color(0xFF111214),
        Color(0xFF6B6A65),
        Color(0xFF16A34A),
        Color(0xFFD97706),
    )

    @Composable
    fun vermilionTint(): Color = if (LocalIsDarkTheme.current) VermilionDarkDim else VermilionLightDim

    @Composable
    fun emeraldTint(): Color = if (LocalIsDarkTheme.current) EmeraldDim else EmeraldLightDim

    @Composable
    fun dangerTint(): Color = if (LocalIsDarkTheme.current) DangerRedDim else DangerRedLightDim

    @Composable
    fun warmupTint(): Color = if (LocalIsDarkTheme.current) WarmupOrangeDarkDim else WarmupOrangeDim

    @Composable
    fun cooldownTint(): Color = if (LocalIsDarkTheme.current) CooldownVioletDarkDim else CooldownVioletDim

    @Composable
    fun mainTint(): Color = if (LocalIsDarkTheme.current) VermilionDarkDim else VermilionLightDim
}

private val SwissLightColorScheme = lightColorScheme(
    primary = PureLiftColors.Vermilion,
    onPrimary = Color.White,
    primaryContainer = PureLiftColors.VermilionLightDim,
    onPrimaryContainer = PureLiftColors.Vermilion,
    secondary = PureLiftColors.InkBlack,
    onSecondary = PureLiftColors.MonolithText,
    secondaryContainer = PureLiftColors.InkBlack,
    onSecondaryContainer = PureLiftColors.MonolithText,
    tertiary = PureLiftColors.Emerald,
    onTertiary = Color.White,
    tertiaryContainer = PureLiftColors.EmeraldLightDim,
    onTertiaryContainer = Color(0xFF14532D),
    background = PureLiftColors.AlabasterCanvas,
    onBackground = PureLiftColors.InkBlack,
    surface = PureLiftColors.PaperWhite,
    onSurface = PureLiftColors.InkBlack,
    surfaceVariant = PureLiftColors.AlabasterInset,
    onSurfaceVariant = PureLiftColors.InkMuted,
    surfaceContainerLowest = PureLiftColors.PaperWhite,
    surfaceContainerLow = Color(0xFFFAF9F6),
    surfaceContainer = PureLiftColors.PaperWhite,
    surfaceContainerHigh = PureLiftColors.AlabasterInset,
    surfaceContainerHighest = Color(0xFFDFDDD3),
    outline = Color(0xFFCFCBC0),
    outlineVariant = PureLiftColors.HairlineLight,
    error = PureLiftColors.DangerRed,
    onError = Color.White,
    errorContainer = PureLiftColors.DangerRedLightDim,
    onErrorContainer = Color(0xFF7F1D1D),
)

private val MonolithDarkColorScheme = darkColorScheme(
    primary = PureLiftColors.Vermilion,
    onPrimary = Color.White,
    primaryContainer = PureLiftColors.VermilionDarkDim,
    onPrimaryContainer = Color(0xFFFFB5A1),
    secondary = PureLiftColors.MonolithText,
    onSecondary = PureLiftColors.MonolithBlack,
    secondaryContainer = PureLiftColors.MonolithText,
    onSecondaryContainer = PureLiftColors.MonolithBlack,
    tertiary = PureLiftColors.Emerald,
    onTertiary = Color.Black,
    tertiaryContainer = PureLiftColors.EmeraldDim,
    onTertiaryContainer = Color(0xFFBBF7D0),
    background = PureLiftColors.MonolithCanvas,
    onBackground = PureLiftColors.MonolithText,
    surface = PureLiftColors.SurfaceDark,
    onSurface = PureLiftColors.MonolithText,
    surfaceVariant = PureLiftColors.MonolithCardDark,
    onSurfaceVariant = PureLiftColors.MonolithMuted,
    surfaceContainerLowest = Color(0xFF0E0F12),
    surfaceContainerLow = PureLiftColors.SurfaceDark,
    surfaceContainer = PureLiftColors.MonolithCardDark,
    surfaceContainerHigh = PureLiftColors.SurfaceHighlight,
    surfaceContainerHighest = PureLiftColors.SurfaceHighest,
    outline = PureLiftColors.BorderDark,
    outlineVariant = PureLiftColors.BorderHairline,
    error = PureLiftColors.DangerRed,
    onError = Color.White,
    errorContainer = PureLiftColors.DangerRedDim,
    onErrorContainer = Color(0xFFFECACA),
)

private val PureLiftTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = SpaceGroteskFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 38.sp,
        letterSpacing = (-1.2).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = SpaceGroteskFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.9).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = SpaceGroteskFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 27.sp,
        letterSpacing = (-0.6).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = SpaceGroteskFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 19.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.4).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = SpaceGroteskFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 21.sp,
        letterSpacing = (-0.2).sp,
    ),
    titleSmall = TextStyle(
        fontFamily = InterFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 19.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = InterFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = InterFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        lineHeight = 17.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = InterFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontFeatureSettings = "tnum",
    ),
    labelMedium = TextStyle(
        fontFamily = JetBrainsMonoFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.5.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.4.sp,
        fontFeatureSettings = "tnum",
    ),
    labelSmall = TextStyle(
        fontFamily = JetBrainsMonoFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 10.5.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.6.sp,
        fontFeatureSettings = "tnum",
    ),
)

val MonoTextStyle = TextStyle(
    fontFamily = JetBrainsMonoFamily,
    fontFeatureSettings = "tnum",
)

@Composable
fun PureLiftTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalIsDarkTheme provides darkTheme) {
        MaterialTheme(
            colorScheme = if (darkTheme) MonolithDarkColorScheme else SwissLightColorScheme,
            typography = PureLiftTypography,
            content = content,
        )
    }
}
