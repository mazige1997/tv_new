package com.newtv.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.newtv.data.LoadState
import com.newtv.ui.component.EmptyState
import com.newtv.ui.component.LoadingView
import com.newtv.ui.component.PosterImage
import com.newtv.ui.component.TagChip
import com.newtv.ui.theme.AccentOrange
import com.newtv.ui.theme.AccentOrangeSoft
import com.newtv.ui.theme.BrandBlue
import com.newtv.ui.theme.BrandBlueSoft
import com.newtv.ui.theme.FillGray
import com.newtv.ui.theme.Ink
import com.newtv.ui.theme.InkSecondary
import com.newtv.ui.theme.InkTertiary
import com.newtv.viewmodel.MainViewModel

/**
 * 手机详情页：对标主流视频 App —— 顶部 16:9 通栏播放区（原生小窗精确铺满同尺寸区域）+
 * 标题/角标/演职员/可展开简介 + 播放主按钮与收藏/换源/复制 + 线路胶囊 + 5 列可倒序选集网格。
 */
@Composable
fun DetailScreen(
    vm: MainViewModel,
    itemId: String,
    onBack: () -> Unit,
    siteKey: String = "",
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    LaunchedEffect(itemId, siteKey) {
        vm.clearPlayMessage()
        vm.loadDetail(itemId, siteKey.ifBlank { null })
    }
    DisposableEffect(Unit) { onDispose { vm.hideMini() } }

    val state by vm.detail.collectAsStateWithLifecycle()
    val playMessage by vm.playMessage.collectAsStateWithLifecycle()
    val lineIndex by vm.lineIndex.collectAsStateWithLifecycle()
    val reversed by vm.reversed.collectAsStateWithLifecycle()
    val favorite by vm.favorite.collectAsStateWithLifecycle()
    val sourceOpen by vm.sourceOpen.collectAsStateWithLifecycle()
    val candidates by vm.sourceCandidates.collectAsStateWithLifecycle()
    val searching by vm.sourceSearching.collectAsStateWithLifecycle()
    var descOpen by remember { mutableStateOf(false) }
    var currentEpIndex by remember { mutableStateOf(0) }

    when (val s = state) {
        is LoadState.Loading, is LoadState.NeedConfig -> LoadingView(
            text = "正在加载详情…",
            modifier = modifier.fillMaxSize().background(Color.White),
        )
        is LoadState.Error -> EmptyState(
            icon = Icons.Default.ErrorOutline,
            title = s.message,
            subtitle = "请返回重试，或检查配置与网络",
            actionText = "返回",
            onAction = onBack,
            modifier = modifier.fillMaxSize().background(Color.White),
        )
        is LoadState.Success -> {
            val detail = s.data
            val line = detail.lines.getOrNull(lineIndex) ?: detail.lines.firstOrNull()
            val episodes = if (line == null) emptyList()
                else if (reversed) line.episodes.reversed()
                else line.episodes

            // 换剧/换线时重置展开态与当前集高亮
            LaunchedEffect(detail.vod.id, lineIndex) {
                currentEpIndex = 0
                descOpen = false
            }

            Column(modifier = modifier.fillMaxSize().background(Color.White)) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    // 1. 顶部 16:9 播放区（与小窗/全屏播放器同尺寸对齐）
                    item(key = "stage") {
                        PlayerStage(pic = detail.vod.pic, name = detail.vod.name, onBack = onBack)
                    }

                    // 2. 信息区：标题 / 角标元信息 / 演职员 / 可展开简介 / 操作按钮
                    item(key = "info") {
                        Column(modifier = Modifier.padding(horizontal = 16.dp).padding(top = 14.dp)) {
                            Text(
                                text = detail.vod.name,
                                color = Ink,
                                fontSize = 20.sp,
                                lineHeight = 27.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (detail.vod.remarks.isNotBlank()) {
                                    Text(
                                        text = detail.vod.remarks,
                                        color = BrandBlue,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier
                                            .background(BrandBlueSoft, RoundedCornerShape(4.dp))
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                }
                                val meta = listOf(detail.vod.year, detail.vod.area, detail.vod.category)
                                    .filter { it.isNotBlank() }
                                    .joinToString(" · ")
                                if (meta.isNotBlank()) {
                                    Text(
                                        text = meta,
                                        color = InkSecondary,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                            val cast = buildList {
                                if (detail.vod.director.isNotBlank()) add("导演：${detail.vod.director}")
                                if (detail.vod.actor.isNotBlank()) add("主演：${detail.vod.actor}")
                            }.joinToString("  ")
                            if (cast.isNotBlank()) {
                                Text(
                                    text = cast,
                                    color = InkTertiary,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 6.dp),
                                )
                            }
                            val desc = detail.vod.desc.ifBlank {
                                detail.vod.remarks.ifBlank { "暂无简介" }
                            }
                            Text(
                                text = desc,
                                color = InkSecondary,
                                fontSize = 13.sp,
                                lineHeight = 20.sp,
                                maxLines = if (descOpen) Int.MAX_VALUE else 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 10.dp),
                            )
                            if (desc.length > 56) {
                                Row(
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { descOpen = !descOpen }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = if (descOpen) "收起" else "展开全部",
                                        color = BrandBlue,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Icon(
                                        if (descOpen) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                        contentDescription = null,
                                        tint = BrandBlue,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }

                            // 主操作：播放（当前选中集）+ 收藏 / 换源 / 复制
                            val epCount = line?.episodes?.size ?: 0
                            val safeIndex = if (epCount == 0) 0 else currentEpIndex.coerceIn(0, epCount - 1)
                            val playLabel = when {
                                epCount == 0 -> "播放"
                                epCount == 1 -> "播放正片"
                                else -> "播放 ${line?.episodes?.getOrNull(safeIndex)?.name ?: "第一集"}"
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Button(
                                    onClick = {
                                        if (epCount > 0) {
                                            currentEpIndex = safeIndex
                                            vm.playEpisode(safeIndex)
                                        } else {
                                            vm.playEpisode(0)
                                        }
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                    modifier = Modifier.weight(1f).height(44.dp),
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = playLabel,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(Modifier.width(6.dp))
                                DetailAction(
                                    icon = if (favorite) Icons.Default.Star else Icons.Default.StarBorder,
                                    label = if (favorite) "已收藏" else "收藏",
                                    active = favorite,
                                    activeColor = AccentOrange,
                                    activeBg = AccentOrangeSoft,
                                    onClick = { vm.toggleFavorite() },
                                )
                                DetailAction(
                                    icon = Icons.Default.SwapHoriz,
                                    label = "换源",
                                    active = false,
                                    onClick = { vm.openSources() },
                                )
                                DetailAction(
                                    icon = Icons.Default.ContentCopy,
                                    label = "复制",
                                    active = false,
                                    onClick = {
                                        val url = line?.episodes?.getOrNull(safeIndex)?.url
                                            ?: line?.episodes?.firstOrNull()?.url
                                        if (url.isNullOrBlank()) vm.showToast("暂无可复制的播放地址")
                                        else vm.copyText(url)
                                    },
                                )
                            }
                            playMessage?.let { msg ->
                                Row(
                                    modifier = Modifier.padding(top = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Default.Info, contentDescription = null, tint = AccentOrange, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(msg, color = AccentOrange, fontSize = 12.sp)
                                }
                            }
                        }
                    }

                    // 3. 播放线路（多线路时显示）
                    if (detail.lines.size > 1) {
                        item(key = "lines") {
                            Column(modifier = Modifier.padding(horizontal = 16.dp).padding(top = 18.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("播放线路", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.width(8.dp))
                                    Text("共 ${detail.lines.size} 条", color = InkTertiary, fontSize = 12.sp)
                                }
                                LineChips(
                                    lines = detail.lines.map { it.flag },
                                    selectedIndex = lineIndex,
                                    onSelect = { i ->
                                        if (i != lineIndex) {
                                            currentEpIndex = 0
                                            vm.selectLine(i)
                                        }
                                    },
                                    modifier = Modifier.padding(top = 8.dp),
                                )
                            }
                        }
                    }

                    // 4. 选集：头部（倒序切换）+ 每 50 集分组 + 每行 5 个方形按钮
                    if (line != null && episodes.isNotEmpty()) {
                        item(key = "ep_header") {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("选集", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.width(8.dp))
                                Text("共 ${line.episodes.size} 集", color = InkTertiary, fontSize = 12.sp)
                                Spacer(Modifier.weight(1f))
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .clickable { vm.toggleReverse() }
                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Default.SwapVert, contentDescription = null, tint = InkSecondary, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(2.dp))
                                    Text(
                                        text = if (reversed) "倒序" else "正序",
                                        color = InkSecondary,
                                        fontSize = 12.sp,
                                    )
                                }
                            }
                        }
                        val indexed = episodes.withIndex().toList()
                        indexed.chunked(50).forEachIndexed { groupIdx, group ->
                            if (line.episodes.size > 50) {
                                item(key = "ep_group_$groupIdx") {
                                    Text(
                                        text = "${group.first().value.name} - ${group.last().value.name}",
                                        color = InkTertiary,
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 2.dp),
                                    )
                                }
                            }
                            group.chunked(5).forEachIndexed { rowIdx, row ->
                                item(key = "ep_row_${groupIdx}_$rowIdx") {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        row.forEach { iv ->
                                            val displayIndex = iv.index
                                            val ep = iv.value
                                            val originIndex = if (reversed) line.episodes.lastIndex - displayIndex else displayIndex
                                            val isCurrent = originIndex == currentEpIndex
                                            Surface(
                                                onClick = {
                                                    currentEpIndex = originIndex
                                                    vm.playEpisode(originIndex)
                                                },
                                                shape = RoundedCornerShape(8.dp),
                                                color = if (isCurrent) BrandBlue else FillGray,
                                                modifier = Modifier.weight(1f).height(42.dp),
                                            ) {
                                                Box(
                                                    modifier = Modifier.fillMaxSize().padding(horizontal = 2.dp),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Text(
                                                        text = ep.name,
                                                        color = if (isCurrent) Color.White else Ink,
                                                        fontSize = 13.sp,
                                                        fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                        }
                                        repeat(5 - row.size) {
                                            Spacer(Modifier.weight(1f))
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

    // 换源弹窗：加载态 / 空态 / 候选片源列表
    if (sourceOpen) {
        AlertDialog(
            onDismissRequest = { vm.closeSources() },
            shape = RoundedCornerShape(16.dp),
            containerColor = Color.White,
            title = {
                Column {
                    Text("换源", color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "选择其他站点观看同一部影片",
                        color = InkTertiary,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            },
            text = {
                Box(Modifier.heightIn(max = 360.dp)) {
                    when {
                        searching -> LoadingView(
                            text = "正在搜索其他站点…",
                            modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        )
                        candidates.isEmpty() -> Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(Icons.Default.Search, contentDescription = null, tint = InkTertiary, modifier = Modifier.size(30.dp))
                            Text(
                                text = "未找到其他片源",
                                color = InkTertiary,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                        else -> Column(Modifier.verticalScroll(rememberScrollState())) {
                            candidates.take(20).forEach { c ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { vm.applySource(c) }
                                        .padding(horizontal = 4.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(38.dp)
                                            .height(54.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(FillGray),
                                    ) {
                                        PosterImage(c.poster, c.title, Modifier.fillMaxSize())
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = c.title,
                                            color = Ink,
                                            fontSize = 14.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = c.siteName.ifBlank { c.siteKey },
                                            color = InkTertiary,
                                            fontSize = 11.sp,
                                            modifier = Modifier.padding(top = 2.dp),
                                        )
                                    }
                                    Text("切换", color = BrandBlue, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.closeSources() }) {
                    Text("关闭", color = InkSecondary)
                }
            },
        )
    }
}

/** 顶部 16:9 播放区：海报底图 + 深色渐变 + 左上返回；小窗播放器会精确覆盖该区域。 */
@Composable
private fun PlayerStage(pic: String, name: String, onBack: () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black)) {
        if (pic.isNotBlank()) {
            PosterImage(pic, name, Modifier.fillMaxSize())
        }
        Box(
            modifier = Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(Color.Black.copy(alpha = 0.28f), Color.Black.copy(alpha = 0.72f)),
                ),
            ),
        )
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
                .size(36.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.Black.copy(alpha = 0.35f)),
        ) {
            Icon(Icons.Default.ArrowBack, contentDescription = "返回", tint = Color.White, modifier = Modifier.size(20.dp))
        }
    }
}

/** 底部操作：圆形图标 + 10sp 标签（主流详情页次操作样式）。 */
@Composable
private fun DetailAction(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    activeColor: Color = AccentOrange,
    activeBg: Color = AccentOrangeSoft,
) {
    Column(
        modifier = Modifier
            .width(42.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(50))
                .background(if (active) activeBg else FillGray),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) activeColor else InkSecondary,
                modifier = Modifier.size(18.dp),
            )
        }
        Text(
            text = label,
            color = if (active) activeColor else InkSecondary,
            fontSize = 10.sp,
            lineHeight = 13.sp,
            maxLines = 1,
            modifier = Modifier.padding(top = 3.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LineChips(
    lines: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        lines.forEachIndexed { i, flag ->
            TagChip(
                text = flag,
                selected = i == selectedIndex,
                onClick = { onSelect(i) },
            )
        }
    }
}
