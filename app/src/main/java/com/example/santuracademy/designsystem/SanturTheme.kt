package com.example.santuracademy.designsystem

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R

// Persian Conservatory & Santur Walnut Palette (Adult Default)
object SanturColors {
    val DeepTurquoise = Color(0xFF14585F)
    val DeepTurquoiseDark = Color(0xFF0E3F45)
    val SoftTurquoiseTint = Color(0xFFD7ECEE)
    val WalnutAmber = Color(0xFF8F5222)
    val WarmWalnutSurface = Color(0xFFF6E8D8)
    val BurnishedGold = Color(0xFFC58A2B)
    val SoftGoldTint = Color(0xFFFBF1D8)
    val AlabasterBackground = Color(0xFFFAF7F2)
    val ParchmentSurface = Color(0xFFFFFFFF)
    val SandSurfaceVariant = Color(0xFFF0E9DF)
    val InkPrimary = Color(0xFF1A2327)
    val InkMuted = Color(0xFF536066)
    val OutlineSand = Color(0xFFD5CBBF)

    // Child Storybook Vibrant Accents
    val ChildSkyTeal = Color(0xFF0D7C7B)
    val ChildMintTint = Color(0xFFD9F3EE)
    val ChildApricotCoral = Color(0xFFD96432)
    val ChildPeachTint = Color(0xFFFFE9DB)
    val ChildSunnySaffron = Color(0xFFD89216)
    val ChildCreamBackground = Color(0xFFFFFBF2)

    // Semantic Status
    val PlaceholderAmberBg = Color(0xFFFFF3DC)
    val PlaceholderAmberBorder = Color(0xFFC77D18)
    val PlaceholderAmberText = Color(0xFF6E4100)
    val PendingValidationBg = Color(0xFFEDE8F8)
    val PendingValidationText = Color(0xFF4B367C)
    val SuccessJadeBg = Color(0xFFDCF3E7)
    val SuccessJadeText = Color(0xFF145C39)

    // SANTURA Minimal Dark Studio Tokens (Deep Black / Deep Teal / Deep Blue)
    val StudioDeepBlack = Color(0xFF070C10)
    val StudioSurfaceDark = Color(0xFF0E161C)
    val StudioSurfaceElevated = Color(0xFF14212A)
    val StudioBorderSubtle = Color(0xFF203542)
    val StudioDeepTeal = Color(0xFF127A82)
    val StudioBrightTeal = Color(0xFF2CC5BE)
    val StudioDeepBlue = Color(0xFF154A73)
    val StudioAccentBlue = Color(0xFF4BA3E3)
    val StudioTextPrimary = Color(0xFFF0F6F8)
    val StudioTextMuted = Color(0xFF93AAB6)
    val StudioAmberWarning = Color(0xFFE0A44B)
    val StudioWarningSurface = Color(0xFF241B0D)
}

/**
 * Explicit typography configuration & fallback metadata (Phase 2-E Task A).
 *
 * Official target font: Dastkhat (https://dastyar.io/dastkhat).
 * Because a legally licensed local `dastkhat.ttf` asset is not present in this repository and
 * Dastkhat is not published on Google Fonts, bundled Vazirmatn is retained as an explicitly
 * documented temporary fallback. Do NOT fake or rename Vazirmatn to Dastkhat.
 */
object SanturTypographyConfig {
    const val TARGET_OFFICIAL_FONT_NAME = "Dastkhat"
    const val TARGET_OFFICIAL_FONT_URL = "https://dastyar.io/dastkhat"
    const val REQUIRED_LOCAL_FONT_PATH = "app/src/main/res/font/dastkhat.ttf"
    const val ACTIVE_FALLBACK_FONT_NAME = "Vazirmatn"
    const val IS_OFFICIAL_DASTKHAT_BUNDLED = false
}

/**
 * Single unified application font family across all Persian and Latin text.
 * Maps all standard weights explicitly so bold/semibold text never silently falls back to Roboto.
 */
val SanturAppFontFamily = FontFamily(
    Font(R.font.vazirmatn, FontWeight.Light),
    Font(R.font.vazirmatn, FontWeight.Normal),
    Font(R.font.vazirmatn, FontWeight.Medium),
    Font(R.font.vazirmatn, FontWeight.SemiBold),
    Font(R.font.vazirmatn, FontWeight.Bold),
    Font(R.font.vazirmatn, FontWeight.ExtraBold)
)

// Backward-compatible alias retained for existing references
val VazirmatnFontFamily: FontFamily = SanturAppFontFamily

private val AdultLightColorScheme = lightColorScheme(
    primary = SanturColors.DeepTurquoise,
    onPrimary = Color.White,
    primaryContainer = SanturColors.SoftTurquoiseTint,
    onPrimaryContainer = SanturColors.DeepTurquoiseDark,
    secondary = SanturColors.WalnutAmber,
    onSecondary = Color.White,
    secondaryContainer = SanturColors.WarmWalnutSurface,
    onSecondaryContainer = Color(0xFF472509),
    tertiary = SanturColors.BurnishedGold,
    onTertiary = Color.White,
    tertiaryContainer = SanturColors.SoftGoldTint,
    onTertiaryContainer = Color(0xFF4A3104),
    background = SanturColors.AlabasterBackground,
    onBackground = SanturColors.InkPrimary,
    surface = SanturColors.ParchmentSurface,
    onSurface = SanturColors.InkPrimary,
    surfaceVariant = SanturColors.SandSurfaceVariant,
    onSurfaceVariant = SanturColors.InkMuted,
    outline = SanturColors.OutlineSand
)

private val ChildLightColorScheme = lightColorScheme(
    primary = SanturColors.ChildSkyTeal,
    onPrimary = Color.White,
    primaryContainer = SanturColors.ChildMintTint,
    onPrimaryContainer = Color(0xFF074444),
    secondary = SanturColors.ChildApricotCoral,
    onSecondary = Color.White,
    secondaryContainer = SanturColors.ChildPeachTint,
    onSecondaryContainer = Color(0xFF6B280C),
    tertiary = SanturColors.ChildSunnySaffron,
    onTertiary = Color.White,
    tertiaryContainer = SanturColors.SoftGoldTint,
    onTertiaryContainer = Color(0xFF5A3900),
    background = SanturColors.ChildCreamBackground,
    onBackground = SanturColors.InkPrimary,
    surface = SanturColors.ParchmentSurface,
    onSurface = SanturColors.InkPrimary,
    surfaceVariant = Color(0xFFF6EFE4),
    onSurfaceVariant = SanturColors.InkMuted,
    outline = Color(0xFFDCCFC0)
)

private val SanturDarkColorScheme = darkColorScheme(
    primary = Color(0xFF6BC5CE),
    onPrimary = Color(0xFF00363B),
    primaryContainer = Color(0xFF0E4D54),
    onPrimaryContainer = Color(0xFFD7ECEE),
    secondary = Color(0xFFE5A974),
    onSecondary = Color(0xFF462407),
    background = Color(0xFF13191C),
    onBackground = Color(0xFFECE6DE),
    surface = Color(0xFF1B2327),
    onSurface = Color(0xFFECE6DE),
    surfaceVariant = Color(0xFF283238),
    onSurfaceVariant = Color(0xFFC2C9CD)
)

internal fun buildSanturTypography(isChildMode: Boolean): Typography {
    val bodyScale = if (isChildMode) 1.06f else 1.0f
    return Typography(
        displayLarge = TextStyle(
            fontFamily = SanturAppFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = (40 * bodyScale).sp,
            lineHeight = (48 * bodyScale).sp
        ),
        displayMedium = TextStyle(
            fontFamily = SanturAppFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = (34 * bodyScale).sp,
            lineHeight = (42 * bodyScale).sp
        ),
        displaySmall = TextStyle(
            fontFamily = SanturAppFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = (30 * bodyScale).sp,
            lineHeight = (38 * bodyScale).sp
        ),
        headlineLarge = TextStyle(
            fontFamily = SanturAppFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = (28 * bodyScale).sp,
            lineHeight = (36 * bodyScale).sp
        ),
        headlineMedium = TextStyle(
            fontFamily = SanturAppFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = (24 * bodyScale).sp,
            lineHeight = (32 * bodyScale).sp
        ),
        headlineSmall = TextStyle(
            fontFamily = SanturAppFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = (20 * bodyScale).sp,
            lineHeight = (28 * bodyScale).sp
        ),
        titleLarge = TextStyle(
            fontFamily = SanturAppFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = (18 * bodyScale).sp,
            lineHeight = (26 * bodyScale).sp
        ),
        titleMedium = TextStyle(
            fontFamily = SanturAppFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = (16 * bodyScale).sp,
            lineHeight = (24 * bodyScale).sp
        ),
        titleSmall = TextStyle(
            fontFamily = SanturAppFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = (14 * bodyScale).sp,
            lineHeight = (20 * bodyScale).sp
        ),
        bodyLarge = TextStyle(
            fontFamily = SanturAppFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = (15 * bodyScale).sp,
            lineHeight = (24 * bodyScale).sp
        ),
        bodyMedium = TextStyle(
            fontFamily = SanturAppFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = (14 * bodyScale).sp,
            lineHeight = (22 * bodyScale).sp
        ),
        bodySmall = TextStyle(
            fontFamily = SanturAppFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = (12 * bodyScale).sp,
            lineHeight = (18 * bodyScale).sp
        ),
        labelLarge = TextStyle(
            fontFamily = SanturAppFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = (14 * bodyScale).sp,
            lineHeight = (20 * bodyScale).sp
        ),
        labelMedium = TextStyle(
            fontFamily = SanturAppFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = (12 * bodyScale).sp,
            lineHeight = (16 * bodyScale).sp
        ),
        labelSmall = TextStyle(
            fontFamily = SanturAppFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = (11 * bodyScale).sp,
            lineHeight = (15 * bodyScale).sp
        )
    )
}

private fun buildSanturShapes(isChildMode: Boolean): Shapes {
    val cardRadius = if (isChildMode) 24.dp else 16.dp
    return Shapes(
        small = RoundedCornerShape(10.dp),
        medium = RoundedCornerShape(cardRadius),
        large = RoundedCornerShape(if (isChildMode) 28.dp else 20.dp)
    )
}

@Composable
fun SanturAcademyTheme(
    isChildExperience: Boolean = false,
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        darkTheme -> SanturDarkColorScheme
        isChildExperience -> ChildLightColorScheme
        else -> AdultLightColorScheme
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = buildSanturTypography(isChildExperience),
            shapes = buildSanturShapes(isChildExperience),
            content = content
        )
    }
}
