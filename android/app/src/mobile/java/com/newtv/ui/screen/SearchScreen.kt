package com.newtv.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.newtv.data.LoadState
import com.newtv.data.Vod
import com.newtv.viewmodel.MainViewModel

/**
 * 手机搜索页：搜索框 + 搜索源选择器 + 热搜/历史 + 结果（缩略图/文字可切）+ 远程搜索。
 * 对齐重构前 SearchPage 的功能，组件用 material3。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    vm: MainViewModel,
    onBack: () -> Unit,
    onMediaClick: (Vod) -> Unit,
    modifier: Modifier = Modifier,
) {
    val query by vm.searchQuery.collectAsStateWithLifecycle()
    val result by vm.searchResult.collectAsStateWithLifecycle()
    val words by vm.searchWords.collectAsStateWithLifecycle()
    val searchSource by vm.searchSource.collectAsStateWithLifecycle()
    val sites by vm.sites.collectAsStateWithLifecycle()
    val config by vm.config.collectAsStateWithLifecycle()
    val hotWords by vm.hotWords.collectAsStateWithLifecycle()
    var sourceOpen by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { vm.setSearchQuery(it) },
                placeholder = { Text("输入片名、演员搜索") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                trailingIcon = { Button(onClick = { vm.search(query) }) { Text("搜索") } },
            )
        }
        item {
            androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = onBack) { Text("返回") }
                TextButton(onClick = { vm.clearSearchWords() }) { Text("清空历史") }
                TextButton(onClick = { vm.showRemoteSearchQr() }) { Text("远程搜索") }
            }
        }
        // 搜索源选择器
        item {
            val sourceLabel = when (searchSource) {
                null -> if (config.fastSearch) "快速 · 全部站点" else "当前站点"
                "__all__" -> "快速 · 全部站点"
                else -> sites.firstOrNull { it.key == searchSource }?.name ?: "当前站点"
            }
            FilterChip(selected = sourceOpen, onClick = { sourceOpen = !sourceOpen },
                label = { Text("搜索源：$sourceLabel") })
            if (sourceOpen) {
                androidx.compose.foundation.layout.Row {
                    FilterChip(selected = searchSource == "__all__",
                        onClick = { vm.selectSearchSource("__all__"); sourceOpen = false },
                        label = { Text("全部站点") }, modifier = Modifier.padding(end = 6.dp))
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    sites.filter { it.searchable }.forEach { s ->
                        FilterChip(selected = searchSource == s.key,
                            onClick = { vm.selectSearchSource(s.key); sourceOpen = false },
                            label = { Text(s.name) })
                    }
                }
            }
        }
        // 未搜索：热搜榜（带序号，主流 App 规范）+ 历史
        if (query.isBlank()) {
            item {
                Text("热搜榜", style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(bottom = 4.dp))
                // 两列带序号榜单（腾讯/优酷热搜样式）
                hotWords.take(8).chunked(2).forEach { row ->
                    androidx.compose.foundation.layout.Row(modifier = Modifier.fillMaxWidth()) {
                        row.forEachIndexed { col, w ->
                            val rank = hotWords.take(8).indexOf(w) + 1
                            TextButton(
                                onClick = { vm.setSearchQuery(w); vm.search(w) },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    "$rank. $w",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (rank <= 3) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
        if (words.isNotEmpty()) {
            item {
                Text("搜索历史", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    words.take(8).forEach { w ->
                        FilterChip(selected = false,
                            onClick = { vm.setSearchQuery(w); vm.search(w) },
                            label = { Text(w) })
                    }
                }
            }
        }
        when (val state = result) {
            is LoadState.Loading -> item {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is LoadState.NeedConfig -> item {
                Text("输入关键词搜索所有已配置站点", style = MaterialTheme.typography.bodyMedium)
            }
            is LoadState.Error -> item { Text(state.message, color = MaterialTheme.colorScheme.error) }
            is LoadState.Success -> {
                if (config.searchThumb) {
                    item { Text("搜索结果（${state.data.size}）", style = MaterialTheme.typography.titleSmall) }
                    // 缩略图网格用 LazyVerticalGrid 需固定高度，这里用 Column 包裹的 Grid 放在 item 内
                    item {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            modifier = Modifier.fillMaxWidth().height(400.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(state.data, key = { it.id }) { media ->
                                Card(onClick = { onMediaClick(media) }) {
                                    Column {
                                        AsyncImage(
                                            model = ImageRequest.Builder(LocalContext.current)
                                                .data(media.pic.ifBlank { null }).crossfade(true).build(),
                                            contentDescription = media.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f),
                                        )
                                        Text(media.name, style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1, modifier = Modifier.padding(6.dp))
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // 文字列表模式也带小海报（主流 App 搜索结果惯例）
                    items(state.data, key = { it.id }) { media ->
                        Card(onClick = { onMediaClick(media) }, modifier = Modifier.fillMaxWidth()) {
                            androidx.compose.foundation.layout.Row(
                                modifier = Modifier.padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AsyncImage(
                                    model = ImageRequest.Builder(LocalContext.current)
                                        .data(media.pic.ifBlank { null }).crossfade(true).build(),
                                    contentDescription = media.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.width(56.dp).height(76.dp),
                                )
                                Text(media.name, style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.padding(start = 12.dp).weight(1f),
                                    maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}
