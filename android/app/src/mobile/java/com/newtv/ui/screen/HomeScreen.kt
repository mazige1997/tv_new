package com.newtv.ui.screen

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.newtv.data.HomeResult
import com.newtv.data.LoadState
import com.newtv.data.Vod
import com.newtv.viewmodel.MainViewModel

/** 手机首页：顶部搜索入口 + 真实站点数据。未配置时显示空态引导去设置。 */
@Composable
fun HomeScreen(
    vm: MainViewModel,
    onMediaClick: (Vod) -> Unit,
    onOpenSearch: () -> Unit,
    onGoSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val homeState by vm.home.collectAsStateWithLifecycle()
    val sites by vm.sites.collectAsStateWithLifecycle()
    val config by vm.config.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val activeCategory by vm.activeCategory.collectAsStateWithLifecycle()
    val categoryVideos by vm.categoryVideos.collectAsStateWithLifecycle()
    val categoryFilters by vm.categoryFilters.collectAsStateWithLifecycle()
    val selectedFilters by vm.selectedFilters.collectAsStateWithLifecycle()
    var filterOpen by remember { mutableStateOf(false) }
    var recOffset by remember { mutableStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(Unit) { vm.loadHistory() }

    when (val state = homeState) {
        is LoadState.Loading -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        is LoadState.NeedConfig -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                Text("尚未配置订阅", style = MaterialTheme.typography.titleLarge)
                Text("请到「设置」输入你的配置地址，加载站点后即可观看。",
                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
                androidx.compose.material3.Button(onClick = onGoSettings, modifier = Modifier.padding(top = 16.dp)) {
                    Text("去设置")
                }
            }
        }
        is LoadState.Error -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                Text(state.message, style = MaterialTheme.typography.bodyLarge)
                Text("可到「设置」更换配置地址重试", style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 8.dp))
                androidx.compose.material3.Button(onClick = onGoSettings, modifier = Modifier.padding(top = 16.dp)) {
                    Text("去设置")
                }
            }
        }
        is LoadState.Success -> HomeContent(
            home = state.data,
            sites = sites,
            continueWatching = if (config.homeRec == "history") history else emptyList(),
            onSelectSite = { vm.selectSite(it) },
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
    sites: List<com.newtv.data.Site>,
    continueWatching: List<com.newtv.data.MediaItem>,
    onSelectSite: (com.newtv.data.Site) -> Unit,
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
    LazyColumn(modifier = modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            Text("NewTV · ${sites.size} 个站点", style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(16.dp))
        }
        if (sites.size > 1) {
            item {
                androidx.compose.foundation.layout.Row {
                    sites.take(6).forEach { site ->
                        androidx.compose.material3.FilterChip(
                            selected = false,
                            onClick = { onSelectSite(site) },
                            label = { Text(site.name) },
                            modifier = Modifier.padding(end = 6.dp),
                        )
                    }
                }
            }
        }
        if (continueWatching.isNotEmpty()) {
            item {
                Text("继续观看", style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 16.dp).padding(top = 8.dp))
                androidx.compose.foundation.lazy.LazyRow(contentPadding = PaddingValues(horizontal = 16.dp)) {
                    items(continueWatching.take(10), key = { it.id }) { h ->
                        androidx.compose.material3.FilterChip(
                            selected = false,
                            onClick = { onOpenHistory(h) },
                            label = { Text(h.title) },
                            modifier = Modifier.padding(end = 6.dp),
                        )
                    }
                }
            }
        }
        item {
            Card(
                onClick = onOpenSearch,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(48.dp),
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                    Text("🔍 搜索片名", color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp))
                }
            }
        }
        if (home.videos.isNotEmpty()) {
            item {
                val rotated = if (home.videos.isEmpty()) emptyList() else
                    (0 until home.videos.size).map { i -> home.videos[(i + recOffset) % home.videos.size] }
                rotated.firstOrNull()?.let { hero ->
                    Card(
                        onClick = { onMediaClick(hero) },
                        modifier = Modifier.fillMaxWidth().padding(16.dp).height(160.dp),
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomStart) {
                            Text(hero.name, style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(16.dp),
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        item {
            androidx.compose.foundation.layout.Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("最新更新", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                androidx.compose.material3.TextButton(onClick = onRotate) { Text("换一换 ↻") }
            }
            val rotated = if (home.videos.isEmpty()) emptyList() else
                (0 until home.videos.size).map { i -> home.videos[(i + recOffset) % home.videos.size] }
            MediaRail(rotated, onMediaClick)
        }
        if (home.categories.isNotEmpty()) {
            item {
                androidx.compose.foundation.layout.Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        .horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                ) {
                    androidx.compose.material3.FilterChip(
                        selected = activeCategory.isEmpty(),
                        onClick = { onSelectCategory("") },
                        label = { Text("推荐") },
                        modifier = Modifier.padding(end = 6.dp),
                    )
                    home.categories.forEach { cat ->
                        androidx.compose.material3.FilterChip(
                            selected = cat.id == activeCategory,
                            onClick = { onSelectCategory(cat.id) },
                            label = { Text(cat.name) },
                            modifier = Modifier.padding(end = 6.dp),
                        )
                    }
                    androidx.compose.material3.FilterChip(
                        selected = filterOpen,
                        onClick = onToggleFilter,
                        label = { Text("筛选") },
                        modifier = Modifier.padding(end = 6.dp),
                    )
                }
            }
            if (filterOpen && !isRecommend) {
                item {
                    MobileFilterPanel(categoryFilters, selectedFilters, onChooseFilter, Modifier.padding(horizontal = 16.dp))
                }
            }
            if (activeCategory.isNotEmpty()) {
                item {
                    Text("${home.categories.find { it.id == activeCategory }?.name ?: "分类"} · ${categoryVideos.size} 部",
                        style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp))
                    MediaRail(categoryVideos, onMediaClick)
                    androidx.compose.material3.TextButton(
                        onClick = onLoadMore,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    ) { Text("加载更多") }
                }
            }
        }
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
                    androidx.compose.material3.FilterChip(
                        selected = selected[group] == value,
                        onClick = { onChoose(group, value) },
                        label = { Text(label) },
                        modifier = Modifier.padding(end = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun MediaRail(items: List<Vod>, onClick: (Vod) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp)) {
        itemsIndexed(items, key = { _, item -> item.id }) { _, media ->
            Card(
                onClick = { onClick(media) },
                modifier = Modifier.padding(end = 12.dp).width(120.dp),
            ) {
                Column {
                    Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f), contentAlignment = Alignment.Center) {
                        Text(media.name, maxLines = 3, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(8.dp))
                    }
                    Text(media.name, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(6.dp))
                }
            }
        }
    }
}
