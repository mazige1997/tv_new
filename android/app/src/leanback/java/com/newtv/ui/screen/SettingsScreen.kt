/*
 * TV 设置页：左右分栏（对齐官方 ProfileScreen.kt:91-144）：
 * 左侧 32% 导航 ListItem（focusRequester 初始聚焦），右侧内容区。
 * 配置地址输入在「配置」分区（对齐官方 SearchScreen 输入框 + 官方 Dialog 焦点边框）。
 */
package com.newtv.ui.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ListItem
import androidx.tv.material3.ListItemDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.newtv.ui.theme.NewTvTheme
import com.newtv.viewmodel.MainViewModel

private enum class SettingsSection(val title: String) {
    Config("配置"), Playback("播放"), Ui("界面"), Tools("工具"), About("关于");
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SettingsScreen(vm: MainViewModel, modifier: Modifier = Modifier) {
    var section by remember { mutableStateOf(SettingsSection.Config) }
    val savedUrl by vm.apiUrl.collectAsStateWithLifecycle()
    val message by vm.configMessage.collectAsStateWithLifecycle()
    var input by remember(savedUrl) { mutableStateOf(savedUrl) }
    val firstFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) { firstFocus.requestFocus() }

    Row(modifier = modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 16.dp)) {
        // 左侧导航（32%）
        Column(
            modifier = Modifier.fillMaxWidth(0.32f).fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .focusRestorer().focusGroup(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("设置", style = MaterialTheme.typography.displaySmall)
            SettingsSection.entries.forEachIndexed { index, s ->
                ListItem(
                    headlineContent = { Text(s.title, style = MaterialTheme.typography.bodyMedium) },
                    selected = section == s,
                    onClick = { section = s },
                    scale = ListItemDefaults.scale(focusedScale = 1f),
                    shape = ListItemDefaults.shape(shape = MaterialTheme.shapes.extraSmall),
                    modifier = Modifier.fillMaxWidth()
                        .then(if (index == 0) Modifier.focusRequester(firstFocus) else Modifier),
                )
            }
        }

        // 右侧内容区
        Column(
            modifier = Modifier.fillMaxSize().padding(start = 32.dp)
                .verticalScroll(rememberScrollState()).focusGroup(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(section.title, style = MaterialTheme.typography.headlineMedium)
            when (section) {
                SettingsSection.Config -> {
                    Text("订阅配置地址", style = MaterialTheme.typography.titleMedium)
                    Surface(
                        onClick = {},
                        shape = ClickableSurfaceDefaults.shape(MaterialTheme.shapes.extraSmall),
                        border = ClickableSurfaceDefaults.border(
                            focusedBorder = Border(
                                border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
                                shape = MaterialTheme.shapes.extraSmall,
                            ),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        BasicTextField(
                            value = input,
                            onValueChange = { input = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            decorationBox = { inner ->
                                androidx.compose.foundation.layout.Box {
                                    inner()
                                    if (input.isEmpty()) {
                                        Text("输入配置地址（JSON 订阅地址）",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            },
                        )
                    }
                    Button(onClick = { vm.saveApiUrl(input) }) { Text("保存并加载") }
                    message?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary)
                    }
                }
                SettingsSection.Playback -> {
                    Text("播放器：EXO（默认）", style = MaterialTheme.typography.bodyMedium)
                    Text("自动换线：开", style = MaterialTheme.typography.bodyMedium)
                }
                SettingsSection.Ui -> {
                    Text("主题：深色（TV 观看）", style = MaterialTheme.typography.bodyMedium)
                    Text("聚合搜索：开", style = MaterialTheme.typography.bodyMedium)
                }
                SettingsSection.Tools -> {
                    Button(onClick = { vm.clearHistory() }) { Text("清空观看历史") }
                    Button(onClick = { vm.clearSearchWords() }) { Text("清空搜索历史") }
                }
                SettingsSection.About -> {
                    Text("NewTV 0.2.0 · Compose TV", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Preview(device = Devices.TV_1080p, showBackground = true, name = "TV")
@Composable
private fun SettingsScreenPreview() {
    NewTvTheme { Text("设置预览") }
}
