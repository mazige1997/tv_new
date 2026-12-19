package com.newtv.ui.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.newtv.data.MediaItem
import com.newtv.ui.component.PosterCard
import com.newtv.ui.component.SectionHeader
import com.newtv.ui.theme.AccentOrange
import com.newtv.ui.theme.BrandBlue
import com.newtv.ui.theme.BrandBlueSoft
import com.newtv.ui.theme.FillGray
import com.newtv.ui.theme.Ink
import com.newtv.ui.theme.InkSecondary
import com.newtv.ui.theme.InkTertiary
import com.newtv.ui.theme.LineGray
import com.newtv.viewmodel.MainViewModel

/**
 * 我的：主流视频 App 个人中心 —— 品牌蓝渐变头图 + 头像昵称 + 跨压渐变的数据卡片 +
 * 观看历史/我的收藏横滑海报 + 远程推送/传输分段卡片。
 */
@Composable
fun ShareScreen(
    vm: MainViewModel,
    onOpenMedia: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
    onGoSettings: () -> Unit = {},
) {
    LaunchedEffect(Unit) {
        vm.loadHistory()
        vm.loadFavorites()
        vm.loadShareInfo()
    }
    val history by vm.history.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val address by vm.transferAddress.collectAsStateWithLifecycle()
    val prefix by vm.pushPrefix.collectAsStateWithLifecycle()
    val running by vm.transferRunning.collectAsStateWithLifecycle()
    val files by vm.transferFiles.collectAsStateWithLifecycle()
    var section by remember { mutableStateOf("push") }

    Column(modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        // 顶部品牌蓝渐变头图 + 头像/昵称 + 右上角设置入口
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .background(Brush.linearGradient(listOf(Color(0xFF1554D6), Color(0xFF4C8DFF)))),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 30.dp, y = (-30).dp)
                    .size(150.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.08f)),
            )
            IconButton(
                onClick = onGoSettings,
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).size(40.dp),
            ) {
                Icon(Icons.Default.Settings, contentDescription = "设置", tint = Color.White, modifier = Modifier.size(22.dp))
            }
            Row(
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 16.dp, bottom = 26.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.Person, contentDescription = null, tint = Color.White, modifier = Modifier.size(34.dp))
                }
                Column(modifier = Modifier.padding(start = 14.dp)) {
                    Text("影视爱好者", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = "NewTV · 畅享海量影视",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 3.dp),
                    )
                }
            }
        }

        // 跨压头图的数据卡片
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).offset(y = (-22).dp),
            shape = RoundedCornerShape(12.dp),
            color = Color.White,
            border = BorderStroke(1.dp, LineGray),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatItem("${history.size}", "观看历史", Modifier.weight(1f))
                Box(Modifier.width(1.dp).height(26.dp).background(LineGray))
                StatItem("${favorites.size}", "我的收藏", Modifier.weight(1f))
                Box(Modifier.width(1.dp).height(26.dp).background(LineGray))
                StatItem("${files.size}", "传输文件", Modifier.weight(1f))
            }
        }

        Column(modifier = Modifier.padding(horizontal = 16.dp).offset(y = (-22).dp).padding(bottom = 28.dp)) {
            // 观看历史
            SectionHeader(
                title = "观看历史",
                actionText = if (history.isNotEmpty()) "清空" else null,
                actionIcon = if (history.isNotEmpty()) Icons.Default.Delete else null,
                onAction = if (history.isNotEmpty()) ({ vm.clearHistory() }) else null,
            )
            if (history.isEmpty()) {
                EmptyHint(Icons.Default.History, "暂无观看记录，去首页挑一部好片吧")
            } else {
                MediaRail(history.take(20), onOpenMedia)
            }

            // 我的收藏
            SectionHeader(title = "我的收藏")
            if (favorites.isEmpty()) {
                EmptyHint(Icons.Default.FavoriteBorder, "暂无收藏，在详情页点击收藏即可保存")
            } else {
                MediaRail(favorites.take(20), onOpenMedia)
            }

            // 远程推送 / 传输
            SectionHeader(title = "远程推送 / 传输")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(FillGray)
                    .padding(3.dp),
            ) {
                SegmentTab("推送", section == "push", { section = "push" }, Modifier.weight(1f))
                SegmentTab("传输", section == "transfer", { section = "transfer" }, Modifier.weight(1f))
            }
            Surface(
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                shape = RoundedCornerShape(12.dp),
                color = Color.White,
                border = BorderStroke(1.dp, LineGray),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    if (section == "push") {
                        InfoRow(
                            icon = Icons.Default.CloudUpload,
                            title = "推送地址前缀",
                            value = prefix.ifBlank { "未获取到地址" },
                            active = running,
                            activeText = "服务运行中",
                            inactiveText = "本地服务未启动，推送功能不可用",
                        )
                        Text(
                            text = "在电脑或手机浏览器打开该地址并拼接视频链接，即可推送到本机播放",
                            color = InkTertiary,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            modifier = Modifier.padding(top = 10.dp),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Button(
                                onClick = { vm.showPushQr() },
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier.weight(1f).height(40.dp),
                            ) {
                                Icon(Icons.Default.QrCode, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("扫码推送", fontSize = 14.sp)
                            }
                            FilledTonalButton(
                                onClick = { vm.copyPrefix() },
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = BrandBlueSoft,
                                    contentColor = BrandBlue,
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier.weight(1f).height(40.dp),
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("复制前缀", fontSize = 14.sp)
                            }
                        }
                    } else {
                        InfoRow(
                            icon = Icons.Default.Devices,
                            title = "传输访问地址",
                            value = address.ifBlank { "服务未启动" },
                            active = running,
                            activeText = "服务运行中",
                            inactiveText = "本地服务未启动，传输功能不可用",
                        )
                        Text(
                            text = "用手机或电脑浏览器访问该地址，即可上传文件到本机",
                            color = InkTertiary,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            modifier = Modifier.padding(top = 10.dp),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Button(
                                onClick = { vm.showTransferQr() },
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier.weight(1f).height(40.dp),
                            ) {
                                Icon(Icons.Default.QrCode, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("扫码传输", fontSize = 14.sp)
                            }
                            FilledTonalButton(
                                onClick = { vm.copyAddress() },
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = BrandBlueSoft,
                                    contentColor = BrandBlue,
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier.weight(1f).height(40.dp),
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("复制地址", fontSize = 14.sp)
                            }
                            Surface(
                                onClick = { vm.loadShareInfo() },
                                shape = RoundedCornerShape(8.dp),
                                color = FillGray,
                                modifier = Modifier.size(40.dp),
                            ) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Refresh, contentDescription = "刷新地址", tint = InkSecondary, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("已上传文件", color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "${files.size}",
                                color = InkSecondary,
                                fontSize = 11.sp,
                                modifier = Modifier
                                    .background(FillGray, RoundedCornerShape(50))
                                    .padding(horizontal = 6.dp, vertical = 1.dp),
                            )
                        }
                        if (files.isEmpty()) {
                            Box(Modifier.padding(top = 8.dp)) {
                                EmptyHint(Icons.Default.InsertDriveFile, "暂无文件，浏览器打开上面的地址即可上传")
                            }
                        } else {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                files.forEach { f ->
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color(0xFFF7F8FA),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 2.dp, top = 7.dp, bottom = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(32.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(BrandBlueSoft),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(Icons.Default.InsertDriveFile, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(17.dp))
                                            }
                                            Spacer(Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = f.name,
                                                    color = Ink,
                                                    fontSize = 13.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = formatFileSize(f.size),
                                                    color = InkTertiary,
                                                    fontSize = 11.sp,
                                                    modifier = Modifier.padding(top = 1.dp),
                                                )
                                            }
                                            IconButton(onClick = { vm.deleteTransferFile(f.name) }, modifier = Modifier.size(34.dp)) {
                                                Icon(Icons.Default.Delete, contentDescription = "删除文件", tint = InkTertiary, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatItem(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = Ink, fontSize = 21.sp, fontWeight = FontWeight.Bold)
        Text(label, color = InkTertiary, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun EmptyHint(icon: ImageVector, text: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFFF7F8FA),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = InkTertiary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(text, color = InkTertiary, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun MediaRail(items: List<MediaItem>, onClick: (MediaItem) -> Unit) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(
            count = items.size,
            key = { i -> "${items[i].siteKey}_${items[i].id}_$i" },
        ) { i ->
            val item = items[i]
            PosterCard(
                name = item.title,
                pic = item.poster,
                remarks = item.remarks,
                onClick = { onClick(item) },
                modifier = Modifier.width(96.dp),
            )
        }
    }
}

@Composable
private fun SegmentTab(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(34.dp),
        shape = RoundedCornerShape(8.dp),
        color = if (selected) Color.White else Color.Transparent,
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = label,
                color = if (selected) Ink else InkSecondary,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            )
        }
    }
}

/** 服务信息行：彩色图标 + 标题 + 地址 + 运行状态点。 */
@Composable
private fun InfoRow(
    icon: ImageVector,
    title: String,
    value: String,
    active: Boolean,
    activeText: String,
    inactiveText: String,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(BrandBlueSoft),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = InkTertiary, fontSize = 12.sp)
            Text(
                text = value,
                color = Ink,
                fontSize = 14.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
            Row(modifier = Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (active) Color(0xFF22C55E) else AccentOrange),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = if (active) activeText else inactiveText,
                    color = if (active) Color(0xFF16A34A) else AccentOrange,
                    fontSize = 11.sp,
                )
            }
        }
    }
}

private fun formatFileSize(size: Long): String =
    if (size >= 1024L * 1024L) "%.1f MB".format(size / 1048576.0)
    else "${(size / 1024L).coerceAtLeast(1)} KB"
