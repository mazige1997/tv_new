package com.newtv.ui.screen

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.newtv.data.MediaItem
import com.newtv.viewmodel.MainViewModel

/** 我的：观看历史 + 收藏 + 分享传输。 */
@Composable
fun ShareScreen(
    vm: MainViewModel,
    onOpenMedia: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(Unit) {
        vm.loadHistory()
        vm.loadFavorites()
        vm.loadShareInfo()
    }
    val history by vm.history.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val address by vm.transferAddress.collectAsStateWithLifecycle()
    val prefix by vm.pushPrefix.collectAsStateWithLifecycle()
    val running by vm.transferRunning.collectAsStateWithLifecycle()
    val files by vm.transferFiles.collectAsStateWithLifecycle()
    var section by remember { mutableStateOf("push") }  // push / transfer（对齐重构前 SharePage 分段 Tab）

    Column(modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("我的", style = MaterialTheme.typography.headlineMedium)

        // 观看历史
        SectionTitle("观看历史", if (history.isNotEmpty()) "清空" to { vm.clearHistory() } else null)
        if (history.isEmpty()) Text("暂无观看历史", style = MaterialTheme.typography.bodyMedium)
        history.take(20).forEach { item ->
            MediaRowItem(item, onOpenMedia)
        }

        // 收藏
        SectionTitle("我的收藏", null)
        if (favorites.isEmpty()) Text("暂无收藏", style = MaterialTheme.typography.bodyMedium)
        favorites.take(20).forEach { item ->
            MediaRowItem(item, onOpenMedia)
        }

        // 远程推送 / 传输（对齐重构前 SharePage 分段 Tab）
        SectionTitle("远程推送 / 传输", null)
        Row(modifier = Modifier.padding(top = 4.dp)) {
            FilterChip(selected = section == "push", onClick = { section = "push" },
                label = { Text("推送") }, modifier = Modifier.padding(end = 8.dp))
            FilterChip(selected = section == "transfer", onClick = { section = "transfer" },
                label = { Text("传输") })
        }
        Card(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Column(Modifier.padding(16.dp)) {
                if (section == "push") {
                    Text("推送地址前缀：${prefix.ifBlank { "未获取到地址" }}", style = MaterialTheme.typography.bodyMedium)
                    Text("在手机浏览器打开下方地址并拼接视频链接，即可推送到本机播放",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(modifier = Modifier.padding(top = 8.dp)) {
                        Button(onClick = { vm.showPushQr() }) { Text("扫码推送") }
                        Button(onClick = { vm.copyPrefix() }, modifier = Modifier.padding(start = 8.dp)) { Text("复制前缀") }
                    }
                    if (!running) Text("本地服务未启动，推送功能不可用",
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                } else {
                    Text("传输访问地址：${address.ifBlank { "未启动" }}", style = MaterialTheme.typography.bodyMedium)
                    Text("用手机或电脑浏览器访问下方地址上传文件到本机",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(modifier = Modifier.padding(top = 8.dp)) {
                        Button(onClick = { vm.showTransferQr() }) { Text("扫码传输") }
                        Button(onClick = { vm.copyAddress() }, modifier = Modifier.padding(start = 8.dp)) { Text("复制地址") }
                        TextButton(onClick = { vm.loadShareInfo() }) { Text("刷新") }
                    }
                    Text("已上传文件（${files.size}）", style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(top = 12.dp))
                    if (files.isEmpty()) {
                        Text("暂无文件。浏览器打开上面的地址即可上传。", style = MaterialTheme.typography.bodyMedium)
                    }
                    files.forEach { f ->
                        Row(modifier = Modifier.padding(top = 6.dp)) {
                            Text("${f.name}（${f.size / 1024} KB）", style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f))
                            TextButton(onClick = { vm.deleteTransferFile(f.name) }) { Text("删除") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String, action: Pair<String, () -> Unit>?) {
    Row(modifier = Modifier.fillMaxWidth().padding(top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        action?.let { TextButton(onClick = it.second) { Text(it.first) } }
    }
}

@Composable
private fun MediaRowItem(item: MediaItem, onClick: (MediaItem) -> Unit) {
    TextButton(onClick = { onClick(item) }, modifier = Modifier.fillMaxWidth()) {
        Text("${item.title}${if (item.siteName.isNotBlank()) " · ${item.siteName}" else ""}")
    }
}
