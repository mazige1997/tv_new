package com.newtv.ui.screen

import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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
                Card(modifier = Modifier.fillMaxWidth().height(150.dp).padding(horizontal = 16.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Text(detail.vod.name, style = MaterialTheme.typography.titleLarge)
                        Text(detail.vod.remarks, style = MaterialTheme.typography.bodyMedium)
                        Row {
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
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 72.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        itemsIndexed(episodes, key = { _, ep -> ep.url }) { index, ep ->
                            Card(onClick = { vm.playEpisode(index) }, modifier = Modifier.padding(4.dp)) {
                                Text(ep.name, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(12.dp))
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
