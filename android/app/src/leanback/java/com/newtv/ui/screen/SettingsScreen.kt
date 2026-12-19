/*
 * 逐行对齐 tv-samples/JetStreamCompose 的 presentation/screens/profile/ProfileScreen.kt:73-221：
 * ListItem(trailingContent/headlineContent/selected/scale/colors/shape) + focusGroup/focusRestorer +
 * verticalScroll + @Preview(Devices.TV_1080p)。
 */
package com.newtv.ui.screen

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ListItem
import androidx.tv.material3.ListItemDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.newtv.ui.theme.NewTvTheme

@Composable
fun SettingsScreen(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .fillMaxHeight()
            .focusRestorer()
            .focusGroup()
            .padding(horizontal = 48.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("设置", style = MaterialTheme.typography.displaySmall)
        SettingGroup("配置", listOf(
            "配置地址" to "https://…/sub.json", "配置历史" to "3 条",
            "首页站源" to "播剧影视", "直播源" to "migu（默认）",
        ))
        SettingGroup("播放", listOf("播放器" to "EXO", "自动换线" to "开", "画面缩放" to "默认"))
        SettingGroup("界面与搜索", listOf("主题" to "浅色", "首页推荐" to "站点推荐", "聚合搜索" to "开"))
        SettingGroup("工具", listOf("清空观看历史" to "—", "检查更新" to "Releases", "关于" to "0.2.0"))
    }
}

@Composable
private fun SettingGroup(title: String, rows: List<Pair<String, String>>) {
    Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp))
    rows.forEach { (label, value) ->
        ListItem(
            headlineContent = { Text(label, style = MaterialTheme.typography.bodyMedium) },
            trailingContent = {
                Text(value, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            },
            selected = false,
            onClick = {},
            scale = ListItemDefaults.scale(focusedScale = 1f),
            colors = ListItemDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.inverseSurface,
            ),
            shape = ListItemDefaults.shape(shape = MaterialTheme.shapes.extraSmall),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Preview(device = Devices.TV_1080p, showBackground = true, name = "TV")
@Composable
private fun SettingsScreenPreview() {
    NewTvTheme { SettingsScreen() }
}
