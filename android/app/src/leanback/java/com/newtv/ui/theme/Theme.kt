/*
 * 严格对齐 tv-samples/JetStreamCompose 的 presentation/theme/Theme.kt + res/values/colors.xml。
 * 色值逐项取自官方 colors.xml（本项目无对应 color 资源，直接用 Color 常量）。
 */
package com.newtv.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

/** 官方案例 colors.xml 全量色板（darkColorScheme 所有字段） */
private val TvColorScheme = darkColorScheme(
    primary = Color(0xFFA8C8FF),
    onPrimary = Color(0xFF003062),
    primaryContainer = Color(0xFF00468A),
    onPrimaryContainer = Color(0xFFD6E3FF),
    secondary = Color(0xFFBDC7DC),
    onSecondary = Color(0xFF273141),
    secondaryContainer = Color(0xFF3E4758),
    onSecondaryContainer = Color(0xFFD9E3F8),
    tertiary = Color(0xFFDCBCE1),
    onTertiary = Color(0xFF3E2845),
    tertiaryContainer = Color(0xFF563E5C),
    onTertiaryContainer = Color(0xFFF9D8FE),
    background = Color(0xFF1A1C1E),
    onBackground = Color(0xFFE3E2E6),
    surface = Color(0xFF1A1C1E),
    onSurface = Color(0xFFE3E2E6),
    surfaceVariant = Color(0xFF43474E),
    onSurfaceVariant = Color(0xFFC4C6CF),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFB4AB),
    border = Color(0xFF8E9099),
)

@Composable
fun NewTvTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = TvColorScheme) {
        // 对齐官方 MainActivity.kt:45-47：tv.material3 的 Text 默认取 LocalContentColor，
        // 不提供 onSurface 时文字是黑色，画在深色 surface 上完全不可见（首页黑屏根因）。
        CompositionLocalProvider(LocalContentColor provides TvColorScheme.onSurface) {
            content()
        }
    }
}
