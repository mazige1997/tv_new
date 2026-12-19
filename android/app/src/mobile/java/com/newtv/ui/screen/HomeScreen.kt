package com.newtv.ui.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.newtv.ui.data.Media
import com.newtv.ui.preview.PreviewData
import com.newtv.ui.theme.NewTvTheme

/** 手机首页：顶部搜索入口 + 焦点 Banner + 横向推荐行（对标主流视频 App）。 */
@Composable
fun HomeScreen(
    onMediaClick: (Media) -> Unit,
    onOpenSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 16.dp),
    ) {
        item {
            Text(
                "NewTV",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(16.dp),
            )
        }
        item {
            Card(
                onClick = onOpenSearch,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(48.dp),
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                    Text("🔍 搜索片名", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
                }
            }
        }
        item {
            Card(
                onClick = { PreviewData.home.firstOrNull()?.let(onMediaClick) },
                modifier = Modifier.fillMaxWidth().padding(16.dp).height(160.dp),
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomStart) {
                    Text(
                        PreviewData.home.firstOrNull()?.name ?: "推荐",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(16.dp),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        item {
            Text("今日推荐", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp))
            MediaRail(PreviewData.home, onMediaClick)
        }
        item {
            Text("分类精选", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp))
            MediaRail(PreviewData.category, onMediaClick)
        }
    }
}

@Composable
private fun MediaRail(items: List<Media>, onClick: (Media) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp)) {
        items(items, key = { it.id }) { media ->
            Card(
                onClick = { onClick(media) },
                modifier = Modifier.padding(end = 12.dp).width(120.dp),
            ) {
                Column {
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(2f / 3f),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(media.name, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(8.dp))
                    }
                    Text(media.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(6.dp))
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun HomePreview() {
    NewTvTheme { HomeScreen(onMediaClick = {}, onOpenSearch = {}) }
}
