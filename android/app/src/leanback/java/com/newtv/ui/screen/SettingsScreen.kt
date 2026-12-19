/*
 * TV 设置页：完整 40+ 设置项（对齐历史前端 SettingsPage + 官方 ProfileScreen 分栏布局）。
 * 左侧分组导航 ListItem，右侧设置项列表；布尔项直接翻转，选项项弹 Dialog，文本项弹输入 Dialog。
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
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ListItem
import androidx.tv.material3.ListItemDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.newtv.data.AppConfig
import com.newtv.ui.theme.NewTvTheme
import com.newtv.viewmodel.MainViewModel

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SettingsScreen(
    vm: MainViewModel,
    onGoMine: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val config by vm.config.collectAsStateWithLifecycle()
    val message by vm.configMessage.collectAsStateWithLifecycle()
    val sites by vm.sites.collectAsStateWithLifecycle()
    var groupIndex by remember { mutableStateOf(0) }
    val firstFocus = remember { FocusRequester() }
    var dialogEntry by remember { mutableStateOf<SettingEntry?>(null) }
    var textInput by remember { mutableStateOf<SettingEntry?>(null) }
    var showSiteDialog by remember { mutableStateOf(false) }
    var infoDialog by remember { mutableStateOf<Pair<String, String>?>(null) }

    androidx.compose.runtime.LaunchedEffect(Unit) { firstFocus.requestFocus() }

    Row(modifier = modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 16.dp)) {
        // 左侧分组导航（官方 ProfileScreen 风格）
        Column(
            modifier = Modifier.fillMaxWidth(0.28f).fillMaxHeight()
                .verticalScroll(rememberScrollState()).focusRestorer().focusGroup(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("设置", style = MaterialTheme.typography.displaySmall)
            SettingsData.groups.forEachIndexed { i, group ->
                ListItem(
                    headlineContent = { Text(group.title, style = MaterialTheme.typography.bodyMedium) },
                    selected = i == groupIndex,
                    onClick = { groupIndex = i },
                    scale = ListItemDefaults.scale(focusedScale = 1f),
                    shape = ListItemDefaults.shape(shape = MaterialTheme.shapes.extraSmall),
                    modifier = Modifier.fillMaxWidth()
                        .then(if (i == 0) Modifier.focusRequester(firstFocus) else Modifier),
                )
            }
        }

        // 右侧设置项列表
        Column(
            modifier = Modifier.fillMaxSize().padding(start = 32.dp)
                .verticalScroll(rememberScrollState()).focusGroup(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(SettingsData.groups[groupIndex].title, style = MaterialTheme.typography.headlineMedium)
            message?.let { Text(it, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary) }
            SettingsData.groups[groupIndex].entries.forEach { entry ->
                ListItem(
                    headlineContent = { Text(entry.label, style = MaterialTheme.typography.bodyMedium) },
                    trailingContent = { Text(entry.valueLabel(config), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant) },
                    selected = false,
                    onClick = {
                        when {
                            entry.action.isNotEmpty() -> SettingsData.handleAction(entry, vm,
                                { showSiteDialog = true }, { textInput = it },
                                { title, content -> infoDialog = title to content }, { onGoMine() })
                            entry.toggle -> SettingsData.toggle(entry.key, config, vm)
                            entry.options.isNotEmpty() -> dialogEntry = entry
                        }
                    },
                    scale = ListItemDefaults.scale(focusedScale = 1f),
                    shape = ListItemDefaults.shape(shape = MaterialTheme.shapes.extraSmall),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    // 选项弹窗
    dialogEntry?.let { entry ->
        Dialog(onDismissRequest = { dialogEntry = null }) {
            Column(modifier = Modifier.fillMaxWidth(0.5f).padding(24.dp)) {
                Text(entry.label, style = MaterialTheme.typography.titleLarge)
                entry.options.forEach { (label, value) ->
                    Button(onClick = {
                        SettingsData.applyOption(entry.key, value, vm)
                        dialogEntry = null
                    }, modifier = Modifier.padding(top = 8.dp)) { Text(label) }
                }
                Button(onClick = { dialogEntry = null }, modifier = Modifier.padding(top = 16.dp)) { Text("取消") }
            }
        }
    }

    // 文本输入弹窗
    textInput?.let { entry ->
        TextInputDialog(entry = entry, config = config, vm = vm, onDismiss = { textInput = null })
    }

    // 信息弹窗（诊断日志/版本信息）
    infoDialog?.let { (title, content) ->
        Dialog(onDismissRequest = { infoDialog = null }) {
            Column(modifier = Modifier.fillMaxWidth(0.7f).padding(24.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Text(content, style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 12.dp))
                Button(onClick = { infoDialog = null }, modifier = Modifier.padding(top = 16.dp)) { Text("关闭") }
            }
        }
    }

    // 首页站源选择弹窗（对齐重构前 SourceSheet / SettingsPage 的站点列表）
    if (showSiteDialog) {
        Dialog(onDismissRequest = { showSiteDialog = false }) {
            Column(modifier = Modifier.fillMaxWidth(0.55f).padding(24.dp)) {
                Text("首页站源", style = MaterialTheme.typography.titleLarge)
                if (sites.isEmpty()) {
                    Text("请先设置配置地址", style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 12.dp))
                }
                sites.forEach { site ->
                    Button(onClick = {
                        vm.selectSite(site)
                        showSiteDialog = false
                    }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        Text("${site.name}${if (site.key == config.homeSite) "（当前）" else ""}")
                    }
                }
                Button(onClick = { showSiteDialog = false }, modifier = Modifier.padding(top = 16.dp)) { Text("关闭") }
            }
        }
    }
}

@Composable
private fun TextInputDialog(entry: SettingEntry, config: AppConfig, vm: MainViewModel, onDismiss: () -> Unit) {
    val initial = when (entry.key) {
        "apiUrl" -> config.apiUrl
        "liveUrl" -> config.liveUrl
        "danmuApi" -> config.danmuApi
        "dohUrl" -> config.dohUrl
        "epgUrl" -> config.epgUrl
        else -> ""
    }
    var input by remember { mutableStateOf(initial) }
    Dialog(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth(0.6f).padding(24.dp)) {
            Text(entry.label, style = MaterialTheme.typography.titleLarge)
            Surface(
                onClick = {},
                shape = ClickableSurfaceDefaults.shape(MaterialTheme.shapes.extraSmall),
                border = ClickableSurfaceDefaults.border(
                    focusedBorder = Border(
                        border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
                        shape = MaterialTheme.shapes.extraSmall,
                    ),
                ),
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            ) {
                BasicTextField(
                    value = input, onValueChange = { input = it }, singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                )
            }
            Row(modifier = Modifier.padding(top = 16.dp)) {
                Button(onClick = {
                    SettingsData.saveText(entry.key, input, vm)
                    onDismiss()
                }) { Text("保存") }
                Button(onClick = onDismiss, modifier = Modifier.padding(start = 12.dp)) { Text("取消") }
            }
        }
    }
}

@Preview(device = Devices.TV_1080p, showBackground = true, name = "TV")
@Composable
private fun SettingsScreenPreview() {
    NewTvTheme { Text("设置预览") }
}
