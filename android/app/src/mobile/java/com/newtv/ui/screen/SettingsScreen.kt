/*
 * 手机设置页：对标主流 App 设置页——分组卡片 + 图标 + 标题 + 值/开关 + 箭头，
 * 40+ 设置项与 TV 版共用 SettingsData，触摸/鼠标友好（Material3）。
 */
package com.newtv.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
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

    Column(modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState())
        .background(MaterialTheme.colorScheme.surface)) {
        // 顶部标题区
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp)) {
            Text("设置", style = MaterialTheme.typography.headlineLarge)
            Text("个性化你的观看体验", style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            message?.let {
                Text(it, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
            }
        }
        SettingsData.groups.forEach { group ->
            Text(group.title, style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                shape = RoundedCornerShape(12.dp),
            ) {
                Column {
                    group.entries.forEachIndexed { index, entry ->
                        SettingRow(entry, config, vm, onGoMine,
                            onDialog = { dialogEntry = it },
                            onText = { textEntry = it },
                            onSite = { showSiteDialog = true },
                            onInfo = { title, content -> infoDialog = title to content })
                        if (index < group.entries.size - 1) {
                            HorizontalDivider(modifier = Modifier.padding(start = 56.dp), thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        }
        Text("NewTV · 基于 TVBox + Compose 重构", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp))
    }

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
    textEntry?.let { entry ->
        TextInputDialog(entry = entry, config = config, vm = vm, onDismiss = { textEntry = null })
    }
    infoDialog?.let { (title, content) ->
        AlertDialog(
            onDismissRequest = { infoDialog = null },
            title = { Text(title) },
            text = { Text(content) },
            confirmButton = { TextButton(onClick = { infoDialog = null }) { Text("关闭") } },
        )
    }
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

/** 单个设置行：图标 + 标题 + 值/开关 + 箭头（主流 App 设置项样式）。 */
@Composable
private fun SettingRow(
    entry: SettingEntry,
    config: AppConfig,
    vm: MainViewModel,
    onGoMine: () -> Unit,
    onDialog: (SettingEntry) -> Unit,
    onText: (SettingEntry) -> Unit,
    onSite: () -> Unit,
    onInfo: (String, String) -> Unit,
) {
    val icon = iconFor(entry.key, entry.action)
    Row(
        modifier = Modifier.fillMaxWidth().height(56.dp).clickable {
            when {
                entry.action.isNotEmpty() -> SettingsData.handleAction(entry, vm, onSite, onText, onInfo, { onGoMine() })
                entry.options.isNotEmpty() -> onDialog(entry)
                // toggle 项点击整行也可切换
                entry.toggle -> SettingsData.toggle(entry.key, config, vm)
            }
        }.padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 图标圆形底
        Box(modifier = Modifier.size(36.dp).background(
            MaterialTheme.colorScheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(20.dp))
        }
        Column(modifier = Modifier.padding(start = 12.dp).weight(1f)) {
            Text(entry.label, style = MaterialTheme.typography.bodyLarge)
            if (!entry.toggle && entry.valueLabel(config).isNotBlank()) {
                Text(entry.valueLabel(config), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
        if (entry.toggle) {
            val checked = entry.valueLabel(config) == "开启"
            Switch(
                checked = checked,
                onCheckedChange = { SettingsData.toggle(entry.key, config, vm) },
                colors = SwitchDefaults.colors(checkedThumbColor = MaterialTheme.colorScheme.primary),
            )
        } else {
            Icon(Icons.Default.ChevronRight, contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
    }
}

/** 设置项图标映射（按 key/action）。 */
private fun iconFor(key: String, action: String): ImageVector = when {
    key == "apiUrl" || action == "api" || action == "apiHistory" -> Icons.Default.Link
    key == "homeSite" || action == "site" || action == "homeSite" -> Icons.Default.LiveTv
    key == "liveUrl" || action == "liveUrl" || key == "epgUrl" -> Icons.Default.LiveTv
    key == "player" || key == "scale" || key == "speed" || key == "autoSwitch" -> Icons.Default.PlayCircle
    key == "danmuOpen" || key == "danmuApi" || key == "subtitle" -> Icons.Default.Info
    key == "searchThumb" || key == "fastSearch" -> Icons.Default.Search
    action == "clearCache" || action == "clearHistory" || action == "export" || action == "import" -> Icons.Default.Storage
    action == "sniff" || action == "share" -> Icons.Default.Share
    key.isEmpty() || action == "update" || action == "about" || action == "log" -> Icons.Default.Settings
    else -> Icons.Default.Settings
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
