/*
 * 结构对齐 tv-samples/JetStreamCompose 的 presentation/screens/home/HomeScreen.kt:46-154
 * + FeaturedMoviesCarousel.kt:77-143：
 * sealed UiState + LazyColumn{item(contentType){Carousel} item{MediaRow}} +
 * Carousel(CarouselState/IndicatorRow/handleDPadKeyEvents(onEnter)) + @Preview。
 *
 * 数据来源：MainViewModel（真实站点订阅），未配置时显示空态引导去设置。
 */
package com.newtv.ui.screen

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Carousel
import androidx.tv.material3.CarouselDefaults
import androidx.tv.material3.CarouselState
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.ShapeDefaults
import androidx.tv.material3.Text
import com.newtv.data.LoadState
import com.newtv.data.toMedia
import com.newtv.data.MediaItem
import com.newtv.ui.component.Loading
import com.newtv.ui.component.MediaRow
import com.newtv.ui.component.Top10Row
import com.newtv.ui.component.handleDPadKeyEvents
import com.newtv.ui.data.Media
import com.newtv.ui.theme.NewTvTheme
import com.newtv.viewmodel.MainViewModel

@Composable
fun HomeScreen(
    vm: MainViewModel,
    onMediaClick: (Media) -> Unit,
    onGoSettings: () -> Unit,
    onOpenSearch: () -> Unit,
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
        is LoadState.Loading -> Loading(modifier = modifier.fillMaxSize())
        is LoadState.NeedConfig -> HomeEmpty(modifier = modifier, onGoSettings = onGoSettings)
        is LoadState.Error -> HomeEmpty(modifier = modifier, message = state.message, onGoSettings = onGoSettings)
        is LoadState.Success -> {
            // 换一换：循环轮转推荐列表（纯前端，对齐重构前 HomePage:118）
            val rawVideos = state.data.videos.map { it.toMedia() }
            val videos = if (rawVideos.isEmpty()) emptyList() else
                (0 until rawVideos.size).map { i -> rawVideos[(i + recOffset) % rawVideos.size] }
            val isRecommend = activeCategory.isEmpty()
            val gridItems = if (isRecommend) videos else categoryVideos.map { it.toMedia() }
            LazyColumn(
                modifier = modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 108.dp),
            ) {
                // 顶部搜索入口（借鉴重构前 HomePage 搜索条）
                item(contentType = "Search") {
                    androidx.tv.material3.Button(
                        onClick = onOpenSearch,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 48.dp, vertical = 8.dp),
                    ) { Text("🔍 搜索片名、演员、导演") }
                }
                // 分类 chips（来自 homeContent 的 class，对齐重构前 category-bar）
                if (state.data.categories.isNotEmpty()) {
                    item(contentType = "Categories") {
                        androidx.compose.foundation.layout.Row(
                            modifier = Modifier.padding(horizontal = 48.dp, vertical = 8.dp),
                        ) {
                            androidx.tv.material3.Button(onClick = { vm.selectCategory("") }) {
                                Text(if (isRecommend) "[推荐]" else "推荐")
                            }
                            state.data.categories.forEach { cat ->
                                androidx.tv.material3.Button(
                                    onClick = { vm.selectCategory(cat.id) },
                                    modifier = Modifier.padding(start = 12.dp),
                                ) {
                                    Text(if (cat.id == activeCategory) "[${cat.name}]" else cat.name)
                                }
                            }
                            // 筛选开关（对齐重构前 filter-toggle，仅分类页有意义的筛选）
                            androidx.tv.material3.Button(
                                onClick = { filterOpen = !filterOpen },
                                modifier = Modifier.padding(start = 12.dp),
                            ) { Text(if (filterOpen) "收起筛选" else "筛选") }
                        }
                    }
                    // 条件筛选面板：filters 按组选值（对齐重构前 HomePage:302-320）
                    if (filterOpen && !isRecommend) {
                        item(contentType = "Filters") {
                            FilterPanel(
                                filtersJson = categoryFilters,
                                selected = selectedFilters,
                                onChoose = { g, v -> vm.chooseFilter(g, v) },
                                modifier = Modifier.padding(horizontal = 48.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
                if (config.homeRec == "history" && history.isNotEmpty() && isRecommend) {
                    item(contentType = "ContinueWatching") {
                        MediaRow("继续观看", history.map { it.toMedia() }, onMediaClick)
                    }
                }
                // 推荐页：Hero 轮播 + TOP10（官方组件）；分类页：直接显示该分类列表
                if (isRecommend && videos.isNotEmpty()) {
                    item(contentType = "FeaturedCarousel") {
                        FeaturedCarousel(
                            movies = videos,
                            onOpen = { onMediaClick(it) },
                            modifier = Modifier.fillMaxWidth().height(324.dp).padding(16.dp),
                        )
                    }
                    item(contentType = "Top10") {
                        Top10Row("TOP 10 榜单", videos, onMediaClick)
                    }
                }
                if (gridItems.isNotEmpty()) {
                    item(contentType = "Grid") {
                        Column {
                            MediaRow(
                                title = if (isRecommend) "今日给您的专属推荐" else state.data.categories.find { it.id == activeCategory }?.name ?: "分类",
                                items = gridItems,
                                onMediaClick = onMediaClick,
                            )
                            androidx.compose.foundation.layout.Row(
                                modifier = Modifier.padding(horizontal = 48.dp, vertical = 8.dp),
                            ) {
                                if (isRecommend) {
                                    androidx.tv.material3.Button(onClick = { recOffset += 3 }) { Text("换一换 ↻") }
                                } else {
                                    androidx.tv.material3.Button(onClick = { vm.loadMoreCategory() }) { Text("加载更多") }
                                }
                            }
                        }
                    }
                } else if (!isRecommend) {
                    item { Text("该分类暂无内容", modifier = Modifier.padding(48.dp)) }
                } else if (videos.isEmpty()) {
                    item { HomeEmpty(modifier = Modifier.fillMaxSize(), onGoSettings = onGoSettings) }
                }
            }
        }
    }
}

@Composable
private fun HomeEmpty(
    modifier: Modifier = Modifier,
    message: String = "尚未配置订阅",
    onGoSettings: () -> Unit,
) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(message, style = MaterialTheme.typography.titleLarge)
            Text("请到「设置」输入配置地址，加载站点后即可观看。",
                style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 12.dp))
            androidx.tv.material3.Button(
                onClick = onGoSettings,
                modifier = Modifier.padding(top = 24.dp),
            ) { Text("去设置") }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
private val CarouselSaver = Saver<CarouselState, Int>(
    save = { it.activeItemIndex },
    restore = { CarouselState(it) },
)

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun FeaturedCarousel(
    movies: List<Media>,
    onOpen: (Media) -> Unit,
    modifier: Modifier = Modifier,
) {
    val carouselState = rememberSaveable(saver = CarouselSaver) { CarouselState(0) }
    var isFocused by remember { mutableStateOf(false) }
    Carousel(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceVariant, ShapeDefaults.Medium)
            .onFocusChanged { isFocused = it.hasFocus }
            .handleDPadKeyEvents(onEnter = { movies.getOrNull(carouselState.activeItemIndex)?.let(onOpen) }),
        itemCount = movies.size,
        carouselState = carouselState,
        carouselIndicator = {
            Box(
                modifier = Modifier
                    .padding(16.dp)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f), ShapeDefaults.ExtraSmall)
                    .align(Alignment.BottomEnd),
            ) {
                CarouselDefaults.IndicatorRow(
                    modifier = Modifier.padding(8.dp).align(Alignment.BottomEnd),
                    itemCount = movies.size,
                    activeItemIndex = carouselState.activeItemIndex,
                )
            }
        },
        contentTransformStartToEnd = fadeIn(tween(300)).togetherWith(fadeOut(tween(300))),
        contentTransformEndToStart = fadeIn(tween(300)).togetherWith(fadeOut(tween(300))),
    ) { index ->
        val movie = movies[index]
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.BottomStart) {
            Text(
                movie.name,
                style = MaterialTheme.typography.displaySmall,
                maxLines = 1,
                modifier = Modifier.alpha(if (isFocused) 1f else 0.85f),
            )
        }
    }
}

/** 条件筛选面板：filters = {分组名:{key,name,values:{显示名:值}}}（对齐重构前 parseFilters）。 */
@Composable
private fun FilterPanel(
    filtersJson: String,
    selected: Map<String, String>,
    onChoose: (String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val obj = remember(filtersJson) {
        runCatching { org.json.JSONObject(filtersJson) }.getOrDefault(org.json.JSONObject())
    }
    val keys = obj.keys().asSequence().toList()
    Column(modifier = modifier) {
        keys.forEach { group ->
            val g = obj.optJSONObject(group) ?: return@forEach
            val values = g.optJSONObject("values") ?: return@forEach
            val groupName = g.optString("name", group)
            Text(groupName, style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(top = 8.dp))
            androidx.compose.foundation.layout.Row {
                values.keys().asSequence().forEach { label ->
                    val value = values.optString(label)
                    val isSel = selected[group] == value
                    androidx.tv.material3.Button(
                        onClick = { onChoose(group, value) },
                        modifier = Modifier.padding(end = 8.dp),
                    ) { Text(if (isSel) "[$label]" else label) }
                }
            }
        }
    }
}

@Preview(device = Devices.TV_1080p, showBackground = true, name = "TV")
@Composable
private fun HomeScreenTvPreview() {
    NewTvTheme { HomeEmpty(onGoSettings = {}) }
}
