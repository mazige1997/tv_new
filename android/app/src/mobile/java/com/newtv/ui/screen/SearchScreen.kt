package com.newtv.ui.screen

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Whatshot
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.newtv.data.LoadState
import com.newtv.data.Vod
import com.newtv.ui.component.EmptyState
import com.newtv.ui.component.LoadingView
import com.newtv.ui.component.PosterImage
import com.newtv.ui.component.TagChip
import com.newtv.ui.component.vodGridItems
import com.newtv.ui.theme.AccentOrange
import com.newtv.ui.theme.AccentOrangeSoft
import com.newtv.ui.theme.BrandBlue
import com.newtv.ui.theme.FillGray
import com.newtv.ui.theme.Ink
import com.newtv.ui.theme.InkSecondary
import com.newtv.ui.theme.InkTertiary
import com.newtv.viewmodel.MainViewModel
import kotlinx.coroutines.delay

/**
 * 手机搜索页：主流搜索体验 —— 圆角搜索框（带清空/IME 搜索）+ 搜索源切换 +
 * 热搜榜（前三名高亮）+ 历史胶囊 + 防抖即时搜索 + 网格/列表两种结果展示。
 */
@Composable
fun SearchScreen(
    vm: MainViewModel,
    onBack: () -> Unit,
    onMediaClick: (Vod) -> Unit,
    modifier: Modifier = Modifier,
) {
    val query by vm.searchQuery.collectAsStateWithLifecycle()
    val result by vm.searchResult.collectAsStateWithLifecycle()
    val words by vm.searchWords.collectAsStateWithLifecycle()
    val searchSource by vm.searchSource.collectAsStateWithLifecycle()
    val sites by vm.sites.collectAsStateWithLifecycle()
    val config by vm.config.collectAsStateWithLifecycle()
    val hotWords by vm.hotWords.collectAsStateWithLifecycle()
    var sourceOpen by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current

    // 已针对「搜索源 + 关键词」自动发起过搜索的标记：从详情返回时不重复触发 Loading，
    // 点热搜/历史或按 IME 搜索后，防抖也不再重复请求一次。
    var lastAutoKey by remember {
        mutableStateOf(
            if (query.isNotBlank() && result !is LoadState.NeedConfig && result !is LoadState.Loading) {
                "${searchSource ?: "default"}|${query.trim()}"
            } else "",
        )
    }

    // 防抖：停输 350ms 后即时搜索（不写入历史，仅回车/点选才记录）。
    LaunchedEffect(query, searchSource) {
        val kw = query.trim()
        if (kw.isBlank()) {
            lastAutoKey = ""
            return@LaunchedEffect
        }
        val key = "${searchSource ?: "default"}|$kw"
        if (key == lastAutoKey) return@LaunchedEffect
        delay(350)
        if (key == lastAutoKey) return@LaunchedEffect
        lastAutoKey = key
        vm.search(kw, recordHistory = false)
    }

    // 点热搜/历史或按键盘搜索：立即搜索并写入历史。
    val submit: (String) -> Unit = { word ->
        val kw = word.trim()
        if (kw.isNotBlank()) {
            if (query != word) vm.setSearchQuery(word)
            lastAutoKey = "${searchSource ?: "default"}|$kw"
            focusManager.clearFocus()
            vm.search(kw, recordHistory = true)
        }
    }
    val sourceLabel = when (searchSource) {
        null -> if (config.fastSearch) "全部站点" else "当前站点"
        "__all__" -> "全部站点"
        else -> sites.firstOrNull { it.key == searchSource }?.name ?: "当前站点"
    }

    Column(modifier = modifier.fillMaxSize().background(Color.White)) {
        // 顶部：返回 + 胶囊搜索框 + 远程搜索
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 6.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Default.ArrowBack, contentDescription = "返回", tint = Ink, modifier = Modifier.size(22.dp))
            }
            Surface(
                modifier = Modifier.weight(1f).height(40.dp),
                shape = RoundedCornerShape(50),
                color = FillGray,
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(start = 12.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.Search, contentDescription = null, tint = InkTertiary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        BasicTextField(
                            value = query,
                            onValueChange = { vm.setSearchQuery(it) },
                            singleLine = true,
                            textStyle = TextStyle(color = Ink, fontSize = 15.sp, lineHeight = 20.sp),
                            cursorBrush = SolidColor(BrandBlue),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { submit(query) }),
                            modifier = Modifier.fillMaxWidth(),
                            decorationBox = { inner ->
                                if (query.isEmpty()) {
                                    Text("搜索片名、演员、导演", color = InkTertiary, fontSize = 14.sp)
                                }
                                inner()
                            },
                        )
                    }
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { vm.setSearchQuery("") }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "清空", tint = InkTertiary, modifier = Modifier.size(17.dp))
                        }
                    }
                }
            }
            IconButton(onClick = { vm.showRemoteSearchQr() }, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Default.QrCode, contentDescription = "远程搜索", tint = InkSecondary, modifier = Modifier.size(22.dp))
            }
        }

        // 搜索源选择 + 清空历史（与页面 16dp 左右边距对齐）
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable { sourceOpen = !sourceOpen }
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Tune, contentDescription = null, tint = InkSecondary, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("搜索源：$sourceLabel", fontSize = 12.sp, color = InkSecondary)
                Icon(
                    if (sourceOpen) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = InkTertiary,
                    modifier = Modifier.size(16.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            if (words.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { vm.clearSearchWords() }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, tint = InkTertiary, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("清空历史", fontSize = 12.sp, color = InkSecondary)
                }
            }
        }
        if (sourceOpen) {
            SourceChips(
                searchSource = searchSource,
                fastSearch = config.fastSearch,
                sites = sites.filter { it.searchable }.map { it.key to it.name },
                onSelect = { key ->
                    vm.selectSearchSource(key)
                    sourceOpen = false
                    val kw = query.trim()
                    if (kw.isNotBlank()) {
                        lastAutoKey = "${key ?: "default"}|$kw"
                        focusManager.clearFocus()
                        vm.search(kw, recordHistory = false)
                    }
                },
            )
        }

        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            when {
                query.isBlank() -> DiscoveryList(
                    hotWords = hotWords,
                    words = words,
                    onPick = submit,
                )
                else -> when (val state = result) {
                    is LoadState.Loading -> LoadingView(
                        text = "正在搜索「${query.trim()}」…",
                        modifier = Modifier.fillMaxSize(),
                    )
                    is LoadState.NeedConfig -> LoadingView(
                        text = "正在搜索「${query.trim()}」…",
                        modifier = Modifier.fillMaxSize(),
                    )
                    is LoadState.Error -> EmptyState(
                        icon = Icons.Default.Search,
                        title = "没有找到「${query.trim()}」相关结果",
                        subtitle = "换个关键词，或切换搜索源再试试",
                        actionText = "重试",
                        onAction = { vm.search(query, recordHistory = false) },
                        modifier = Modifier.fillMaxSize(),
                    )
                    is LoadState.Success -> SearchResultBody(
                        results = state.data,
                        thumb = config.searchThumb,
                        onMediaClick = onMediaClick,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SourceChips(
    searchSource: String?,
    fastSearch: Boolean,
    sites: List<Pair<String, String>>,
    onSelect: (String?) -> Unit,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TagChip(
            text = if (fastSearch) "默认 · 全部站点" else "默认 · 当前站点",
            selected = searchSource == null,
            onClick = { onSelect(null) },
        )
        TagChip(
            text = "全部站点",
            selected = searchSource == "__all__",
            onClick = { onSelect("__all__") },
        )
        sites.forEach { (key, name) ->
            TagChip(text = name, selected = searchSource == key, onClick = { onSelect(key) })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DiscoveryList(
    hotWords: List<String>,
    words: List<String>,
    onPick: (String) -> Unit,
) {
    val hot = hotWords.take(8)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
    ) {
        item(key = "hot_header") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Whatshot, contentDescription = null, tint = AccentOrange, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(6.dp))
                Text("热搜榜", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
                Spacer(Modifier.width(8.dp))
                Text("实时影视热点", fontSize = 12.sp, color = InkTertiary)
            }
        }
        hot.chunked(2).forEachIndexed { rowIdx, row ->
            item(key = "hot_row_$rowIdx") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    row.forEachIndexed { colIdx, word ->
                        val rank = rowIdx * 2 + colIdx + 1
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onPick(word) }
                                .padding(vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "$rank",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = when (rank) {
                                    1 -> Color(0xFFFF4D4F)
                                    2 -> Color(0xFFFF7A00)
                                    3 -> Color(0xFFFFB020)
                                    else -> InkTertiary
                                },
                                modifier = Modifier.width(22.dp),
                            )
                            Text(
                                text = word,
                                fontSize = 14.sp,
                                color = Ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (rank <= 3) {
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "热",
                                    fontSize = 9.sp,
                                    color = AccentOrange,
                                    modifier = Modifier
                                        .background(AccentOrangeSoft, RoundedCornerShape(3.dp))
                                        .padding(horizontal = 3.dp, vertical = 1.dp),
                                )
                            }
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        if (words.isNotEmpty()) {
            item(key = "history_header") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("搜索历史", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
                }
            }
            item(key = "history_chips") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    words.take(12).forEach { word ->
                        TagChip(text = word, selected = false, onClick = { onPick(word) })
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchResultBody(
    results: List<Vod>,
    thumb: Boolean,
    onMediaClick: (Vod) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("搜索结果", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.width(8.dp))
            Text("共 ${results.size} 部", fontSize = 12.sp, color = InkTertiary)
        }
        if (thumb) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 100.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                vodGridItems(results, onMediaClick)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(
                    count = results.size,
                    key = { i -> "${results[i].id}_${results[i].name}_$i" },
                ) { i ->
                    SearchResultRow(results[i], onClick = { onMediaClick(results[i]) })
                }
            }
        }
    }
}

/** 文字列表模式单条结果：小海报 + 标题 + 元信息。 */
@Composable
private fun SearchResultRow(vod: Vod, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFFF7F8FA),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(54.dp)
                    .height(78.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(FillGray),
            ) {
                PosterImage(vod.pic, vod.name, Modifier.fillMaxSize())
            }
            Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(
                    text = vod.name,
                    color = Ink,
                    fontSize = 15.sp,
                    lineHeight = 21.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = listOf(vod.year, vod.area, vod.category, vod.actor)
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        color = InkSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                if (vod.remarks.isNotBlank()) {
                    Text(
                        text = vod.remarks,
                        color = BrandBlue,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 3.dp),
                    )
                }
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = InkTertiary, modifier = Modifier.size(20.dp))
        }
    }
}
