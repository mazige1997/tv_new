package com.newtv.ui.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.newtv.ui.theme.NewTvTheme

@Composable
fun SettingsScreen(modifier: Modifier = Modifier) {
    LazyColumn(modifier = modifier.fillMaxSize()) {
        item { Text("设置", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(16.dp)) }
        group("配置", listOf("配置地址" to "https://…/sub.json", "首页站源" to "播剧影视", "直播源" to "migu"))
        group("播放", listOf("播放器" to "EXO", "自动换线" to "开", "画面缩放" to "默认"))
        group("界面与搜索", listOf("主题" to "浅色", "聚合搜索" to "开"))
        group("工具", listOf("清空历史" to "—", "检查更新" to "Releases", "关于" to "0.2.0"))
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.group(title: String, rows: List<Pair<String, String>>) {
    item { Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(16.dp)) }
    rows.forEach { (label, value) ->
        item {
            // 对齐官方 HelpAndSupportSection.kt:73-77：material3 ListItem 的 headlineContent 重载无 onClick，
            // 点击用 Modifier.clickable（不是 tv-material 的 onClick 重载）
            ListItem(
                modifier = Modifier.clickable {},
                headlineContent = { Text(label) },
                supportingContent = { Text(value) },
            )
            HorizontalDivider()
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun SettingsPreview() { NewTvTheme { SettingsScreen() } }
