/*
 * TV「我的」页：对齐官方 FavouritesScreen（筛选/分区 + 卡片网格）布局思路，
 * 用横滑卡片行（LazyRow）+ 分享信息区，视觉对齐主流视频 App 收藏页。
 */
package com.newtv.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Button
import androidx.tv.material3.Card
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
    val files by vm.transferFiles.collectAsStateWithLifecycle()
    var section by remember { mutableStateOf("push") }  // push / transfer（对齐重构前 SharePage 分段 Tab）

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 48.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("我的", style = MaterialTheme.typography.displaySmall)

        // 观看历史（横滑卡片行）
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text("观看历史", style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
            Button(onClick = { vm.clearHistory() }) { Text("清空") }
        }
        MediaItemRow(history.take(20), onOpenMedia)

        // 我的收藏（横滑卡片行）
        Text("我的收藏", style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary)
        MediaItemRow(favorites.take(20), onOpenMedia)

        // 远程推送 / 传输（对齐重构前 SharePage 分段 Tab）
        Text("远程推送 / 传输", style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 12.dp))
        Row(modifier = Modifier.padding(top = 8.dp)) {
            Button(onClick = { section = "push" }) { Text(if (section == "push") "[推送]" else "推送") }
            Button(onClick = { section = "transfer" }, modifier = Modifier.padding(start = 12.dp)) {
                Text(if (section == "transfer") "[传输]" else "传输")
            }
        }
        if (section == "push") {
            Column(modifier = Modifier.padding(top = 8.dp)) {
                Text("推送地址前缀：${prefix.ifBlank { "未获取到地址" }}", style = MaterialTheme.typography.bodyMedium)
                Text("在手机浏览器打开下方地址并拼接视频链接，即可推送到本机播放",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(modifier = Modifier.padding(top = 8.dp)) {
                    Button(onClick = { vm.showPushQr() }) { Text("扫码推送") }
                    Button(onClick = { vm.copyPrefix() }, modifier = Modifier.padding(start = 12.dp)) { Text("复制前缀") }
                }
                if (!running) Text("本地服务未启动，推送功能不可用", style = MaterialTheme.typography.bodySmall)
            }
        } else {
            Column(modifier = Modifier.padding(top = 8.dp)) {
                Text("传输访问地址：${address.ifBlank { "未启动" }}", style = MaterialTheme.typography.bodyMedium)
                Text("用手机或电脑浏览器访问下方地址上传文件到本机",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(modifier = Modifier.padding(top = 8.dp)) {
                    Button(onClick = { vm.showTransferQr() }) { Text("扫码传输") }
                    Button(onClick = { vm.copyAddress() }, modifier = Modifier.padding(start = 12.dp)) { Text("复制地址") }
                    Button(onClick = { vm.loadShareInfo() }, modifier = Modifier.padding(start = 12.dp)) { Text("刷新") }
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
                        Button(onClick = { vm.deleteTransferFile(f.name) }) { Text("删除") }
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaItemRow(items: List<MediaItem>, onClick: (MediaItem) -> Unit) {
    if (items.isEmpty()) {
        Text("暂无内容", style = MaterialTheme.typography.bodyMedium)
        return
    }
    LazyRow(contentPadding = PaddingValues(vertical = 8.dp)) {
        items(items, key = { it.id }) { item ->
            Card(onClick = { onClick(item) }, modifier = Modifier.padding(end = 12.dp).width(180.dp)) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                    Text(item.siteName, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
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
