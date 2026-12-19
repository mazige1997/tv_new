/*
 * 结构对齐 tv-samples/JetStreamCompose 的 presentation/theme/Theme.kt：
 * MaterialTheme(colorScheme, shapes, typography) + CompositionLocalProvider。
 */
package com.newtv.ui.theme

import androidx.compose.runtime.Composable
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

/**
 * 配色 token：沿用 JetStreamCompose 深色电视主题（TV 观看场景深色为佳）。
 * 值取自样例 res/values/colors.xml，避免自行臆造配色。
 */
private val TvColorScheme = darkColorScheme(
    primary = androidx.compose.ui.graphics.Color(0xFFA8C8FF),
    onPrimary = androidx.compose.ui.graphics.Color(0xFF003062),
    primaryContainer = androidx.compose.ui.graphics.Color(0xFF00468A),
    onPrimaryContainer = androidx.compose.ui.graphics.Color(0xFFD6E3FF),
    secondary = androidx.compose.ui.graphics.Color(0xFFBDC7DC),
    onSecondary = androidx.compose.ui.graphics.Color(0xFF273141),
    surface = androidx.compose.ui.graphics.Color(0xFF1A1C1E),
    onSurface = androidx.compose.ui.graphics.Color(0xFFE3E2E6),
    surfaceVariant = androidx.compose.ui.graphics.Color(0xFF43474E),
    onSurfaceVariant = androidx.compose.ui.graphics.Color(0xFFC4C6CF),
    background = androidx.compose.ui.graphics.Color(0xFF1A1C1E),
    onBackground = androidx.compose.ui.graphics.Color(0xFFE3E2E6),
)

@Composable
fun NewTvTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = TvColorScheme,
        content = content,
    )
}
