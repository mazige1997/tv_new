package com.newtv.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.newtv.data.HomeResult
import com.newtv.data.LoadState
import com.newtv.data.Vod
import com.newtv.viewmodel.MainViewModel

/**
 * 手机首页：对标主流视频 App 布局——置顶搜索栏 + 分类 Tab + 海报 Banner + 海报卡片横滑/网格。
 * 只显示「首页站源」的数据（站源由设置页选定，homeSite），不展示全部站点切换。
 * 未配置显示空态引导去设置。组件写法对齐官方 JetStreamCompose（aspectRatio 海报卡片 + PosterImage）。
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
        is LoadState.Loading -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        is LoadState.NeedConfig, is LoadState.Error -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                Text(if (state is LoadState.Error) state.message else "尚未配置订阅",
                    style = MaterialTheme.typography.titleLarge)
                Text("请到「设置」输入配置地址并选择首页站源，加载后即可观看。",
                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
                androidx.compose.material3.Button(onClick = onGoSettings, modifier = Modifier.padding(top = 16.dp)) {
                    Text("去设置")
                }
            }
        }
        is LoadState.Success -> HomeContent(
            home = state.data,
            siteName = config.homeSite,
            continueWatching = if (config.homeRec == "history") history else emptyList(),
            onMediaClick = onMediaClick,
            onOpenSearch = onOpenSearch,
            onOpenHistory = { onMediaClick(Vod(it.id, it.title, it.poster, it.remarks)) },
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
            onSelectCategory = { vm.selectCategory(it) },
            modifier = modifier,
        )
    }
}

@Composable
private fun HomeContent(
    home: HomeResult,
    siteName: String,
    continueWatching: List<com.newtv.data.MediaItem>,
    onMediaClick: (Vod) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenHistory: (com.newtv.data.MediaItem) -> Unit,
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

    LazyColumn(modifier = modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        // 1. 置顶搜索栏（主流 App 第一优先级）
        item {
            Card(
                onClick = onOpenSearch,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).height(48.dp),
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                    Text("🔍 搜索片名、演员、导演",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp))
                }
            }
        }

        // 2. 分类 Tab（横向滚动，来自首页站源的 class）
        if (home.categories.isNotEmpty()) {
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 8.dp),
                ) {
                    item {
                        FilterChip(selected = isRecommend, onClick = { onSelectCategory("") },
                            label = { Text("推荐") })
                    }
                    items(home.categories, key = { it.id }) { cat ->
                        FilterChip(selected = cat.id == activeCategory,
                            onClick = { onSelectCategory(cat.id) }, label = { Text(cat.name) })
                    }
                }
            }
        }

        // 3. 推荐页：Banner 轮播（海报大图，对齐官方 Carousel 视觉）+ 继续观看
        if (isRecommend) {
            if (rotated.isNotEmpty()) {
                item {
                    rotated.firstOrNull()?.let { hero -> HeroBanner(hero, onClick = { onMediaClick(hero) }) }
                }
            }
            if (continueWatching.isNotEmpty()) {
                item {
                    SectionTitle("继续观看")
                    PosterRail(continueWatching.map {
                        Vod(it.id, it.title, it.poster, it.remarks)
                    }, onMediaClick)
                }
            }
            if (rotated.isNotEmpty()) {
                item {
                    SectionTitle("为你推荐", action = "换一换 ↻" to onRotate)
                }
                // 主流视频 App 首页推荐：2 列大卡片瀑布流（腾讯/爱奇艺同款），带集数角标
                item { PosterGrid(rotated, onMediaClick, columns = 2) }
            }
        } else {
            // 4. 分类页：筛选 + 海报网格 + 加载更多
            if (filterOpen) {
                item { MobileFilterPanel(categoryFilters, selectedFilters, onChooseFilter,
                    Modifier.padding(horizontal = 16.dp)) }
            }
            item {
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("${home.categories.find { it.id == activeCategory }?.name ?: "分类"} · ${categoryVideos.size} 部",
                        style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    TextButton(onClick = onToggleFilter) { Text(if (filterOpen) "收起筛选" else "筛选") }
                }
            }
            if (categoryVideos.isNotEmpty()) {
                item { PosterGrid(categoryVideos, onMediaClick) }
                item {
                    TextButton(onClick = onLoadMore, modifier = Modifier.padding(horizontal = 16.dp)) {
                        Text("加载更多")
                    }
                }
            } else {
                item {
                    Text("该分类暂无内容", style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp))
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String, action: Pair<String, () -> Unit>? = null) {
    androidx.compose.foundation.layout.Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        action?.let { TextButton(onClick = it.second) { Text(it.first) } }
    }
}

/** 首页 Banner：海报大图 + 底部渐变遮罩 + 标题（主流 App 首屏视觉）。 */
@Composable
private fun HeroBanner(vod: Vod, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth().height(200.dp).padding(horizontal = 16.dp)) {
        Box(modifier = Modifier.fillMaxSize()) {
            Poster(vod.pic, vod.name, Modifier.fillMaxSize())
            // 底部渐变遮罩（提升标题可读性）
            Box(modifier = Modifier.fillMaxSize().background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    colors = listOf(
                        androidx.compose.ui.graphics.Color.Transparent,
                        androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.75f),
                    ),
                    startY = 100f,
                ),
            )) {}
            Text(vod.name, style = MaterialTheme.typography.titleLarge, color = androidx.compose.ui.graphics.Color.White,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).padding(16.dp))
        }
    }
}

/** 海报卡片横滑（对齐官方 MovieCard：aspectRatio 2/3 + 海报填充）。 */
@Composable
private fun PosterRail(items: List<Vod>, onClick: (Vod) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(items, key = { it.id }) { vod ->
            Card(onClick = { onClick(vod) }, modifier = Modifier.width(112.dp)) {
                PosterCard(vod)
            }
        }
    }
}

/** 海报网格（推荐页 2 列大卡片 / 分类页 3 列，主流视频 App 布局）。 */
@Composable
private fun PosterGrid(items: List<Vod>, onClick: (Vod) -> Unit, columns: Int = 3) {
    val cardH = if (columns == 2) 260 else 190
    androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
        columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(columns),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth().height(
            (((items.size + columns - 1) / columns) * cardH + 16).dp.coerceAtLeast(cardH.dp)),
    ) {
        items(items, key = { it.id }) { vod ->
            Card(onClick = { onClick(vod) }) { PosterCard(vod, showBadge = columns == 2) }
        }
    }
}

/** 单个海报卡片：海报 + 集数角标 + 标题（对齐官方 MovieCard aspectRatio + 主流 App 元信息）。 */
@Composable
private fun PosterCard(vod: Vod, showBadge: Boolean = true) {
    Column {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f)) {
            Poster(vod.pic, vod.name, Modifier.fillMaxSize())
            // 集数/状态角标（如"全47集"、"更新至24集"），主流 App 卡片右下角标配
            if (showBadge && vod.remarks.isNotBlank()) {
                Text(
                    vod.remarks,
                    style = MaterialTheme.typography.labelSmall,
                    color = androidx.compose.ui.graphics.Color.White,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .background(
                            androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.6f),
                            androidx.compose.foundation.shape.RoundedCornerShape(3.dp),
                        )
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                )
            }
        }
        Text(vod.name, style = MaterialTheme.typography.labelMedium, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(6.dp))
    }
}

/** 海报加载：coil AsyncImage（订阅图片经本地代理），占位显示片名。 */
@Composable
private fun Poster(url: String, name: String, modifier: Modifier = Modifier) {
    if (url.isBlank()) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Text(name, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(8.dp))
        }
    } else {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current).data(url).crossfade(true).build(),
            contentDescription = name,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    }
}

/** 手机条件筛选面板（filters={分组名:{name,values:{显示名:值}}}）。 */
@Composable
private fun MobileFilterPanel(
    filtersJson: String,
    selected: Map<String, String>,
    onChoose: (String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val obj = remember(filtersJson) {
        runCatching { org.json.JSONObject(filtersJson) }.getOrDefault(org.json.JSONObject())
    }
    Column(modifier = modifier) {
        obj.keys().asSequence().forEach { group ->
            val g = obj.optJSONObject(group) ?: return@forEach
            val values = g.optJSONObject("values") ?: return@forEach
            Text(g.optString("name", group), style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(top = 6.dp))
            androidx.compose.foundation.layout.Row {
                values.keys().asSequence().forEach { label ->
                    val value = values.optString(label)
                    FilterChip(selected = selected[group] == value,
                        onClick = { onChoose(group, value) }, label = { Text(label) },
                        modifier = Modifier.padding(end = 6.dp))
                }
            }
        }
    }
}
