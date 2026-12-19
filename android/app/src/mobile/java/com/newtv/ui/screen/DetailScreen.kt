package com.newtv.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.newtv.data.LoadState
import com.newtv.data.MediaItem
import com.newtv.viewmodel.MainViewModel

@Composable
fun DetailScreen(vm: MainViewModel, itemId: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    BackHandler(onBack = onBack)
    LaunchedEffect(itemId) { vm.loadDetail(itemId) }
    DisposableEffect(Unit) { onDispose { vm.hideMini() } }

    val state by vm.detail.collectAsStateWithLifecycle()
    val playMessage by vm.playMessage.collectAsStateWithLifecycle()
    val lineIndex by vm.lineIndex.collectAsStateWithLifecycle()
    val reversed by vm.reversed.collectAsStateWithLifecycle()
    val favorite by vm.favorite.collectAsStateWithLifecycle()
    var descOpen by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(modifier = Modifier.padding(16.dp)) {
            Button(onClick = onBack) { Text("返回") }
        }
        playMessage?.let {
            Text(it, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 16.dp))
        }
        when (val s = state) {
            is LoadState.Loading, is LoadState.NeedConfig -> Box(Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            is LoadState.Error -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(s.message, color = MaterialTheme.colorScheme.error)
            }
            is LoadState.Success -> {
                val detail = s.data
                Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    Column {
                        // 顶部海报大图（主流详情页视觉，对齐官方 PosterImage）
                        Box(
                            modifier = Modifier.fillMaxWidth().height(180.dp)
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.BottomStart,
                        ) {
                            if (detail.vod.pic.isNotBlank()) {
                                AsyncImage(
                                    model = ImageRequest.Builder(LocalContext.current)
                                        .data(detail.vod.pic).crossfade(true).build(),
                                    contentDescription = detail.vod.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                            Box(modifier = Modifier.fillMaxSize().background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f)),
                                    startY = 80f,
                                ),
                            )) {}
                            Text(detail.vod.name, style = MaterialTheme.typography.titleLarge,
                                color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(16.dp))
                        }
                        Column(Modifier.padding(16.dp)) {
                        val meta = buildList {
                            if (detail.vod.year.isNotBlank()) add(detail.vod.year)
                            if (detail.vod.area.isNotBlank()) add(detail.vod.area)
                            if (detail.vod.category.isNotBlank()) add(detail.vod.category)
                            if (detail.vod.director.isNotBlank()) add("导演:${detail.vod.director}")
                            if (detail.vod.actor.isNotBlank()) add("主演:${detail.vod.actor}")
                        }
                        if (meta.isNotEmpty()) {
                            Text(meta.joinToString(" · "), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp))
                        }
                        TextButton(onClick = { descOpen = !descOpen }, modifier = Modifier.padding(top = 4.dp)) {
                            Text(if (descOpen) "收起简介" else "简介 ›")
                        }
                        if (descOpen) {
                            Text(detail.vod.desc.ifBlank { detail.vod.remarks.ifBlank { "暂无简介" } },
                                style = MaterialTheme.typography.bodySmall)
                        }
                        Row(modifier = Modifier.padding(top = 8.dp)) {
                            Button(onClick = { vm.toggleFavorite() }) {
                                Text(if (favorite) "★ 已收藏" else "☆ 收藏")
                            }
                            Button(onClick = { vm.openSources() }, modifier = Modifier.padding(start = 8.dp)) {
                                Text("换源")
                            }
                            Button(onClick = { detail.lines.getOrNull(lineIndex)?.episodes?.firstOrNull()?.url?.let { vm.copyText(it) } },
                                modifier = Modifier.padding(start = 8.dp)) { Text("复制地址") }
                        }
                        }
                    }
                }
                // 线路切换
                if (detail.lines.size > 1) {
                    Text("线路", style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                    Row(modifier = Modifier.padding(horizontal = 16.dp)) {
                        detail.lines.forEachIndexed { i, line ->
                            Button(onClick = { vm.selectLine(i) }, modifier = Modifier.padding(end = 8.dp)) {
                                Text(if (i == lineIndex) "[${line.flag}]" else line.flag)
                            }
                        }
                    }
                }
                val line = detail.lines.getOrNull(lineIndex) ?: detail.lines.firstOrNull()
                val episodes = if (line == null) emptyList()
                    else if (reversed) line.episodes.reversed() else line.episodes
                if (episodes.isNotEmpty()) {
                    Button(onClick = { vm.playEpisode(0) }, modifier = Modifier.padding(16.dp)) {
                        Text("▶ 播放第一集")
                    }
                    Row(modifier = Modifier.padding(horizontal = 16.dp)) {
                        Text("选集（${line?.flag ?: ""}）", style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = { vm.toggleReverse() }) { Text(if (reversed) "正序" else "倒序") }
                    }
                    // 长剧集按每 50 集分组（对齐重构前 DetailPage）
                    episodes.chunked(50).forEach { group ->
                        Text("${group.first().name} - ${group.last().name}",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                        group.chunked(5).forEach { row ->
                            Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                                row.forEach { ep ->
                                    // 用原始线路索引定位，倒序时也能正确播放（对齐重构前 EpisodeMatcher）
                                    val originIndex = line?.episodes?.indexOf(ep) ?: 0
                                    Card(onClick = { vm.playEpisode(originIndex) },
                                        modifier = Modifier.weight(1f).padding(end = 4.dp)) {
                                        Text(ep.name, style = MaterialTheme.typography.labelMedium,
                                            modifier = Modifier.padding(10.dp))
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("暂无可播放剧集") }
                }
            }
        }
    }

    // 换源弹窗
    val sourceOpen by vm.sourceOpen.collectAsStateWithLifecycle()
    val candidates by vm.sourceCandidates.collectAsStateWithLifecycle()
    val searching by vm.sourceSearching.collectAsStateWithLifecycle()
    if (sourceOpen) {
        AlertDialog(
            onDismissRequest = { vm.closeSources() },
            title = { Text("换源") },
            text = {
                if (searching) { CircularProgressIndicator() }
                candidates.forEach { c ->
                    TextButton(onClick = { vm.applySource(c) }) {
                        Text("${c.title} · ${c.siteName}")
                    }
                }
                if (!searching && candidates.isEmpty()) Text("未找到其他片源")
            },
            confirmButton = { TextButton(onClick = { vm.closeSources() }) { Text("关闭") } },
        )
    }
}
