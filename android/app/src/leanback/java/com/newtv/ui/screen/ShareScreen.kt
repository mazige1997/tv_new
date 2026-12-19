/*
 * TV「我的」页：观看历史 + 收藏 + 分享传输（对齐官方 ProfileScreen 的分组列表模式）。
 */
package com.newtv.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.newtv.data.MediaItem
import com.newtv.ui.theme.NewTvTheme
import com.newtv.viewmodel.MainViewModel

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

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { Text("我的", style = MaterialTheme.typography.displaySmall) }

        item { Text("观看历史", style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 12.dp)) }
        if (history.isEmpty()) item { Text("暂无观看历史", style = MaterialTheme.typography.bodyMedium) }
        items(history.take(20), key = { it.id }) { item ->
            Button(onClick = { onOpenMedia(item) }, modifier = Modifier.fillMaxWidth()) {
                Text("${item.title}${if (item.siteName.isNotBlank()) " · ${item.siteName}" else ""}")
            }
        }
        if (history.isNotEmpty()) item {
            Button(onClick = { vm.clearHistory() }) { Text("清空历史") }
        }

        item { Text("我的收藏", style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 12.dp)) }
        if (favorites.isEmpty()) item { Text("暂无收藏", style = MaterialTheme.typography.bodyMedium) }
        items(favorites.take(20), key = { it.id }) { item ->
            Button(onClick = { onOpenMedia(item) }, modifier = Modifier.fillMaxWidth()) {
                Text("${item.title}${if (item.siteName.isNotBlank()) " · ${item.siteName}" else ""}")
            }
        }

        item { Text("远程推送 / 传输", style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 12.dp)) }
        item {
            Column {
                Text("推送前缀：${prefix.ifBlank { "未获取" }}", style = MaterialTheme.typography.bodyMedium)
                Text("传输地址：${address.ifBlank { "未启动" }}", style = MaterialTheme.typography.bodyMedium)
                Text("服务状态：${if (running) "运行中" else "未运行"}", style = MaterialTheme.typography.bodyMedium)
                Row(modifier = Modifier.padding(top = 8.dp)) {
                    Button(onClick = { vm.showPushQr() }) { Text("推送二维码") }
                    Button(onClick = { vm.copyPrefix() }, modifier = Modifier.padding(start = 12.dp)) { Text("复制前缀") }
                    Button(onClick = { vm.showTransferQr() }, modifier = Modifier.padding(start = 12.dp)) { Text("传输二维码") }
                    Button(onClick = { vm.copyAddress() }, modifier = Modifier.padding(start = 12.dp)) { Text("复制地址") }
                }
            }
        }
    }
}

@Preview(device = Devices.TV_1080p, showBackground = true, name = "TV")
@Composable
private fun ShareScreenPreview() {
    NewTvTheme { Text("我的预览") }
}
