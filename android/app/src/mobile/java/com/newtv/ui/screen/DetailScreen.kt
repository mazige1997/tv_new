package com.newtv.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.newtv.data.LoadState
import com.newtv.data.MediaItem
import com.newtv.viewmodel.MainViewModel

/**
 * 手机详情页：对齐官方 JetStreamCompose MovieDetailsScreen 的沉浸式结构——
 * 海报 Banner 背景 + 标题/元信息叠加 + 悬浮返回 + 主播放按钮 + 线路 chips + 选集网格。
 */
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
    var currentEpIndex by remember { mutableStateOf(0) }  // 当前播放集（选集高亮）

    when (val s = state) {
        is LoadState.Loading, is LoadState.NeedConfig -> Box(modifier.fillMaxSize(),
            contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        is LoadState.Error -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(s.message, color = MaterialTheme.colorScheme.error)
                Button(onClick = onBack, modifier = Modifier.padding(top = 12.dp)) { Text("返回") }
            }
        }
        is LoadState.Success -> {
            val detail = s.data
            val line = detail.lines.getOrNull(lineIndex) ?: detail.lines.firstOrNull()
            val episodes = if (line == null) emptyList()
                else if (reversed) line.episodes.reversed() else line.episodes
            val meta = buildList {
                if (detail.vod.year.isNotBlank()) add(detail.vod.year)
                if (detail.vod.area.isNotBlank()) add(detail.vod.area)
                if (detail.vod.category.isNotBlank()) add(detail.vod.category)
                if (detail.vod.director.isNotBlank()) add("导演:${detail.vod.director}")
                if (detail.vod.actor.isNotBlank()) add("主演:${detail.vod.actor}")
            }

            Column(modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                // 海报 Banner + 悬浮返回 + 标题叠加（官方 MovieDetails 沉浸结构）
                Box(modifier = Modifier.fillMaxWidth().height(260.dp)) {
                    if (detail.vod.pic.isNotBlank()) {
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current)
                                .data(detail.vod.pic).crossfade(true).build(),
                            contentDescription = detail.vod.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant))
                    }
                    Box(modifier = Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f)),
                            startY = 80f,
                        ),
                    )) {}
                    // 悬浮返回（主流 App 详情页左上角圆形返回）
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.padding(12.dp).size(40.dp).clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.4f)),
                    ) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "返回", tint = Color.White)
                    }
                    Column(modifier = Modifier.align(Alignment.BottomStart).padding(16.dp)) {
                        Text(detail.vod.name, style = MaterialTheme.typography.headlineSmall,
                            color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (meta.isNotEmpty()) {
                            Text(meta.joinToString(" · "), style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.85f), maxLines = 2,
                                overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                }

                Column(modifier = Modifier.padding(16.dp)) {
                    // 主操作：播放按钮突出（主流 App 第一操作）
                    Button(
                        onClick = { vm.playEpisode(0) },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) { Text("▶ 播放第一集") }
                    playMessage?.let {
                        Text(it, color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                    }
                    // 次要操作：收藏/换源/复制地址
                    Row(modifier = Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = { vm.toggleFavorite() }, modifier = Modifier.weight(1f)) {
                            Text(if (favorite) "★ 已收藏" else "☆ 收藏")
                        }
                        FilledTonalButton(onClick = { vm.openSources() }, modifier = Modifier.weight(1f)) { Text("换源") }
                        FilledTonalButton(onClick = {
                            detail.lines.getOrNull(lineIndex)?.episodes?.firstOrNull()?.url?.let { vm.copyText(it) }
                        }, modifier = Modifier.weight(1f)) { Text("复制", maxLines = 1) }
                    }
                    // 简介：默认显示 2 行 + 展开（主流 App 规范，避免大片空白）
                    val desc = detail.vod.desc.ifBlank { detail.vod.remarks.ifBlank { "暂无简介" } }
                    Text(desc, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = if (descOpen) Int.MAX_VALUE else 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp))
                    if (desc.length > 40) {
                        TextButton(onClick = { descOpen = !descOpen },
                            modifier = Modifier.padding(top = 0.dp)) {
                            Text(if (descOpen) "收起" else "展开 ›")
                        }
                    }
                }

                // 线路 chips
                if (detail.lines.size > 1) {
                    Text("线路", style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(horizontal = 16.dp).padding(top = 8.dp))
                    Row(modifier = Modifier.padding(horizontal = 16.dp).padding(top = 8.dp)) {
                        detail.lines.forEachIndexed { i, l ->
                            FilterChip(selected = i == lineIndex,
                                onClick = { vm.selectLine(i) }, label = { Text(l.flag) },
                                modifier = Modifier.padding(end = 8.dp))
                        }
                    }
                }

                // 选集网格（对齐官方 EpisodePicker：每集方形按钮 + 倒序切换）
                if (episodes.isNotEmpty()) {
                    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text("选集（${episodes.size}）", style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f))
                        TextButton(onClick = { vm.toggleReverse() }) { Text(if (reversed) "正序 ⇅" else "倒序 ⇅") }
                    }
                    // 长剧集按 50 集分组（对齐重构前 DetailPage）
                    episodes.chunked(50).forEach { group ->
                        Text("${group.first().name} - ${group.last().name}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp).padding(top = 8.dp))
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 56.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth().height((((group.size + 6) / 7) * 52 + 16).dp.coerceAtLeast(52.dp)),
                        ) {
                            itemsIndexed(group) { _, ep ->
                                val originIndex = line?.episodes?.indexOf(ep) ?: 0
                                val isCurrent = originIndex == currentEpIndex
                                Card(onClick = {
                                    currentEpIndex = originIndex
                                    vm.playEpisode(originIndex)
                                }) {
                                    Box(
                                        Modifier.fillMaxWidth().height(44.dp)
                                            .background(
                                                if (isCurrent) MaterialTheme.colorScheme.primaryContainer
                                                else MaterialTheme.colorScheme.surface,
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(ep.name, style = MaterialTheme.typography.labelMedium,
                                            color = if (isCurrent) MaterialTheme.colorScheme.onPrimaryContainer
                                            else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(4.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // 换源弹窗（对齐官方 StandardDialog）
    val sourceOpen by vm.sourceOpen.collectAsStateWithLifecycle()
    val candidates by vm.sourceCandidates.collectAsStateWithLifecycle()
    val searching by vm.sourceSearching.collectAsStateWithLifecycle()
    if (sourceOpen) {
        AlertDialog(
            onDismissRequest = { vm.closeSources() },
            title = { Text("换源") },
            text = {
                Column {
                    if (searching) { CircularProgressIndicator() }
                    candidates.take(12).forEach { c ->
                        TextButton(onClick = { vm.applySource(c) }) { Text("${c.title} · ${c.siteName}") }
                    }
                    if (!searching && candidates.isEmpty()) Text("未找到其他片源")
                }
            },
            confirmButton = { TextButton(onClick = { vm.closeSources() }) { Text("关闭") } },
        )
    }
}
