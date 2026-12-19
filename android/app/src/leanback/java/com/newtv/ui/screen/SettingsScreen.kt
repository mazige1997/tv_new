/*
 * TV 设置页：配置地址输入（BasicTextField + Surface，对齐官方 SearchScreen 的输入框模式）
 * + 设置项列表（ListItem，对齐官方 ProfileScreen.kt:73-221）。
 */
package com.newtv.ui.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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

@Composable
fun SettingsScreen(vm: MainViewModel, modifier: Modifier = Modifier) {
    val savedUrl by vm.apiUrl.collectAsStateWithLifecycle()
    val message by vm.configMessage.collectAsStateWithLifecycle()
    var input by remember(savedUrl) { mutableStateOf(savedUrl) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .focusRestorer()
            .focusGroup()
            .padding(horizontal = 48.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("设置", style = MaterialTheme.typography.displaySmall)

        Text("订阅配置", style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))

        // 配置地址输入框（焦点友好，遥控器可输入）
        Surface(
            onClick = {},
            shape = ClickableSurfaceDefaults.shape(MaterialTheme.shapes.extraSmall),
            border = ClickableSurfaceDefaults.border(
                focusedBorder = Border(
                    border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
                    shape = MaterialTheme.shapes.extraSmall,
                ),
            ),
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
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
                            Text("输入配置地址（JSON 订阅地址）", style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                },
            )
        }

        Row(modifier = Modifier.padding(top = 8.dp)) {
            Button(onClick = { vm.saveApiUrl(input) }) { Text("保存并加载") }
        }
        message?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
        }

        Text("说明", style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 24.dp))
        Text("输入你的订阅配置地址后，App 会自动拉取站点并加载首页数据。",
            style = MaterialTheme.typography.bodyMedium)
    }
}

@Preview(device = Devices.TV_1080p, showBackground = true, name = "TV")
@Composable
private fun SettingsScreenPreview() {
    NewTvTheme { Text("设置预览") }
}
