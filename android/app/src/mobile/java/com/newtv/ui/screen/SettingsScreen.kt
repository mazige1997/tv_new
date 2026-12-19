/*
 * 手机设置页：主流 App 设置体验 —— 白底分组卡片 + 浅蓝圆角图标 + 右对齐当前值/开关 +
 * 危险操作二次确认 + 选项/站源弹窗选中高亮，40+ 设置项与 TV 版共用 SettingsData。
 */
package com.newtv.ui.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CallMerge
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Opacity
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.newtv.data.AppConfig
import com.newtv.ui.theme.AccentRed
import com.newtv.ui.theme.AccentRedSoft
import com.newtv.ui.theme.BrandBlue
import com.newtv.ui.theme.BrandBlueSoft
import com.newtv.ui.theme.FillGray
import com.newtv.ui.theme.Ink
import com.newtv.ui.theme.InkSecondary
import com.newtv.ui.theme.InkTertiary
import com.newtv.ui.theme.LineGray
import com.newtv.viewmodel.MainViewModel
import kotlinx.coroutines.delay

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
    var confirmEntry by remember { mutableStateOf<SettingEntry?>(null) }

    // 配置提示自动消失，避免一直挂在页面顶部
    LaunchedEffect(message) {
        if (message != null) {
            delay(2500)
            vm.clearConfigMessage()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFFF7F8FA))
            .verticalScroll(rememberScrollState()),
    ) {
        // 顶部标题区（与直播/首页统一起始边距、字号与字重）
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("设置", color = Ink, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = "个性化你的观看体验",
                    color = InkTertiary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        message?.let { msg ->
            Row(
                modifier = Modifier
                    .padding(start = 16.dp, end = 16.dp, top = 6.dp)
                    .clip(RoundedCornerShape(50))
                    .background(BrandBlueSoft)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text(msg, color = BrandBlue, fontSize = 12.sp)
            }
        }

        SettingsData.groups.forEach { group ->
            Text(
                text = group.title,
                color = InkTertiary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 8.dp),
            )
            Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                shape = RoundedCornerShape(12.dp),
                color = Color.White,
                border = BorderStroke(1.dp, LineGray),
            ) {
                Column {
                    group.entries.forEachIndexed { index, entry ->
                        SettingRow(
                            entry = entry,
                            config = config,
                            onClick = {
                                when {
                                    entry.action == "clearCache" || entry.action == "clearHistory" -> confirmEntry = entry
                                    entry.action.isNotEmpty() -> SettingsData.handleAction(
                                        entry = entry,
                                        vm = vm,
                                        onSelectSite = { showSiteDialog = true },
                                        onTextInput = { textEntry = it },
                                        onInfo = { title, content -> infoDialog = title to content },
                                        onNavigate = { _ -> onGoMine() },
                                    )
                                    entry.options.isNotEmpty() -> dialogEntry = entry
                                    entry.toggle -> SettingsData.toggle(entry.key, config, vm)
                                }
                            },
                            onToggle = { SettingsData.toggle(entry.key, config, vm) },
                        )
                        if (index < group.entries.size - 1) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 54.dp),
                                thickness = 0.5.dp,
                                color = LineGray,
                            )
                        }
                    }
                }
            }
        }
        Text(
            text = "NewTV · 基于 TVBox + Compose 重构",
            color = InkTertiary,
            fontSize = 11.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
        )
    }

    // 选项弹窗（当前项蓝色高亮 + 勾选）
    dialogEntry?.let { entry ->
        val current = entry.valueLabel(config)
        AlertDialog(
            onDismissRequest = { dialogEntry = null },
            shape = RoundedCornerShape(16.dp),
            containerColor = Color.White,
            title = { Text(entry.label, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()),
                ) {
                    entry.options.forEach { (label, value) ->
                        val selected = label == current
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) BrandBlueSoft else Color.Transparent)
                                .clickable {
                                    SettingsData.applyOption(entry.key, value, vm)
                                    dialogEntry = null
                                }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = label,
                                color = if (selected) BrandBlue else Ink,
                                fontSize = 14.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.weight(1f),
                            )
                            if (selected) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { dialogEntry = null }) {
                    Text("取消", color = InkSecondary)
                }
            },
        )
    }

    // 文本输入弹窗
    textEntry?.let { entry ->
        TextInputDialog(entry = entry, config = config, vm = vm, onDismiss = { textEntry = null })
    }

    // 信息弹窗（日志/版本）
    infoDialog?.let { (title, content) ->
        AlertDialog(
            onDismissRequest = { infoDialog = null },
            shape = RoundedCornerShape(16.dp),
            containerColor = Color.White,
            title = { Text(title, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Box(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    SelectionContainer {
                        Text(content, color = InkSecondary, fontSize = 13.sp, lineHeight = 19.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { infoDialog = null }) {
                    Text("关闭", color = BrandBlue, fontWeight = FontWeight.SemiBold)
                }
            },
        )
    }

    // 首页站源选择弹窗
    if (showSiteDialog) {
        AlertDialog(
            onDismissRequest = { showSiteDialog = false },
            shape = RoundedCornerShape(16.dp),
            containerColor = Color.White,
            title = { Text("首页站源", color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                if (sites.isEmpty()) {
                    Text("请先设置配置地址", color = InkSecondary, fontSize = 14.sp)
                } else {
                    Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
                        sites.forEach { site ->
                            val selected = site.key == config.homeSite
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) BrandBlueSoft else Color.Transparent)
                                    .clickable {
                                        vm.selectSite(site)
                                        showSiteDialog = false
                                    }
                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Default.LiveTv,
                                    contentDescription = null,
                                    tint = if (selected) BrandBlue else InkSecondary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = site.name,
                                        color = if (selected) BrandBlue else Ink,
                                        fontSize = 14.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(site.key, color = InkTertiary, fontSize = 11.sp)
                                }
                                if (selected) {
                                    Icon(Icons.Default.Check, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSiteDialog = false }) {
                    Text("关闭", color = InkSecondary)
                }
            },
        )
    }

    // 危险操作二次确认（清空缓存/历史）
    confirmEntry?.let { entry ->
        val isCache = entry.action == "clearCache"
        AlertDialog(
            onDismissRequest = { confirmEntry = null },
            shape = RoundedCornerShape(16.dp),
            containerColor = Color.White,
            title = {
                Text(if (isCache) "清空缓存" else "清空历史", color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            },
            text = {
                Text(
                    text = if (isCache) "确定要清空本地缓存吗？不会影响已保存的配置与收藏。"
                    else "确定要清空全部观看历史吗？此操作不可恢复。",
                    color = InkSecondary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmEntry = null
                    if (isCache) vm.clearCache() else vm.clearHistory()
                }) {
                    Text("清空", color = AccentRed, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmEntry = null }) {
                    Text("取消", color = InkSecondary)
                }
            },
        )
    }
}

/** 单个设置行：圆角图标 + 标题 + 右对齐当前值/开关 + 箭头。 */
@Composable
private fun SettingRow(
    entry: SettingEntry,
    config: AppConfig,
    onClick: () -> Unit,
    onToggle: () -> Unit,
) {
    val danger = entry.action == "clearCache" || entry.action == "clearHistory"
    val icon = iconFor(entry.key, entry.action)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (danger) AccentRedSoft else BrandBlueSoft),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (danger) AccentRed else BrandBlue,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = entry.label,
            color = Ink,
            fontSize = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (entry.toggle) {
            val checked = toggleChecked(entry.key, config, entry)
            Switch(
                checked = checked,
                onCheckedChange = { onToggle() },
                modifier = Modifier.scale(0.82f),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = BrandBlue,
                    checkedBorderColor = Color.Transparent,
                    uncheckedThumbColor = Color.White,
                    uncheckedTrackColor = Color(0xFFD1D5DB),
                    uncheckedBorderColor = Color.Transparent,
                ),
            )
        } else {
            val value = entry.valueLabel(config)
            if (value.isNotBlank() && !danger) {
                Text(
                    text = value,
                    color = InkTertiary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                    modifier = Modifier.widthIn(max = 132.dp).padding(end = 4.dp),
                )
            }
            Icon(
                Icons.Default.ChevronRight,
                contentDescription = null,
                tint = Color(0xFFC4C9D2),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/** 布尔开关真实状态：不能靠 valueLabel()=="开启" 判断（如 defaultLive 显示"直播/点播首页"）。 */
private fun toggleChecked(key: String, config: AppConfig, entry: SettingEntry): Boolean = when (key) {
    "autoSwitch" -> config.autoSwitch
    "purify" -> config.purify
    "edgeCache" -> config.edgeCache
    "screenDisplay" -> config.screenDisplay
    "defaultLive" -> config.defaultLive
    "danmuOpen" -> config.danmuOpen
    "subtitle" -> config.subtitle
    "homeMultiRow" -> config.homeMultiRow
    "searchThumb" -> config.searchThumb
    "fastSearch" -> config.fastSearch
    "historyMerge" -> config.historyMerge
    "logDisk" -> config.logDisk
    "debug" -> config.debug
    else -> entry.valueLabel(config) == "开启"
}

/** 设置项图标映射（按 key/action，覆盖 40+ 项语义）。 */
private fun iconFor(key: String, action: String): ImageVector = when {
    action == "clearCache" -> Icons.Default.DeleteSweep
    action == "clearHistory" || action == "history" || action == "continue" -> Icons.Default.History
    action == "export" -> Icons.Default.Backup
    action == "import" -> Icons.Default.Restore
    action == "favorites" -> Icons.Default.Favorite
    action == "log" -> Icons.Default.Description
    action == "about" -> Icons.Default.Info
    action == "sniff" -> Icons.Default.Radar
    action == "update" -> Icons.Default.SystemUpdate
    key == "apiUrl" || action == "api" || action == "apiHistory" -> Icons.Default.Link
    key == "homeSite" || action == "homeSite" -> Icons.Default.LiveTv
    key == "configRefreshMode" -> Icons.Default.Refresh
    key == "configRefreshHours" -> Icons.Default.Timer
    key == "player" -> Icons.Default.PlayCircle
    key == "scale" -> Icons.Default.AspectRatio
    key == "ijkCodec" -> Icons.Default.Memory
    key == "renderType" -> Icons.Default.Layers
    key == "speed" -> Icons.Default.Speed
    key == "autoSwitch" -> Icons.Default.SwapHoriz
    key == "purify" -> Icons.Default.Block
    key == "edgeCache" -> Icons.Default.CloudDownload
    key == "screenDisplay" -> Icons.Default.Tv
    key == "introSkip" -> Icons.Default.SkipNext
    key == "outroSkip" -> Icons.Default.SkipPrevious
    key == "liveUrl" || key == "defaultLive" -> Icons.Default.LiveTv
    key == "liveShowFlags" -> Icons.Default.Sensors
    key == "epgUrl" -> Icons.Default.CalendarMonth
    key == "danmuOpen" || key == "danmuApi" -> Icons.Default.Chat
    key == "danmuAlpha" -> Icons.Default.Opacity
    key == "danmuSize" -> Icons.Default.FormatSize
    key == "danmuSpeed" -> Icons.Default.Speed
    key == "subtitle" -> Icons.Default.Subtitles
    key == "homeRec" -> Icons.Default.Home
    key == "homeMultiRow" -> Icons.Default.ViewAgenda
    key == "searchThumb" -> Icons.Default.GridView
    key == "fastSearch" -> Icons.Default.Search
    key == "wallpaper" -> Icons.Default.Wallpaper
    key == "historyNum" -> Icons.Default.History
    key == "historyMerge" -> Icons.Default.CallMerge
    key == "logDisk" -> Icons.Default.Description
    key == "debug" -> Icons.Default.BugReport
    key == "dohUrl" -> Icons.Default.Dns
    else -> Icons.Default.Settings
}

@Composable
private fun TextInputDialog(
    entry: SettingEntry,
    config: AppConfig,
    vm: MainViewModel,
    onDismiss: () -> Unit,
) {
    val singleLine = entry.key != "importData"
    val initial = when (entry.key) {
        "apiUrl" -> config.apiUrl
        "liveUrl" -> config.liveUrl
        "danmuApi" -> config.danmuApi
        "dohUrl" -> config.dohUrl
        "epgUrl" -> config.epgUrl
        else -> ""
    }
    var input by remember(entry.key) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(16.dp),
        containerColor = Color.White,
        title = { Text(entry.label, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                label = { Text(if (singleLine) "输入内容" else "粘贴备份 JSON") },
                singleLine = singleLine,
                maxLines = if (singleLine) 1 else 6,
                shape = RoundedCornerShape(10.dp),
                keyboardOptions = KeyboardOptions.Default,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = {
                SettingsData.saveText(entry.key, input, vm)
                onDismiss()
            }) {
                Text("保存", color = BrandBlue, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = InkSecondary)
            }
        },
    )
}
