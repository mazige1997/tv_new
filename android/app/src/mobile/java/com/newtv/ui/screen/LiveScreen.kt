package com.newtv.ui.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.newtv.data.LiveChannel
import com.newtv.ui.component.EmptyState
import com.newtv.ui.component.LoadingView
import com.newtv.ui.component.TagChip
import com.newtv.ui.theme.AccentRed
import com.newtv.ui.theme.BrandBlue
import com.newtv.ui.theme.BrandBlueSoft
import com.newtv.ui.theme.Ink
import com.newtv.ui.theme.InkSecondary
import com.newtv.ui.theme.InkTertiary
import com.newtv.ui.theme.LineGray
import com.newtv.viewmodel.MainViewModel

private val LivePalettes = listOf(
    Color(0xFF1E3A8A) to Color(0xFF2563EB),
    Color(0xFF0F766E) to Color(0xFF0D9488),
    Color(0xFF4338CA) to Color(0xFF6366F1),
    Color(0xFF9A3412) to Color(0xFFEA580C),
    Color(0xFF334155) to Color(0xFF64748B),
)

/**
 * 手机直播页：主流直播体验 —— 顶部标题+刷新、分组胶囊（锁定分组带锁图标）、
 * 节目单卡片（当前节目高亮）、2 列彩色频道卡片，点击起播（密码分组先解锁）。
 */
@Composable
fun LiveScreen(vm: MainViewModel, modifier: Modifier = Modifier) {
    val channels by vm.liveChannels.collectAsStateWithLifecycle()
    val groups by vm.liveGroups.collectAsStateWithLifecycle()
    val loading by vm.liveLoading.collectAsStateWithLifecycle()
    val message by vm.liveMessage.collectAsStateWithLifecycle()
    val epgList by vm.epgList.collectAsStateWithLifecycle()
    val epgChannel by vm.epgChannel.collectAsStateWithLifecycle()
    val unlocked by vm.unlocked.collectAsStateWithLifecycle()
    val pendingGroup by vm.pendingGroup.collectAsStateWithLifecycle()
    val passwordDraft by vm.passwordDraft.collectAsStateWithLifecycle()
    val passwordError by vm.passwordError.collectAsStateWithLifecycle()
    var selectedGroup by remember { mutableStateOf("全部") }

    LaunchedEffect(Unit) { vm.loadLive() }
    // 进直播页先展示频道列表（主流 App 惯例），用户点频道才起播；不再进页面自动跳全屏播放器
    DisposableEffect(Unit) { onDispose { vm.onLiveDisposed() } }
    LaunchedEffect(groups) {
        if (selectedGroup != "全部" && groups.isNotEmpty() && groups.none { it == selectedGroup }) {
            selectedGroup = "全部"
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // 标题区
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("直播", color = Ink, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = when {
                        loading -> "正在加载直播源…"
                        channels.isNotEmpty() -> "共 ${channels.size} 个频道 · 点击频道播放"
                        else -> "央视 · 卫视 · 地方台"
                    },
                    color = InkTertiary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            IconButton(onClick = { vm.loadLive() }, enabled = !loading, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Default.Refresh, contentDescription = "刷新频道", tint = InkSecondary, modifier = Modifier.size(21.dp))
            }
        }

        // 分组胶囊
        if (groups.isNotEmpty()) {
            LazyRow(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(count = groups.size, key = { i -> groups[i] }) { i ->
                    val g = groups[i]
                    val locked = g != "全部" && channels.firstOrNull { it.group == g }?.groupPassword?.isNotBlank() == true
                    val icon = when {
                        !locked -> null
                        unlocked.contains(g) -> Icons.Default.LockOpen
                        else -> Icons.Default.Lock
                    }
                    TagChip(
                        text = g,
                        selected = g == selectedGroup,
                        leadingIcon = icon,
                        onClick = { vm.requireGroup(g) { selectedGroup = g } },
                    )
                }
            }
        }

        // 节目单卡片
        if (epgChannel.isNotBlank() && epgList.isNotEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                shape = RoundedCornerShape(12.dp),
                color = Color.White,
                border = BorderStroke(1.dp, LineGray),
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier.size(6.dp).clip(RoundedCornerShape(50)).background(AccentRed),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text("$epgChannel · 节目单", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text("正在播出", color = AccentRed, fontSize = 11.sp)
                    }
                    epgList.take(4).forEach { p ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = p.start,
                                color = if (p.now) BrandBlue else InkTertiary,
                                fontSize = 12.sp,
                                modifier = Modifier.width(46.dp),
                            )
                            Text(
                                text = p.title,
                                color = if (p.now) Ink else InkSecondary,
                                fontSize = 13.sp,
                                fontWeight = if (p.now) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (p.now) {
                                Text(
                                    text = "直播中",
                                    color = BrandBlue,
                                    fontSize = 10.sp,
                                    modifier = Modifier
                                        .background(BrandBlueSoft, RoundedCornerShape(4.dp))
                                        .padding(horizontal = 5.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        when {
            loading -> LoadingView("正在加载频道…", Modifier.fillMaxSize())
            channels.isEmpty() -> EmptyState(
                icon = Icons.Default.LiveTv,
                title = "暂无直播频道",
                subtitle = message ?: "请检查直播源，或在设置里更换直播源",
                actionText = "重新加载",
                onAction = { vm.loadLive() },
                modifier = Modifier.fillMaxSize(),
            )
            else -> {
                val visible = if (selectedGroup == "全部") channels else channels.filter { it.group == selectedGroup }
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 150.dp),
                    modifier = Modifier.fillMaxWidth().weight(1f).padding(top = 4.dp),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    itemsIndexed(visible, key = { i, ch -> "${ch.group}/${ch.name}/$i" }) { _, ch ->
                        LiveChannelCard(
                            channel = ch,
                            onClick = {
                                vm.loadEpg(ch.name)
                                vm.playLive(ch.name, ch.group)
                            },
                        )
                    }
                }
            }
        }
    }

    // 分组密码输入弹窗（对齐重构前 LivePage.tsx password dialog）
    pendingGroup?.let { group ->
        AlertDialog(
            onDismissRequest = { vm.cancelPassword() },
            shape = RoundedCornerShape(16.dp),
            containerColor = Color.White,
            title = { Text("分组「$group」需要密码", color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Column {
                    Text("输入密码后解锁该分组并继续", color = InkSecondary, fontSize = 13.sp)
                    OutlinedTextField(
                        value = passwordDraft,
                        onValueChange = { vm.setPasswordDraft(it) },
                        label = { Text("密码") },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    )
                    if (passwordError.isNotBlank()) {
                        Text(
                            text = passwordError,
                            color = AccentRed,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.submitPassword() }) {
                    Text("解锁", color = BrandBlue, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { vm.cancelPassword() }) {
                    Text("取消", color = InkSecondary)
                }
            },
        )
    }
}

/** 频道卡片：彩色渐变台标块 + 直播角标 + 播放圆钮 + 分组信息。 */
@Composable
private fun LiveChannelCard(channel: LiveChannel, onClick: () -> Unit) {
    val palette = LivePalettes[(channel.name.hashCode() and 0x7fffffff) % LivePalettes.size]
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = Color.White,
        border = BorderStroke(1.dp, LineGray),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(Brush.linearGradient(listOf(palette.first, palette.second))),
            ) {
                Icon(
                    Icons.Default.Tv,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.13f),
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 8.dp).size(72.dp),
                )
                Text(
                    text = channel.name,
                    color = Color.White,
                    fontSize = 17.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = 12.dp),
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .background(Color.Black.copy(alpha = 0.32f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(6.dp).clip(RoundedCornerShape(50)).background(Color(0xFFFF5252)))
                    Spacer(Modifier.width(4.dp))
                    Text("直播", color = Color.White, fontSize = 10.sp)
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .size(28.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.32f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = channel.group.ifBlank { "直播" },
                    color = InkSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (channel.groupPassword.isNotBlank()) {
                    Icon(Icons.Default.Lock, contentDescription = "加密分组", tint = InkTertiary, modifier = Modifier.size(13.dp))
                }
            }
        }
    }
}
