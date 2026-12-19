/*
 * 结构对齐 tv-samples/JetStreamCompose 的 presentation/common/MoviesRow.kt：
 * LazyRow + FocusRequester.createRefs() + focusRestorer + itemsIndexed(key) + onFocusChanged。
 * 焦点由 Compose 原生处理，边界用 focusProperties 停住。
 */
package com.newtv.ui.component

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.newtv.ui.data.Media

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun MediaRow(
    title: String,
    items: List<Media>,
    onMediaClick: (Media) -> Unit,
    modifier: Modifier = Modifier,
) {
    val (row, firstItem) = FocusRequester.createRefs()
    Column(modifier = modifier.focusGroup()) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(start = 48.dp, top = 16.dp, bottom = 12.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .focusRequester(row)
                .focusRestorer { firstItem },
        ) {
            itemsIndexed(items, key = { _, item -> item.id }) { index, item ->
                val itemModifier = if (index == 0) Modifier.focusRequester(firstItem) else Modifier
                MediaCard(
                    modifier = itemModifier
                        .width(160.dp)
                        .focusProperties {
                            left = if (index == 0) FocusRequester.Cancel else FocusRequester.Default
                        },
                    onClick = { onMediaClick(item) },
                    title = {
                        Text(
                            text = item.name,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    },
                ) {
                    androidx.compose.foundation.layout.Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(2f / 3f)
                            .clipCard(),
                        contentAlignment = androidx.compose.ui.Alignment.Center,
                    ) {
                        Text(item.name, style = MaterialTheme.typography.bodyMedium, maxLines = 3)
                    }
                }
            }
        }
    }
}

/** 占位海报的圆角裁剪（真实海报由 coil AsyncImage 填充时替换）。 */
private fun Modifier.clipCard(): Modifier = this.clip(androidx.tv.material3.ShapeDefaults.Medium)
