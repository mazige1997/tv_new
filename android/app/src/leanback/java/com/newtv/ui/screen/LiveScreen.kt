/*
 * TV 直播页：分组 chips + 频道卡片网格（对齐官方 JetStreamCompose 的 MoviesScreen 网格 +
 * DashboardTopBar 的分类切换），点击直接用播放器播放（对齐重构前 LivePage.tsx）。
 * 数据走 MainViewModel.loadLive()，默认 migu 源，可在设置里更换直播源。
 */
package com.newtv.ui.screen

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Button
import androidx.tv.material3.Card
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.newtv.viewmodel.MainViewModel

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

    Column(modifier = modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 16.dp)) {
        Text("直播", style = MaterialTheme.typography.displaySmall)
        message?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
        }
        Row(modifier = Modifier.padding(top = 12.dp).focusGroup()) {
            groups.forEach { g ->
                val locked = channels.firstOrNull { it.group == g }?.groupPassword?.isNotBlank() == true
                val lockIcon = if (locked) (if (unlocked.contains(g)) " 🔓" else " 🔒") else ""
                Button(onClick = { vm.requireGroup(g) { selectedGroup = g } },
                    modifier = Modifier.padding(end = 12.dp)) {
                    Text((if (g == selectedGroup) "[$g]" else g) + lockIcon)
                }
            }
        }
        // 当前频道节目单（对齐重构前 currentProgram，config.epgUrl 不空时展示）
        if (epgChannel.isNotBlank() && epgList.isNotEmpty()) {
            Column(modifier = Modifier.padding(top = 8.dp)) {
                Text("$epgChannel 节目单", style = MaterialTheme.typography.titleSmall)
                epgList.take(6).forEach { p ->
                    val nowText = if (p.now) "【正在播出】" else ""
                    Text("$nowText${p.title} ${p.start}", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        val visible = if (selectedGroup == "全部") channels else channels.filter { it.group == selectedGroup }
        if (!loading && visible.isEmpty()) {
            Text(if (message != null) "" else "暂无频道", modifier = Modifier.padding(top = 16.dp))
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            contentPadding = PaddingValues(top = 16.dp, bottom = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(visible, key = { it.group + "/" + it.name }) { ch ->
                Card(onClick = { vm.loadEpg(ch.name); vm.playLive(ch.name, ch.group) }) {
                    Text(ch.name, style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(20.dp))
                }
            }
        }
    }

    // 分组密码输入弹窗（对齐重构前 LivePage.tsx password dialog）
    pendingGroup?.let { group ->
        val draft by vm.passwordDraft.collectAsStateWithLifecycle()
        val error by vm.passwordError.collectAsStateWithLifecycle()
        Dialog(onDismissRequest = { vm.cancelPassword() }) {
            Column(modifier = Modifier.fillMaxWidth(0.5f).padding(24.dp)) {
                Text("分组「$group」需要密码", style = MaterialTheme.typography.titleLarge)
                BasicTextField(
                    value = draft,
                    onValueChange = { vm.setPasswordDraft(it) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.titleMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface),
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                )
                if (error.isNotBlank()) {
                    Text(error, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                }
                Row(modifier = Modifier.padding(top = 16.dp)) {
                    Button(onClick = { vm.submitPassword() }) { Text("确定") }
                    Button(onClick = { vm.cancelPassword() }, modifier = Modifier.padding(start = 12.dp)) { Text("取消") }
                }
            }
        }
    }
}
