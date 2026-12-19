/*
 * 逐行对齐 tv-samples/JetStreamCompose 的 MovieDetailsScreen.kt:54-178 + MovieDetails.kt:63-239：
 * BackHandler + sealed UiState + LazyColumn{item{英雄区} item{选集}} + BringIntoViewRequester +
 * AsyncImage.drawWithContent 渐变 + Button(ButtonDefaults.ButtonWithIconContentPadding)。
 */
package com.newtv.ui.screen

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.newtv.ui.theme.NewTvTheme
import kotlinx.coroutines.launch

sealed interface DetailUiState {
    data object Loading : DetailUiState
    data class Ready(val itemId: String) : DetailUiState
}

@Composable
fun DetailScreen(
    vm: com.newtv.viewmodel.MainViewModel,
    itemId: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    androidx.compose.runtime.LaunchedEffect(itemId) { vm.loadDetail(itemId) }
    val detailState by vm.detail.collectAsStateWithLifecycle()

    when (val state = detailState) {
        is com.newtv.data.LoadState.Loading,
        is com.newtv.data.LoadState.NeedConfig -> com.newtv.ui.component.Loading(modifier = modifier.fillMaxSize())
        is com.newtv.data.LoadState.Error -> Box(modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
            Text(state.message, style = MaterialTheme.typography.bodyLarge)
        }
        is com.newtv.data.LoadState.Success -> {
            val detail = state.data
            val episodes = detail.lines.firstOrNull()?.episodes ?: emptyList()
            LazyColumn(
                modifier = modifier.fillMaxSize().onPreviewKeyEvent {
                    if (it.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_BACK &&
                        it.nativeKeyEvent.action == KeyEvent.ACTION_UP
                    ) { onBack(); true } else false
                },
                contentPadding = PaddingValues(bottom = 135.dp),
            ) {
                item { DetailHero(title = detail.vod.name, desc = detail.vod.remarks, meta = emptyList()) }
                item {
                    Button(onClick = { vm.playEpisode(0) },
                        modifier = Modifier.padding(horizontal = 48.dp, vertical = 12.dp)) {
                        Text("▶ 播放第一集")
                    }
                }
                if (episodes.isNotEmpty()) {
                    item {
                        Text("选集（${detail.lines.firstOrNull()?.flag ?: ""}）",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(horizontal = 48.dp, vertical = 12.dp))
                    }
                    item { EpisodeGrid(episodes, onPlay = { vm.playEpisode(it) }) }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DetailHero(title: String, desc: String, meta: List<String>) {
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    // drawWithContent 的 lambda 非 composable，颜色须在 composable 上下文先取好（对齐官方 MovieImageWithGradients）
    val gradientColor = MaterialTheme.colorScheme.surface
    Box(
        modifier = Modifier.fillMaxWidth().height(432.dp).bringIntoViewRequester(bringIntoViewRequester),
    ) {
        // 渐变背景占位（真实海报由 coil AsyncImage + drawWithContent 渐变替换）
        Box(
            modifier = Modifier.fillMaxSize().drawWithContent {
                drawContent()
                drawRect(Brush.verticalGradient(listOf(Color.Transparent, gradientColor), startY = 600f))
                drawRect(Brush.horizontalGradient(listOf(gradientColor, Color.Transparent), startX = 300f, endX = 1000f))
            },
        )
        Column(modifier = Modifier.fillMaxWidth(0.55f).padding(start = 48.dp, top = 108.dp)) {
            Text(title, style = MaterialTheme.typography.displayMedium, maxLines = 1)
            Column(modifier = Modifier.alpha(0.75f)) {
                Text(desc, style = MaterialTheme.typography.titleSmall, maxLines = 2, modifier = Modifier.padding(top = 8.dp))
                Text(meta.joinToString(" · "), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 20.dp))
            }
            Button(
                onClick = {},
                modifier = Modifier.padding(top = 24.dp).onFocusChanged {
                    if (it.isFocused) scope.launch { bringIntoViewRequester.bringIntoView() }
                },
                contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
                shape = ButtonDefaults.shape(shape = com.newtv.ui.theme.ButtonShape),
            ) { Text("▶ 播放", style = MaterialTheme.typography.titleSmall) }
        }
    }
}

@Composable
private fun EpisodeGrid(
    episodes: List<com.newtv.data.Episode>,
    onPlay: (Int) -> Unit,
) {
    androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
        columns = androidx.compose.foundation.lazy.grid.GridCells.Adaptive(minSize = 88.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize().padding(horizontal = 48.dp),
    ) {
        items(episodes.size) { index ->
            androidx.tv.material3.Card(onClick = { onPlay(index) }) {
                Text(episodes[index].name, style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(14.dp))
            }
        }
    }
}

@Preview(device = Devices.TV_1080p, showBackground = true, name = "TV")
@Composable
private fun DetailScreenPreview() {
    NewTvTheme { Text("详情预览") }
}
