/*
 * TV 详情页：对齐 tv-samples/JetStreamCompose 的 MovieDetailsScreen.kt + MovieDetails.kt。
 * BackHandler + sealed UiState + LazyColumn{英雄区/线路/选集} + 换源弹窗 + 焦点卡片。
 */
package com.newtv.ui.screen

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.newtv.data.LoadState
import com.newtv.ui.component.Loading
import com.newtv.ui.theme.NewTvTheme
import com.newtv.viewmodel.MainViewModel
import kotlinx.coroutines.launch

@Composable
fun DetailScreen(
    vm: MainViewModel,
    itemId: String,
    onBack: () -> Unit,
    siteKey: String = "",
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    LaunchedEffect(itemId, siteKey) { vm.loadDetail(itemId, siteKey.ifBlank { null }) }
    DisposableEffect(Unit) { onDispose { vm.hideMini() } }

    val detailState by vm.detail.collectAsStateWithLifecycle()
    val playMessage by vm.playMessage.collectAsStateWithLifecycle()
    val lineIndex by vm.lineIndex.collectAsStateWithLifecycle()
    val reversed by vm.reversed.collectAsStateWithLifecycle()
    val favorite by vm.favorite.collectAsStateWithLifecycle()
    var descOpen by remember { mutableStateOf(false) }

    when (val state = detailState) {
        is LoadState.Loading, is LoadState.NeedConfig -> Loading(modifier = modifier.fillMaxSize())
        is LoadState.Error -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(state.message, style = MaterialTheme.typography.bodyLarge)
        }
        is LoadState.Success -> {
            val detail = state.data
            val line = detail.lines.getOrNull(lineIndex) ?: detail.lines.firstOrNull()
            val episodes = if (line == null) emptyList()
                else if (reversed) line.episodes.reversed() else line.episodes
            LazyColumn(
                modifier = modifier.fillMaxSize().onPreviewKeyEvent {
                    if (it.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_BACK &&
                        it.nativeKeyEvent.action == KeyEvent.ACTION_UP
                    ) { onBack(); true } else false
                },
                contentPadding = PaddingValues(bottom = 135.dp),
            ) {
                item {
                    val meta = buildList {
                        if (detail.vod.year.isNotBlank()) add(detail.vod.year)
                        if (detail.vod.area.isNotBlank()) add(detail.vod.area)
                        if (detail.vod.category.isNotBlank()) add(detail.vod.category)
                        if (detail.vod.director.isNotBlank()) add("导演:${detail.vod.director}")
                        if (detail.vod.actor.isNotBlank()) add("主演:${detail.vod.actor}")
                    }
                    DetailHero(
                        title = detail.vod.name,
                        desc = detail.vod.desc.ifBlank { detail.vod.remarks.ifBlank { "暂无简介" } },
                        meta = meta,
                        descOpen = descOpen,
                        onToggleDesc = { descOpen = !descOpen },
                    )
                }
                item {
                    Row(modifier = Modifier.padding(horizontal = 48.dp, vertical = 12.dp)) {
                        Button(onClick = { vm.playEpisode(0) }) { Text("▶ 播放第一集") }
                        Button(onClick = { vm.toggleFavorite() }, modifier = Modifier.padding(start = 12.dp)) {
                            Text(if (favorite) "★ 已收藏" else "☆ 收藏")
                        }
                        Button(onClick = { vm.openSources() }, modifier = Modifier.padding(start = 12.dp)) { Text("换源") }
                        Button(onClick = { line?.episodes?.firstOrNull()?.url?.let { vm.copyText(it) } },
                            modifier = Modifier.padding(start = 12.dp)) { Text("复制地址") }
                    }
                }
                playMessage?.let { msg ->
                    item { Text(msg, style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 48.dp)) }
                }
                if (detail.lines.size > 1) {
                    item {
                        Text("线路", style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(horizontal = 48.dp, vertical = 8.dp))
                        Row(modifier = Modifier.padding(horizontal = 48.dp)) {
                            detail.lines.forEachIndexed { i, l ->
                                Button(onClick = { vm.selectLine(i) }, modifier = Modifier.padding(end = 12.dp)) {
                                    Text(if (i == lineIndex) "[${l.flag}]" else l.flag)
                                }
                            }
                        }
                    }
                }
                if (episodes.isNotEmpty()) {
                    item {
                        Row(modifier = Modifier.padding(horizontal = 48.dp, vertical = 12.dp)) {
                            Text("选集（${line?.flag ?: ""}）", style = MaterialTheme.typography.titleMedium)
                            Button(onClick = { vm.toggleReverse() }, modifier = Modifier.padding(start = 12.dp)) {
                                Text(if (reversed) "正序" else "倒序")
                            }
                        }
                    }
                    item { EpisodeGrid(episodes, originEpisodes = line?.episodes ?: emptyList(), onPlay = { vm.playEpisode(it) }) }
                }
            }
        }
    }

    // 换源弹窗（对齐官方 StandardDialog 基于 androidx.compose.ui.window.Dialog）
    val sourceOpen by vm.sourceOpen.collectAsStateWithLifecycle()
    val candidates by vm.sourceCandidates.collectAsStateWithLifecycle()
    val searching by vm.sourceSearching.collectAsStateWithLifecycle()
    if (sourceOpen) {
        Dialog(onDismissRequest = { vm.closeSources() }) {
            Column(modifier = Modifier.fillMaxWidth(0.6f).padding(24.dp)) {
                Text("换源", style = MaterialTheme.typography.titleLarge)
                if (searching) Text("正在搜索其他片源…", style = MaterialTheme.typography.bodyMedium)
                candidates.take(12).forEach { c ->
                    Button(onClick = { vm.applySource(c) }, modifier = Modifier.padding(top = 8.dp)) {
                        Text("${c.title} · ${c.siteName}")
                    }
                }
                if (!searching && candidates.isEmpty()) Text("未找到其他片源")
                Button(onClick = { vm.closeSources() }, modifier = Modifier.padding(top = 16.dp)) { Text("关闭") }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DetailHero(
    title: String,
    desc: String,
    meta: List<String>,
    descOpen: Boolean,
    onToggleDesc: () -> Unit,
) {
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val gradientColor = MaterialTheme.colorScheme.surface
    Box(modifier = Modifier.fillMaxWidth().height(432.dp).bringIntoViewRequester(bringIntoViewRequester)) {
        Box(modifier = Modifier.fillMaxSize().drawWithContent {
            drawContent()
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, gradientColor), startY = 600f))
            drawRect(Brush.horizontalGradient(listOf(gradientColor, Color.Transparent), startX = 300f, endX = 1000f))
        })
        Column(modifier = Modifier.fillMaxWidth(0.6f).padding(start = 48.dp, top = 96.dp)) {
            Text(title, style = MaterialTheme.typography.displayMedium, maxLines = 1)
            Column(modifier = Modifier.alpha(0.8f)) {
                // 元信息 chips（对齐重构前 DetailPage:299）
                if (meta.isNotEmpty()) {
                    androidx.compose.foundation.layout.Row(modifier = Modifier.padding(top = 12.dp)) {
                        meta.take(4).forEach { m ->
                            Text(m, style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(end = 12.dp))
                        }
                    }
                }
                // 简介：默认折叠，点击"简介›"展开（对齐重构前 DetailPage:295-318）
                Button(onClick = onToggleDesc, modifier = Modifier.padding(top = 12.dp)) {
                    Text(if (descOpen) "收起 ⌃" else "简介 ›")
                }
                if (descOpen) {
                    Text(desc, style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
    }
}

@Composable
private fun EpisodeGrid(
    episodes: List<com.newtv.data.Episode>,
    originEpisodes: List<com.newtv.data.Episode>,
    onPlay: (Int) -> Unit,
) {
    // 长剧集按每 50 集分组（对齐重构前 DetailPage:366-389 / 旧 EpisodePickerDialog）
    val groups = episodes.chunked(50)
    Column(modifier = Modifier.padding(horizontal = 48.dp)) {
        groups.forEachIndexed { gi, group ->
            val start = gi * 50
            Text("${group.first().name} - ${group.last().name}",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
            group.chunked(8).forEach { row ->
                androidx.compose.foundation.layout.Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(bottom = 10.dp),
                ) {
                    row.forEach { ep ->
                        val index = originEpisodes.indexOf(ep)
                        androidx.tv.material3.Card(
                            onClick = { onPlay(index) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(ep.name, style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(14.dp))
                        }
                    }
                }
            }
        }
    }
}

@Preview(device = Devices.TV_1080p, showBackground = true, name = "TV")
@Composable
private fun DetailScreenPreview() {
    NewTvTheme { Text("详情预览") }
}
