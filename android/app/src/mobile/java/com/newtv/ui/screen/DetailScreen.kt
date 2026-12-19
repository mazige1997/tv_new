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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.newtv.data.LoadState
import com.newtv.viewmodel.MainViewModel

@Composable
fun DetailScreen(vm: MainViewModel, itemId: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    BackHandler(onBack = onBack)
    LaunchedEffect(itemId) { vm.loadDetail(itemId) }

    val state by vm.detail.collectAsStateWithLifecycle()
    val playMessage by vm.playMessage.collectAsStateWithLifecycle()

    Column(modifier = modifier.fillMaxSize()) {
        Row(modifier = Modifier.padding(16.dp)) {
            Button(onClick = onBack) { Text("返回") }
        }
        playMessage?.let {
            Text(it, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp))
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
                    }
                }
                val episodes = detail.lines.firstOrNull()?.episodes ?: emptyList()
                if (episodes.isNotEmpty()) {
                    Button(
                        onClick = { vm.playEpisode(0) },
                        modifier = Modifier.padding(16.dp),
                    ) { Text("▶ 播放第一集") }
                    Text("选集（${detail.lines.firstOrNull()?.flag ?: ""}）",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(horizontal = 16.dp))
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 72.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        itemsIndexed(episodes, key = { _, ep -> ep.url }) { index, ep ->
                            Card(onClick = { vm.playEpisode(index) },
                                modifier = Modifier.padding(4.dp)) {
                                Text(ep.name, style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(12.dp))
                            }
                        }
                    }
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("暂无可播放剧集")
                    }
                }
            }
        }
    }
}
