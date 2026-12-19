/*
 * TOP10 榜单行：视觉对齐 JetStreamCompose 的 Top10MoviesList（主流视频 App 标志性元素）。
 * 用带大序号的横排卡片 + 焦点边框，复用已验证的 tv-material Surface API 降低编译风险。
 */
package com.newtv.ui.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.newtv.ui.data.Media
import com.newtv.ui.theme.CardShape

@Composable
fun Top10Row(
    title: String,
    items: List<Media>,
    onClick: (Media) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(title, style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(start = 48.dp, top = 16.dp, bottom = 12.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 48.dp)) {
            itemsIndexed(items.take(10)) { index, item ->
                Surface(
                    onClick = { onClick(item) },
                    shape = ClickableSurfaceDefaults.shape(CardShape),
                    border = ClickableSurfaceDefaults.border(
                        focusedBorder = Border(
                            border = BorderStroke(3.dp, MaterialTheme.colorScheme.primary),
                            shape = CardShape,
                        ),
                    ),
                    scale = ClickableSurfaceDefaults.scale(focusedScale = 1.08f),
                    modifier = Modifier.padding(end = 16.dp).width(150.dp),
                ) {
                    Box(modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f)) {
                        Text(
                            "${index + 1}",
                            style = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
                        )
                        Text(
                            item.name,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 2,
                            modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                        )
                    }
                }
            }
        }
    }
}
