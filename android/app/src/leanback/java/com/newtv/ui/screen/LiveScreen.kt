/*
 * TV 直播页：对齐官方 FavouritesScreen/MoviesScreen 的网格布局，
 * 频道分类 chips + 频道卡片网格（主流视频 App 直播页样式）。
 */
package com.newtv.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.Card
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.newtv.ui.theme.NewTvTheme

@Composable
fun LiveScreen(modifier: Modifier = Modifier) {
    val groups = listOf("央视", "卫视", "其他")
    var selected by remember { mutableStateOf(0) }
    val channels = when (selected) {
        0 -> listOf("CCTV1 综合", "CCTV2 财经", "CCTV5 体育", "CCTV8 电视剧", "CCTV9 纪录")
        1 -> listOf("湖南卫视", "浙江卫视", "东方卫视", "北京卫视", "江苏卫视", "广东卫视")
        else -> listOf("凤凰卫视", "电影频道", "少儿频道", "体育频道")
    }

    Column(modifier = modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 16.dp)) {
        Text("直播", style = MaterialTheme.typography.displaySmall)
        Text("默认源 migu（离线预览）", style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(modifier = Modifier.padding(top = 12.dp)) {
            groups.forEachIndexed { i, g ->
                Button(onClick = { selected = i }, modifier = Modifier.padding(end = 12.dp)) {
                    Text(if (i == selected) "[$g]" else g)
                }
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            contentPadding = PaddingValues(top = 16.dp, bottom = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(channels, key = { it }) { name ->
                Card(onClick = {}) {
                    Text(name, style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(20.dp))
                }
            }
        }
    }
}

@Preview(device = Devices.TV_1080p, showBackground = true, name = "TV")
@Composable
private fun LiveScreenPreview() {
    NewTvTheme { LiveScreen() }
}
