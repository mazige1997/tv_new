package com.newtv.ui.screen

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.newtv.viewmodel.MainViewModel

/**
 * 手机直播页：分组 chips + 频道卡片列表，点击直接用播放器播放（对齐重构前 LivePage.tsx）。
 * 数据走 MainViewModel.loadLive()，默认 migu 源，可在设置里更换直播源。
 */
@Composable
fun LiveScreen(vm: MainViewModel, modifier: Modifier = Modifier) {
    val channels by vm.liveChannels.collectAsStateWithLifecycle()
    val groups by vm.liveGroups.collectAsStateWithLifecycle()
    val loading by vm.liveLoading.collectAsStateWithLifecycle()
    val message by vm.liveMessage.collectAsStateWithLifecycle()
    val epgList by vm.epgList.collectAsStateWithLifecycle()
    val epgChannel by vm.epgChannel.collectAsStateWithLifecycle()
    var selectedGroup by remember { mutableStateOf("全部") }

    LaunchedEffect(Unit) { vm.loadLive() }

    Column(modifier = modifier.fillMaxSize().padding(16.dp)) {
        Text("直播", style = MaterialTheme.typography.headlineMedium)
        message?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp))
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()).padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            groups.forEach { g ->
                FilterChip(
                    selected = g == selectedGroup,
                    onClick = { selectedGroup = g },
                    label = { Text(g) },
                )
            }
        }
        if (epgChannel.isNotBlank() && epgList.isNotEmpty()) {
            Column(modifier = Modifier.padding(top = 8.dp)) {
                Text("$epgChannel 节目单", style = MaterialTheme.typography.titleSmall)
                epgList.take(5).forEach { p ->
                    Text("${if (p.now) "【正在播出】" else ""}${p.title} ${p.start}",
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else {
            val visible = if (selectedGroup == "全部") channels else channels.filter { it.group == selectedGroup }
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(top = 12.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(visible, key = { it.group + "/" + it.name }) { ch ->
                    Card(
                        onClick = { vm.loadEpg(ch.name); vm.playLive(ch.name, ch.group) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Text(ch.name, style = MaterialTheme.typography.titleMedium)
                            Text(ch.group, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
