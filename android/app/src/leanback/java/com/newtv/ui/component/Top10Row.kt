/*
 * 逐行对齐 tv-samples/JetStreamCompose 的 Top10MoviesList.kt:60-223：
 * 沉浸式 TOP10 榜单——焦点时展示大背景海报(渐变遮罩)+描述，横排卡片带 #序号。
 * ImmersiveListMoviesRow 的焦点/序号逻辑复用 MediaRow(showIndexOverImage=true)。
 */
package com.newtv.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.newtv.ui.data.Media

@Composable
fun Top10Row(
    title: String,
    items: List<Media>,
    onClick: (Media) -> Unit,
    modifier: Modifier = Modifier,
) {
    val top = items.take(10)
    if (top.isEmpty()) return
    var isListFocused by remember { mutableStateOf(false) }
    var selected by remember(top) { mutableStateOf(top.first()) }
    val gradientColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)

    Box(modifier = modifier, contentAlignment = Alignment.BottomStart) {
        // 焦点时的大背景海报 + 渐变遮罩（对齐官方 Background + gradientOverlay）
        AnimatedVisibility(
            visible = isListFocused,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
            modifier = Modifier.height(432.dp).gradientOverlay(gradientColor),
        ) {
            Crossfade(targetState = selected, label = "posterCrossfade") { media ->
                PosterImage(media = media, modifier = Modifier.fillMaxSize())
            }
        }
        Column {
            if (isListFocused) {
                Column(modifier = Modifier.padding(start = 48.dp, bottom = 40.dp)) {
                    Text(selected.name, style = MaterialTheme.typography.displaySmall)
                    Text(selected.remarks, style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                        fontWeight = FontWeight.Light)
                }
            }
            // 榜单横排：焦点序号覆盖海报（官方 showIndexOverImage 同款）
            MediaRow(
                title = if (isListFocused) "" else title,
                items = top,
                onMediaClick = onClick,
                showIndexOverImage = true,
                onItemFocused = { selected = it },
                modifier = Modifier.onFocusChanged { isListFocused = it.hasFocus },
            )
        }
    }
}

/** 对齐官方 Top10MoviesList.kt:185-223 的三重渐变遮罩。 */
private fun Modifier.gradientOverlay(gradientColor: Color): Modifier = drawWithCache {
    val horizontal = Brush.horizontalGradient(
        listOf(gradientColor, Color.Transparent),
        startX = size.width.times(0.2f), endX = size.width.times(0.7f),
    )
    val vertical = Brush.verticalGradient(
        listOf(Color.Transparent, gradientColor),
        endY = size.width.times(0.3f),
    )
    val linear = Brush.linearGradient(
        listOf(gradientColor, Color.Transparent),
        start = Offset(size.width.times(0.2f), size.height.times(0.5f)),
        end = Offset(size.width.times(0.9f), 0f),
    )
    onDrawWithContent {
        drawContent()
        drawRect(horizontal)
        drawRect(vertical)
        drawRect(linear)
    }
}
