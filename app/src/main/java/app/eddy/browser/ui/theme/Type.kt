package app.eddy.browser.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.eddy.browser.R

/** Bundled local Inter font family for crisp headings and readable dense lists. */
val InterFontFamily = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.Medium),
    Font(R.font.inter, FontWeight.SemiBold),
    Font(R.font.inter, FontWeight.Bold),
)

/** Bundled local JetBrains Mono font family for code, metrics, tokens, and genomic coordinates. */
val MonoFontFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium),
    Font(R.font.jetbrains_mono, FontWeight.SemiBold),
)

private val base = Typography()

/** Clean Inter typography with tight heading spacing for high-signal studio hierarchy. */
val EddyTypography = base.copy(
    displayLarge = base.displayLarge.copy(fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, letterSpacing = (-1.4).sp),
    displayMedium = base.displayMedium.copy(fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, letterSpacing = (-1.0).sp),
    displaySmall = base.displaySmall.copy(fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.6).sp),
    headlineLarge = base.headlineLarge.copy(fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.4).sp),
    headlineMedium = base.headlineMedium.copy(fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp),
    headlineSmall = base.headlineSmall.copy(fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
    titleLarge = base.titleLarge.copy(fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.25).sp),
    titleMedium = base.titleMedium.copy(fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.15).sp),
    titleSmall = base.titleSmall.copy(fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.1).sp),
    bodyLarge = base.bodyLarge.copy(fontFamily = InterFontFamily),
    bodyMedium = base.bodyMedium.copy(fontFamily = InterFontFamily),
    bodySmall = base.bodySmall.copy(fontFamily = InterFontFamily),
    labelLarge = base.labelLarge.copy(fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold),
    labelMedium = base.labelMedium.copy(fontFamily = InterFontFamily, fontWeight = FontWeight.Medium),
    labelSmall = base.labelSmall.copy(fontFamily = InterFontFamily, fontWeight = FontWeight.Medium),
)

val UrlTextStyle = TextStyle(
    fontFamily = InterFontFamily,
    fontSize = 16.sp,
    lineHeight = 22.sp,
    fontWeight = FontWeight.Medium,
)
