/*
 * 结构对齐 tv-samples/JetStreamCompose 的 presentation/screens/ 各页：LazyColumn + @Preview。
 */
package com.newtv.ui.screen

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Card
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.newtv.ui.theme.NewTvTheme

@Composable
fun LiveScreen(
    onActivityBackPressed: () -> Unit,
    modifier: Modifier = Modifier,
    channels: List<String> = listOf(
        "CCTV1 综合", "CCTV2 财经", "CCTV5 体育", "湖南卫视", "浙江卫视", "东方卫视",
        "北京卫视", "江苏卫视", "广东卫视", "深圳卫视", "凤凰卫视", "电影频道",
    ),
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
    ) {
        item { Text("直播 · 默认源 migu（离线预览）", style = MaterialTheme.typography.titleLarge) }
        items(channels) { name ->
            Card(onClick = {}) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                )
            }
        }
    }
}

@Preview(device = Devices.TV_1080p, showBackground = true, name = "TV")
@Composable
private fun LiveScreenPreview() {
    NewTvTheme { LiveScreen(onActivityBackPressed = {}) }
}
