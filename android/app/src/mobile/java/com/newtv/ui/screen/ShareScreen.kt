package com.newtv.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.newtv.data.MediaItem
import com.newtv.viewmodel.MainViewModel

/**
 * 我的：对标主流视频 App 个人中心——顶部渐变头图 + 头像/昵称 + 数据统计 +
 * 功能入口 + 观看历史/收藏横滑卡片 + 推送/传输分段。
 */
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
    var section by remember { mutableStateOf("push") }

    Column(modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        // 顶部渐变头图 + 头像 + 昵称
        Box(
            modifier = Modifier.fillMaxWidth().height(150.dp)
                .background(Brush.verticalGradient(
                    listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary),
                )),
        ) {
            Row(modifier = Modifier.align(Alignment.BottomStart).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(64.dp).clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.25f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("影", style = MaterialTheme.typography.headlineMedium, color = Color.White)
                }
                Column(modifier = Modifier.padding(start = 16.dp)) {
                    Text("影视爱好者", style = MaterialTheme.typography.titleLarge, color = Color.White)
                    Text("尽享海量影视内容", style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.85f))
                }
            }
        }

        Column(modifier = Modifier.padding(16.dp)) {
            // 数据统计
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                StatItem("${history.size}", "观看历史")
                StatItem("${favorites.size}", "我的收藏")
                StatItem("${files.size}", "传输文件")
            }

            // 观看历史横滑卡片
            SectionTitle("观看历史", if (history.isNotEmpty()) "清空" to { vm.clearHistory() } else null)
            if (history.isEmpty()) {
                Text("暂无观看历史", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                MediaCardRail(history.take(20), onOpenMedia)
            }

            // 我的收藏横滑卡片
            SectionTitle("我的收藏", null)
            if (favorites.isEmpty()) {
                Text("暂无收藏", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                MediaCardRail(favorites.take(20), onOpenMedia)
            }

            // 远程推送 / 传输分段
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
}

@Composable
private fun StatItem(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SectionTitle(title: String, action: Pair<String, () -> Unit>?) {
    Row(modifier = Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        action?.let { TextButton(onClick = it.second) { Text(it.first) } }
    }
}

@Composable
private fun MediaCardRail(items: List<MediaItem>, onClick: (MediaItem) -> Unit) {
    LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(items, key = { it.siteKey + it.id }) { item ->
            Card(onClick = { onClick(item) }, modifier = Modifier.width(104.dp)) {
                Column {
                    Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f)) {
                        if (item.poster.isNotBlank()) {
                            AsyncImage(
                                model = ImageRequest.Builder(LocalContext.current)
                                    .data(item.poster).crossfade(true).build(),
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center) {
                                Text(item.title, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(8.dp))
                            }
                        }
                    }
                    Text(item.title, style = MaterialTheme.typography.labelMedium, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(6.dp))
                }
            }
        }
    }
}
