package com.newtv.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.newtv.ui.theme.NewTvTheme

@Composable
fun LiveScreen(modifier: Modifier = Modifier) {
    val channels = listOf("CCTV1 综合", "CCTV2 财经", "CCTV5 体育", "湖南卫视", "浙江卫视", "东方卫视",
        "北京卫视", "江苏卫视", "广东卫视", "深圳卫视", "凤凰卫视", "电影频道")
    LazyColumn(modifier = modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("直播", style = MaterialTheme.typography.headlineMedium) }
        item { Text("默认源 migu（离线预览）", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(channels) { name ->
            Card(onClick = {}, modifier = Modifier.fillMaxWidth()) {
                Text(name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp))
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun LivePreview() { NewTvTheme { LiveScreen() } }
