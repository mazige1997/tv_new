package com.newtv.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.newtv.data.LoadState
import com.newtv.data.Vod
import com.newtv.viewmodel.MainViewModel

/**
 * 手机搜索页：对标主流 App —— 搜索框置顶(返回icon+搜索icon)、搜索源 chip、
 * 热搜榜带序号、搜索历史、结果 2 列海报卡片网格(带集数角标)。
 */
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

    // 输入即时搜索（主流 App：边输边搜，400ms 节流由 ViewModel 侧即可，这里直接调）
    LaunchedEffect(query) { if (query.isNotBlank()) vm.search(query) }

    Column(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        // 顶部搜索栏：返回 icon + 搜索框 + 远程搜索 icon
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "返回") }
            OutlinedTextField(
                value = query,
                onValueChange = { vm.setSearchQuery(it) },
                placeholder = { Text("搜索片名、演员") },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null,
                    modifier = Modifier.size(20.dp)) },
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { vm.showRemoteSearchQr() }) {
                Icon(Icons.Default.QrCode, contentDescription = "远程搜索")
            }
        }
        // 搜索源 + 清空历史（紧凑一行）
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val sourceLabel = when (searchSource) {
                null -> if (config.fastSearch) "全部站点" else "当前站点"
                "__all__" -> "全部站点"
                else -> sites.firstOrNull { it.key == searchSource }?.name ?: "当前站点"
            }
            AssistChip(onClick = { sourceOpen = !sourceOpen }, label = { Text("搜索源：$sourceLabel") })
            if (words.isNotEmpty()) {
                TextButton(onClick = { vm.clearSearchWords() }) { Text("清空历史") }
            }
        }
        if (sourceOpen) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                FilterChip(selected = searchSource == "__all__",
                    onClick = { vm.selectSearchSource("__all__"); sourceOpen = false },
                    label = { Text("全部站点") }, modifier = Modifier.padding(end = 6.dp))
                sites.filter { it.searchable }.forEach { s ->
                    FilterChip(selected = searchSource == s.key,
                        onClick = { vm.selectSearchSource(s.key); sourceOpen = false },
                        label = { Text(s.name) }, modifier = Modifier.padding(end = 6.dp))
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // 未搜索：热搜榜 + 历史
            if (query.isBlank()) {
                item {
                    Text("热搜榜", style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
                    hotWords.take(8).chunked(2).forEach { row ->
                        Row(modifier = Modifier.fillMaxWidth()) {
                            row.forEach { w ->
                                val rank = hotWords.take(8).indexOf(w) + 1
                                TextButton(
                                    onClick = { vm.setSearchQuery(w) },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("$rank. $w", style = MaterialTheme.typography.bodyMedium,
                                        color = if (rank <= 3) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
                if (words.isNotEmpty()) {
                    item {
                        Text("搜索历史", style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
                        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                            words.take(10).forEach { w ->
                                FilterChip(selected = false,
                                    onClick = { vm.setSearchQuery(w) },
                                    label = { Text(w) }, modifier = Modifier.padding(end = 6.dp))
                            }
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
                is LoadState.Error -> item {
                    if (query.isNotBlank()) {
                        Text("没有找到「$query」相关结果", style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                is LoadState.Success -> {
                    item {
                        Text("搜索结果 · ${state.data.size}", style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
                    }
                    if (config.searchThumb) {
                        // 缩略图网格：2 列海报卡片（主流 App 默认）
                        item {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(2),
                                modifier = Modifier.fillMaxWidth().height(
                                    (((state.data.size + 1) / 2) * 200 + 16).dp.coerceAtLeast(200.dp)),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                items(state.data, key = { it.id }) { vod ->
                                    SearchVodCard(vod, onClick = { onMediaClick(vod) })
                                }
                            }
                        }
                    } else {
                        // 文字列表：带小海报的横向条目
                        items(state.data, key = { it.id }) { vod ->
                            Card(onClick = { onMediaClick(vod) }, modifier = Modifier.fillMaxWidth()) {
                                Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(LocalContext.current)
                                            .data(vod.pic.ifBlank { null }).crossfade(true).build(),
                                        contentDescription = vod.name, contentScale = ContentScale.Crop,
                                        modifier = Modifier.width(52.dp).aspectRatio(2f / 3f),
                                    )
                                    Column(modifier = Modifier.padding(start = 12.dp)) {
                                        Text(vod.name, style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        if (vod.remarks.isNotBlank()) {
                                            Text(vod.remarks, style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 搜索结果海报卡片：封面 + 标题 + 集数角标。 */
@Composable
private fun SearchVodCard(vod: Vod, onClick: () -> Unit) {
    Card(onClick = onClick) {
        Column {
            Box(modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f)) {
                if (vod.pic.isNotBlank()) {
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(vod.pic).crossfade(true).build(),
                        contentDescription = vod.name, contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                if (vod.remarks.isNotBlank()) {
                    Text(vod.remarks, style = MaterialTheme.typography.labelSmall,
                        color = androidx.compose.ui.graphics.Color.White, maxLines = 1,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp)
                            .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.6f),
                                RoundedCornerShape(3.dp)).padding(horizontal = 4.dp, vertical = 2.dp))
                }
            }
            Text(vod.name, style = MaterialTheme.typography.labelMedium, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(6.dp))
        }
    }
}
