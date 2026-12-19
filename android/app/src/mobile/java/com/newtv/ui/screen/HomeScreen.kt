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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.newtv.data.HomeResult
import com.newtv.data.LoadState
import com.newtv.data.MediaItem
import com.newtv.data.Vod
import com.newtv.ui.component.EmptyState
import com.newtv.ui.component.LoadingView
import com.newtv.ui.component.PosterCard
import com.newtv.ui.component.PosterImage
import com.newtv.ui.component.SectionHeader
import com.newtv.ui.component.TagChip
import com.newtv.ui.component.vodGridItems
import com.newtv.ui.theme.BrandBlue
import com.newtv.ui.theme.FillGray
import com.newtv.ui.theme.Ink
import com.newtv.ui.theme.InkSecondary
import com.newtv.ui.theme.InkTertiary
import com.newtv.viewmodel.MainViewModel
import kotlinx.coroutines.delay

private data class FilterGroup(val key: String, val name: String, val options: List<Pair<String, String>>)

/**
 * 手机首页：对标主流视频 App —— 固定顶部搜索胶囊 + 分类文字 Tab + 轮播 Hero + 3 列海报流。
 * 数据只来自首页站源（设置页 homeSite）；未配置/失败给空态与重试。
 */
@Composable
fun HomeScreen(
    vm: MainViewModel,
    onMediaClick: (Vod) -> Unit,
    onOpenSearch: () -> Unit,
    onGoSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val homeState by vm.home.collectAsStateWithLifecycle()
    val config by vm.config.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val activeCategory by vm.activeCategory.collectAsStateWithLifecycle()
    val categoryVideos by vm.categoryVideos.collectAsStateWithLifecycle()
    val categoryFilters by vm.categoryFilters.collectAsStateWithLifecycle()
    val selectedFilters by vm.selectedFilters.collectAsStateWithLifecycle()
    var filterOpen by remember { mutableStateOf(false) }
    var recOffset by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { vm.loadHistory() }

    when (val state = homeState) {
        is LoadState.Loading -> LoadingView("正在加载首页…", modifier.fillMaxSize())
        is LoadState.NeedConfig -> EmptyState(
            icon = Icons.Default.LiveTv,
            title = "尚未配置订阅",
            subtitle = "请到「设置」输入配置地址并选择首页站源，加载后即可观看。",
            actionText = "去设置",
            onAction = onGoSettings,
            modifier = modifier.fillMaxSize(),
        )
        is LoadState.Error -> EmptyState(
            icon = Icons.Default.ErrorOutline,
            title = state.message,
            subtitle = "请检查网络，或在「设置」中更新配置地址。",
            actionText = "重试",
            onAction = { vm.reloadHome() },
            modifier = modifier.fillMaxSize(),
        )
        is LoadState.Success -> HomeContent(
            home = state.data,
            continueWatching = if (config.homeRec == "history") history else emptyList(),
            onMediaClick = onMediaClick,
            onOpenSearch = onOpenSearch,
            onOpenHistory = { onMediaClick(Vod(it.id, it.title, it.poster, it.remarks, siteKey = it.siteKey)) },
            activeCategory = activeCategory,
            categoryVideos = categoryVideos,
            categoryFilters = categoryFilters,
            selectedFilters = selectedFilters,
            filterOpen = filterOpen,
            onToggleFilter = { filterOpen = !filterOpen },
            onChooseFilter = { g, v -> vm.chooseFilter(g, v) },
            recOffset = recOffset,
            onRotate = { recOffset += 3 },
            onLoadMore = { vm.loadMoreCategory() },
            onSelectCategory = { filterOpen = false; vm.selectCategory(it) },
            modifier = modifier,
        )
    }
}

@Composable
private fun HomeContent(
    home: HomeResult,
    continueWatching: List<MediaItem>,
    onMediaClick: (Vod) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenHistory: (MediaItem) -> Unit,
    activeCategory: String,
    categoryVideos: List<Vod>,
    categoryFilters: String,
    selectedFilters: Map<String, String>,
    filterOpen: Boolean,
    onToggleFilter: () -> Unit,
    onChooseFilter: (String, String) -> Unit,
    recOffset: Int,
    onRotate: () -> Unit,
    onLoadMore: () -> Unit,
    onSelectCategory: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isRecommend = activeCategory.isEmpty()
    val rotated = if (home.videos.isEmpty()) emptyList() else
        (0 until home.videos.size).map { i -> home.videos[(i + recOffset) % home.videos.size] }
    val gridState = rememberLazyGridState()
    LaunchedEffect(activeCategory) { gridState.scrollToItem(0) }

    Column(modifier = modifier.fillMaxSize()) {
        // 固定顶部：搜索胶囊（点击进入搜索页）
        Surface(
            onClick = onOpenSearch,
            shape = RoundedCornerShape(50),
            color = FillGray,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).height(40.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Search, contentDescription = null, tint = InkTertiary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("搜索片名、演员、导演", color = InkTertiary, fontSize = 14.sp)
            }
        }
        // 固定分类文字 Tab（主流样式：选中加粗+底部短指示条）
        // ≤5 个分类时等宽铺满，分类间距与左右边距均匀；超过 5 个时横向滚动。
        val tabs = buildList {
            add("" to "推荐")
            home.categories.forEach { add(it.id to it.name) }
        }
        if (tabs.size <= 5) {
            Row(
                modifier = Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEach { tab ->
                    val id = tab.first
                    CategoryTab(
                        label = tab.second,
                        selected = if (id.isEmpty()) isRecommend else id == activeCategory,
                        onClick = { onSelectCategory(id) },
                        modifier = Modifier.defaultMinSize(minWidth = 48.dp),
                    )
                }
            }
        } else {
            LazyRow(
                modifier = Modifier.fillMaxWidth().height(44.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEachIndexed { index, tab ->
                    val id = tab.first
                    item(key = if (id.isEmpty()) "recommend" else "${id}_$index") {
                        CategoryTab(
                            label = tab.second,
                            selected = if (id.isEmpty()) isRecommend else id == activeCategory,
                            onClick = { onSelectCategory(id) },
                            modifier = Modifier.defaultMinSize(minWidth = 48.dp),
                        )
                    }
                }
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 100.dp),
            state = gridState,
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (isRecommend) {
                if (rotated.isNotEmpty()) {
                    item(key = "hero", span = { GridItemSpan(maxLineSpan) }) {
                        HeroCarousel(rotated, onMediaClick)
                    }
                }
                if (continueWatching.isNotEmpty()) {
                    item(key = "history", span = { GridItemSpan(maxLineSpan) }) {
                        Column {
                            SectionHeader(title = "继续观看")
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(
                                    count = continueWatching.size,
                                    key = { i -> "h_${continueWatching[i].siteKey}_${continueWatching[i].id}_$i" },
                                ) { i ->
                                    val item = continueWatching[i]
                                    PosterCard(
                                        name = item.title,
                                        pic = item.poster,
                                        remarks = item.remarks,
                                        onClick = { onOpenHistory(item) },
                                        modifier = Modifier.width(96.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                if (rotated.isNotEmpty()) {
                    item(key = "rec_header", span = { GridItemSpan(maxLineSpan) }) {
                        SectionHeader(
                            title = "为你推荐",
                            actionText = "换一换",
                            actionIcon = Icons.Default.Refresh,
                            onAction = onRotate,
                        )
                    }
                    vodGridItems(rotated, onMediaClick)
                }
            } else {
                val categoryName = home.categories.firstOrNull { it.id == activeCategory }?.name ?: "分类"
                if (filterOpen && categoryFilters.length > 2) {
                    item(key = "filter", span = { GridItemSpan(maxLineSpan) }) {
                        MobileFilterPanel(categoryFilters, selectedFilters, onChooseFilter)
                    }
                }
                val hasFilters = categoryFilters.length > 2
                item(key = "cat_header", span = { GridItemSpan(maxLineSpan) }) {
                    SectionHeader(
                        title = categoryName,
                        subtitle = if (categoryVideos.isNotEmpty()) "共 ${categoryVideos.size} 部" else null,
                        actionText = if (hasFilters) (if (filterOpen) "收起筛选" else "筛选") else null,
                        actionIcon = if (hasFilters) Icons.Default.Tune else null,
                        onAction = if (hasFilters) onToggleFilter else null,
                    )
                }
                if (categoryVideos.isNotEmpty()) {
                    vodGridItems(categoryVideos, onMediaClick)
                    item(key = "load_more", span = { GridItemSpan(maxLineSpan) }) {
                        Box(Modifier.fillMaxWidth().padding(top = 6.dp), contentAlignment = Alignment.Center) {
                            FilledTonalButton(
                                onClick = onLoadMore,
                                shape = RoundedCornerShape(50),
                                contentPadding = PaddingValues(horizontal = 26.dp, vertical = 0.dp),
                                modifier = Modifier.height(38.dp),
                            ) {
                                Text("加载更多", fontSize = 13.sp)
                            }
                        }
                    }
                } else {
                    item(key = "cat_empty", span = { GridItemSpan(maxLineSpan) }) {
                        EmptyState(
                            icon = Icons.Default.Movie,
                            title = "该分类暂无内容",
                            subtitle = "试试切换其他分类或调整筛选条件",
                            modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = label,
            fontSize = if (selected) 16.sp else 15.sp,
            lineHeight = 20.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) Ink else InkSecondary,
            maxLines = 1,
        )
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .width(20.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(50))
                .background(if (selected) BrandBlue else Color.Transparent),
        )
    }
}

/** 首页轮播 Hero：16:9 大图 + 渐变遮罩 + 标题角标，4 秒自动轮播 + 圆点指示。 */
@Composable
private fun HeroCarousel(items: List<Vod>, onClick: (Vod) -> Unit) {
    val pages = remember(items) { items.take(5) }
    if (pages.isEmpty()) return
    val pagerState = rememberPagerState(pageCount = { pages.size })
    LaunchedEffect(pages) {
        if (pages.size > 1) {
            while (true) {
                delay(4000)
                pagerState.animateScrollToPage((pagerState.currentPage + 1) % pages.size)
            }
        }
    }
    Column(Modifier.fillMaxWidth()) {
        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxWidth()) { page ->
            val vod = pages[page]
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onClick(vod) },
            ) {
                PosterImage(vod.pic, vod.name, Modifier.fillMaxSize())
                Box(
                    modifier = Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)),
                            startY = 140f,
                        ),
                    ),
                )
                Column(modifier = Modifier.align(Alignment.BottomStart).padding(14.dp)) {
                    val meta = listOf(vod.year, vod.area, vod.category).filter { it.isNotBlank() }.joinToString(" · ")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (vod.remarks.isNotBlank()) {
                            Text(
                                text = vod.remarks,
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .background(BrandBlue, RoundedCornerShape(4.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        if (meta.isNotBlank()) {
                            Text(meta, color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp, maxLines = 1)
                        }
                    }
                    Text(
                        text = vod.name,
                        color = Color.White,
                        fontSize = 20.sp,
                        lineHeight = 26.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }
        if (pages.size > 1) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(pages.size) { i ->
                    val active = i == pagerState.currentPage
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 3.dp)
                            .height(4.dp)
                            .width(if (active) 16.dp else 4.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (active) BrandBlue else Color(0xFFD5D9E0)),
                    )
                }
            }
        }
    }
}

/** 条件筛选面板：filters={分组名:{name,values:{显示名:值}}}，FlowRow 自适应换行。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MobileFilterPanel(
    filtersJson: String,
    selected: Map<String, String>,
    onChoose: (String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val groups = remember(filtersJson) {
        val out = mutableListOf<FilterGroup>()
        runCatching {
            val obj = org.json.JSONObject(filtersJson)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val group = keys.next()
                val g = obj.optJSONObject(group) ?: continue
                val values = g.optJSONObject("values") ?: continue
                val opts = mutableListOf<Pair<String, String>>()
                val valueKeys = values.keys()
                while (valueKeys.hasNext()) {
                    val label = valueKeys.next()
                    opts.add(label to values.optString(label))
                }
                if (opts.isNotEmpty()) out.add(FilterGroup(group, g.optString("name", group), opts))
            }
        }
        out
    }
    if (groups.isEmpty()) return
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = FillGray,
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            groups.forEachIndexed { index, group ->
                if (index > 0) Spacer(Modifier.height(10.dp))
                Text(
                    text = group.name,
                    color = InkSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    group.options.forEach { (label, value) ->
                        TagChip(
                            text = label,
                            selected = selected[group.key] == value,
                            onClick = { onChoose(group.key, value) },
                        )
                    }
                }
            }
        }
    }
}
