package com.newtv.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 手机形态设计 token：对标主流视频 App（腾讯/爱奇艺/优酷）的浅色视觉。
 * 显式给出 surfaceContainer* 全套色值，避免 Material3 默认 expressive 紫灰底色渗入。
 */
val BrandBlue = Color(0xFF1F6BFF)
val BrandBlueDark = Color(0xFF1554D6)
val BrandBlueSoft = Color(0xFFEAF2FF)
val AccentOrange = Color(0xFFFF7A00)
val AccentOrangeSoft = Color(0xFFFFF3E6)
val AccentRed = Color(0xFFEF4444)
val AccentRedSoft = Color(0xFFFEF2F2)
val Ink = Color(0xFF111827)
val InkSecondary = Color(0xFF4B5563)
val InkTertiary = Color(0xFF9CA3AF)
val LineGray = Color(0xFFEEF0F3)
val FillGray = Color(0xFFF4F5F7)
val FillGrayDeep = Color(0xFFE9ECF1)

private val LightColors = lightColorScheme(
    primary = BrandBlue,
    onPrimary = Color.White,
    primaryContainer = BrandBlueSoft,
    onPrimaryContainer = BrandBlueDark,
    secondary = Color(0xFF4B5563),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEEF2F7),
    onSecondaryContainer = Ink,
    tertiary = AccentOrange,
    onTertiary = Color.White,
    tertiaryContainer = AccentOrangeSoft,
    onTertiaryContainer = Color(0xFF9A4A00),
    background = Color(0xFFF7F8FA),
    onBackground = Ink,
    surface = Color.White,
    onSurface = Ink,
    surfaceVariant = FillGray,
    onSurfaceVariant = InkSecondary,
    surfaceTint = Color.Transparent,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFBFBFC),
    surfaceContainer = FillGray,
    surfaceContainerHigh = FillGray,
    surfaceContainerHighest = FillGrayDeep,
    surfaceBright = Color.White,
    surfaceDim = Color(0xFFE5E7EB),
    inverseSurface = Color(0xFF1F2937),
    inverseOnSurface = Color.White,
    outline = Color(0xFFDDE1E7),
    outlineVariant = LineGray,
    error = AccentRed,
    onError = Color.White,
    errorContainer = AccentRedSoft,
    onErrorContainer = Color(0xFFB91C1C),
    scrim = Color.Black,
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

private fun style(size: Int, line: Int, weight: FontWeight) = TextStyle(
    fontFamily = FontFamily.Default,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = 0.sp,
)

private val AppTypography = Typography(
    displayLarge = style(32, 40, FontWeight.Bold),
    displayMedium = style(28, 36, FontWeight.Bold),
    displaySmall = style(24, 32, FontWeight.Bold),
    headlineLarge = style(24, 32, FontWeight.SemiBold),
    headlineMedium = style(22, 30, FontWeight.SemiBold),
    headlineSmall = style(20, 28, FontWeight.SemiBold),
    titleLarge = style(18, 25, FontWeight.SemiBold),
    titleMedium = style(16, 22, FontWeight.SemiBold),
    titleSmall = style(14, 20, FontWeight.SemiBold),
    bodyLarge = style(15, 22, FontWeight.Normal),
    bodyMedium = style(14, 20, FontWeight.Normal),
    bodySmall = style(12, 17, FontWeight.Normal),
    labelLarge = style(14, 20, FontWeight.Medium),
    labelMedium = style(12, 16, FontWeight.Medium),
    labelSmall = style(10, 14, FontWeight.Medium),
)

@Composable
fun NewTvTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
