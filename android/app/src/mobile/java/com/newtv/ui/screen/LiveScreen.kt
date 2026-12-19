package com.newtv.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
    val unlocked by vm.unlocked.collectAsStateWithLifecycle()
    val pendingGroup by vm.pendingGroup.collectAsStateWithLifecycle()
    var selectedGroup by remember { mutableStateOf("全部") }

    LaunchedEffect(Unit) { vm.loadLive() }
    // 频道就绪后自动起播上次频道/第一个（对齐重构前）；离开页面重置自动播标记
    LaunchedEffect(channels.size) { vm.autoStartLive() }
    DisposableEffect(Unit) { onDispose { vm.onLiveDisposed() } }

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
                val locked = channels.firstOrNull { it.group == g }?.groupPassword?.isNotBlank() == true
                val lockIcon = if (locked) (if (unlocked.contains(g)) " 🔓" else " 🔒") else ""
                FilterChip(
                    selected = g == selectedGroup,
                    onClick = { vm.requireGroup(g) { selectedGroup = g } },
                    label = { Text(g + lockIcon) },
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
            // 频道网格（手机 2 列，主流直播 App 样式）
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxSize().padding(top = 12.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(visible, key = { it.group + "/" + it.name }) { ch ->
                    Card(
                        onClick = { vm.loadEpg(ch.name); vm.playLive(ch.name, ch.group) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(ch.name, style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(8.dp))
                            }
                            Text(ch.name, style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(top = 6.dp),
                                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }

    // 分组密码输入弹窗（对齐重构前 LivePage.tsx password dialog）
    pendingGroup?.let { group ->
        val draft by vm.passwordDraft.collectAsStateWithLifecycle()
        val error by vm.passwordError.collectAsStateWithLifecycle()
        AlertDialog(
            onDismissRequest = { vm.cancelPassword() },
            title = { Text("分组「$group」需要密码") },
            text = {
                Column {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { vm.setPasswordDraft(it) },
                        label = { Text("密码") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (error.isNotBlank()) {
                        Text(error, color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(top = 8.dp))
                    }
                }
            },
            confirmButton = { TextButton(onClick = { vm.submitPassword() }) { Text("确定") } },
            dismissButton = { TextButton(onClick = { vm.cancelPassword() }) { Text("取消") } },
        )
    }
}
