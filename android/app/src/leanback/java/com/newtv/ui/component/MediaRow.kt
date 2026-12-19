/*
 * 逐行对齐 tv-samples/JetStreamCompose 的 presentation/common/MoviesRow.kt:62-329：
 * ItemDirection(竖版 10.5/16) + AnimatedContent + FocusRequester.createRefs() +
 * focusRestorer + saveFocusedChild + showIndexOverImage(#序号) + 焦点标题淡入 + PosterImage。
 * 焦点由 tv-material 原生处理，边界用 focusProperties 停住。
 */
package com.newtv.ui.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.newtv.ui.data.Media

enum class ItemDirection(val aspectRatio: Float) {
    Vertical(10.5f / 16f),
    Horizontal(16f / 9f);
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun MediaRow(
    title: String,
    items: List<Media>,
    onMediaClick: (Media) -> Unit,
    modifier: Modifier = Modifier,
    itemDirection: ItemDirection = ItemDirection.Vertical,
    showItemTitle: Boolean = true,
    showIndexOverImage: Boolean = false,
    onItemFocused: (Media) -> Unit = {},
) {
    val (lazyRow, firstItem) = remember { FocusRequester.createRefs() }
    val titleStyle = MaterialTheme.typography.headlineLarge.copy(
        fontWeight = FontWeight.Medium, fontSize = 30.sp,
    )

    Column(modifier = modifier.focusGroup()) {
        Text(
            text = title,
            style = titleStyle,
            modifier = Modifier.alpha(1f).padding(start = 48.dp, top = 16.dp, bottom = 16.dp),
        )
        AnimatedContent(targetState = items, label = "") { movieState ->
            LazyRow(
                contentPadding = PaddingValues(horizontal = 48.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier.focusRequester(lazyRow).focusRestorer { firstItem },
            ) {
                itemsIndexed(movieState, key = { _, item -> item.id }) { index, item ->
                    val itemModifier = if (index == 0) Modifier.focusRequester(firstItem) else Modifier
                    MediaRowItem(
                        modifier = itemModifier,
                        index = index,
                        item = item,
                        itemDirection = itemDirection,
                        showItemTitle = showItemTitle,
                        showIndexOverImage = showIndexOverImage,
                        onMediaSelected = {
                            lazyRow.saveFocusedChild()
                            onMediaClick(it)
                        },
                        onItemFocused = onItemFocused,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun MediaRowItem(
    index: Int,
    item: Media,
    onMediaSelected: (Media) -> Unit,
    showItemTitle: Boolean,
    showIndexOverImage: Boolean,
    modifier: Modifier = Modifier,
    itemDirection: ItemDirection = ItemDirection.Vertical,
    onItemFocused: (Media) -> Unit = {},
) {
    var isFocused by remember { mutableStateOf(false) }
    MediaCard(
        onClick = { onMediaSelected(item) },
        title = {
            MediaRowItemText(
                showItemTitle = showItemTitle,
                isItemFocused = isFocused,
                item = item,
            )
        },
        modifier = Modifier
            .onFocusChanged {
                isFocused = it.isFocused
                if (it.isFocused) onItemFocused(item)
            }
            .focusProperties {
                left = if (index == 0) FocusRequester.Cancel else FocusRequester.Default
            }
            .then(modifier),
    ) {
        MediaRowItemImage(
            modifier = Modifier.aspectRatio(itemDirection.aspectRatio),
            showIndexOverImage = showIndexOverImage,
            item = item,
            index = index,
        )
    }
}

@Composable
private fun MediaRowItemImage(
    item: Media,
    showIndexOverImage: Boolean,
    index: Int,
    modifier: Modifier = Modifier,
) {
    Box(contentAlignment = Alignment.CenterStart) {
        PosterImage(
            media = item,
            modifier = modifier.fillMaxWidth().drawWithContent {
                drawContent()
                if (showIndexOverImage) drawRect(color = Color.Black.copy(alpha = 0.1f))
            },
        )
        if (showIndexOverImage) {
            Text(
                modifier = Modifier.padding(16.dp),
                text = "#${index + 1}",
                style = MaterialTheme.typography.displayLarge.copy(
                    shadow = Shadow(offset = Offset(0.5f, 0.5f), blurRadius = 5f),
                    color = Color.White,
                ),
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun MediaRowItemText(
    showItemTitle: Boolean,
    isItemFocused: Boolean,
    item: Media,
    modifier: Modifier = Modifier,
) {
    if (showItemTitle) {
        val alpha by animateFloatAsState(targetValue = if (isItemFocused) 1f else 0f, label = "")
        Text(
            text = item.name,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            textAlign = TextAlign.Center,
            modifier = modifier.alpha(alpha).fillMaxWidth().padding(top = 4.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
