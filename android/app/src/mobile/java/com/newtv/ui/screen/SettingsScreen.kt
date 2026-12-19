package com.newtv.ui.screen

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.newtv.viewmodel.MainViewModel

@Composable
fun SettingsScreen(vm: MainViewModel, modifier: Modifier = Modifier) {
    val savedUrl by vm.apiUrl.collectAsStateWithLifecycle()
    val message by vm.configMessage.collectAsStateWithLifecycle()
    var input by remember(savedUrl) { mutableStateOf(savedUrl) }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
    ) {
        Text("设置", style = MaterialTheme.typography.headlineMedium)

        // 配置地址输入（核心入口）
        Text("订阅配置", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 20.dp))
        OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            label = { Text("配置地址（JSON 订阅地址）") },
            placeholder = { Text("https://example.com/config.json") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
        Row(modifier = Modifier.padding(top = 8.dp)) {
            Button(onClick = { vm.saveApiUrl(input) }) { Text("保存并加载") }
        }
        message?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
        }

        Text("说明", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 24.dp))
        Text("输入你的订阅配置地址后，App 会自动拉取站点并加载首页数据。",
            style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
    }
}
