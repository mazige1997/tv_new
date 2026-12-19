package com.newtv.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.newtv.ui.preview.PreviewData
import com.newtv.ui.theme.NewTvTheme

@Composable
fun DetailScreen(itemId: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    BackHandler(onBack = onBack)   // 对齐官方 MovieDetailsScreen.kt:55，系统返回键可退出详情
    val media = PreviewData.category.firstOrNull { it.id == itemId }
        ?: PreviewData.home.firstOrNull { it.id == itemId }
        ?: PreviewData.category.first()
    Column(modifier = modifier.fillMaxSize()) {
        Row(modifier = Modifier.padding(16.dp)) {
            Button(onClick = onBack) { Text("返回") }
        }
        Card(modifier = Modifier.fillMaxWidth().height(180.dp).padding(horizontal = 16.dp)) {
            Column(Modifier.padding(16.dp)) {
                Text(media.name, style = MaterialTheme.typography.titleLarge)
                Text("${media.year} · ${media.remarks}", style = MaterialTheme.typography.bodyMedium)
                Row(modifier = Modifier.padding(top = 12.dp)) {
                    Button(onClick = {}) { Text("▶ 播放") }
                    Button(onClick = {}, modifier = Modifier.padding(start = 8.dp)) { Text("换源") }
                }
            }
        }
        Text("选集", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp))
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 64.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items((1..24).toList()) { ep ->
                Card(onClick = {}, modifier = Modifier.padding(4.dp)) {
                    Text("第${ep}集", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(12.dp))
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun DetailPreview() { NewTvTheme { DetailScreen(itemId = "c1", onBack = {}) } }
