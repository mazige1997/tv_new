/*
 * 手机设置页：完整 40+ 设置项（与 TV 版共用 SettingsData，对齐历史前端 SettingsPage）。
 * material3 组件（ListItem/AlertDialog/OutlinedTextField），触摸/鼠标友好。
 */
package com.newtv.ui.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.newtv.data.AppConfig
import com.newtv.viewmodel.MainViewModel

@Composable
fun SettingsScreen(
    vm: MainViewModel,
    onGoMine: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val config by vm.config.collectAsStateWithLifecycle()
    val message by vm.configMessage.collectAsStateWithLifecycle()
    val sites by vm.sites.collectAsStateWithLifecycle()
    var dialogEntry by remember { mutableStateOf<SettingEntry?>(null) }
    var textEntry by remember { mutableStateOf<SettingEntry?>(null) }
    var showSiteDialog by remember { mutableStateOf(false) }
    var infoDialog by remember { mutableStateOf<Pair<String, String>?>(null) }

    Column(modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("设置", style = MaterialTheme.typography.headlineMedium)
        message?.let {
            Text(it, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp))
        }
        SettingsData.groups.forEach { group ->
            Text(group.title, style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 20.dp))
            group.entries.forEach { entry ->
                ListItem(
                    headlineContent = { Text(entry.label) },
                    supportingContent = { Text(entry.valueLabel(config)) },
                    modifier = Modifier.fillMaxWidth().clickable {
                        when {
                            entry.action.isNotEmpty() -> SettingsData.handleAction(entry, vm,
                                { showSiteDialog = true }, { textEntry = it },
                                { title, content -> infoDialog = title to content }, { onGoMine() })
                            entry.toggle -> SettingsData.toggle(entry.key, config, vm)
                            entry.options.isNotEmpty() -> dialogEntry = entry
                        }
                    },
                )
            }
        }
    }

    // 选项弹窗
    dialogEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = { dialogEntry = null },
            title = { Text(entry.label) },
            text = {
                Column {
                    entry.options.forEach { (label, value) ->
                        TextButton(onClick = {
                            SettingsData.applyOption(entry.key, value, vm)
                            dialogEntry = null
                        }) { Text(label) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { dialogEntry = null }) { Text("取消") } },
        )
    }

    // 文本输入弹窗
    textEntry?.let { entry ->
        TextInputDialog(entry = entry, config = config, vm = vm, onDismiss = { textEntry = null })
    }

    // 信息弹窗（诊断日志/版本信息）
    infoDialog?.let { (title, content) ->
        AlertDialog(
            onDismissRequest = { infoDialog = null },
            title = { Text(title) },
            text = { Text(content) },
            confirmButton = { TextButton(onClick = { infoDialog = null }) { Text("关闭") } },
        )
    }

    // 首页站源选择弹窗（借鉴重构前 SourceSheet，用 material3 AlertDialog 实现）
    if (showSiteDialog) {
        AlertDialog(
            onDismissRequest = { showSiteDialog = false },
            title = { Text("首页站源") },
            text = {
                Column {
                    if (sites.isEmpty()) Text("请先设置配置地址")
                    sites.forEach { site ->
                        TextButton(onClick = {
                            vm.selectSite(site)
                            showSiteDialog = false
                        }) {
                            Text("${site.name}${if (site.key == config.homeSite) "（当前）" else ""}")
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSiteDialog = false }) { Text("关闭") } },
        )
    }
}

@Composable
private fun TextInputDialog(
    entry: SettingEntry,
    config: AppConfig,
    vm: MainViewModel,
    onDismiss: () -> Unit,
) {
    val initial = when (entry.key) {
        "apiUrl" -> config.apiUrl
        "liveUrl" -> config.liveUrl
        "danmuApi" -> config.danmuApi
        "dohUrl" -> config.dohUrl
        "epgUrl" -> config.epgUrl
        else -> ""
    }
    var input by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(entry.label) },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                label = { Text("输入内容") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = {
                SettingsData.saveText(entry.key, input, vm)
                onDismiss()
            }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
