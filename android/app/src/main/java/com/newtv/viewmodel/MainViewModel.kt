/*
 * 主 ViewModel：管理配置地址、站点、首页、搜索。
 * 对齐官方 Jetcaster DiscoverScreenViewModel：
 * MutableStateFlow + StateFlow + viewModelScope.launch + sealed UiState。
 * 两个 flavor（leanback/mobile）共用这一个 ViewModel（位于 main sourceSet）。
 */
package com.newtv.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.newtv.data.HomeResult
import com.newtv.data.LoadState
import com.newtv.data.Site
import com.newtv.data.TvRepository
import com.newtv.data.Vod
import com.newtv.data.VodDetail
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class MainViewModel : ViewModel() {
    private val repo = TvRepository.instance

    // ---- 配置地址 ----
    private val _apiUrl = MutableStateFlow("")
    val apiUrl: StateFlow<String> = _apiUrl.asStateFlow()

    private val _configMessage = MutableStateFlow<String?>(null)
    val configMessage: StateFlow<String?> = _configMessage.asStateFlow()

    // ---- 站点 ----
    private val _sites = MutableStateFlow<List<Site>>(emptyList())
    val sites: StateFlow<List<Site>> = _sites.asStateFlow()

    // ---- 首页 ----
    private val _home = MutableStateFlow<LoadState<HomeResult>>(LoadState.Loading)
    val home: StateFlow<LoadState<HomeResult>> = _home.asStateFlow()

    // ---- 搜索 ----
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchResult = MutableStateFlow<LoadState<List<Vod>>>(LoadState.NeedConfig)
    val searchResult: StateFlow<LoadState<List<Vod>>> = _searchResult.asStateFlow()

    // ---- 详情 ----
    private val _detail = MutableStateFlow<LoadState<VodDetail>>(LoadState.Loading)
    val detail: StateFlow<LoadState<VodDetail>> = _detail.asStateFlow()

    /** 播放提示（解析中/失败）。 */
    private val _playMessage = MutableStateFlow<String?>(null)
    val playMessage: StateFlow<String?> = _playMessage.asStateFlow()

    init {
        // 启动时读取已保存的配置地址；有则加载站点与首页，无则显示空态引导
        viewModelScope.launch {
            val url = repo.getApiUrl()
            _apiUrl.value = url
            if (url.isNotBlank()) {
                loadSites(url)
            } else {
                _home.value = LoadState.NeedConfig
            }
        }
    }

    /** 保存配置地址并重新加载站点。 */
    fun saveApiUrl(url: String) {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) {
            _configMessage.value = "请输入配置地址"
            return
        }
        viewModelScope.launch {
            _configMessage.value = "正在加载配置…"
            val count = repo.saveApiUrlAndLoad(trimmed)
            _apiUrl.value = trimmed
            if (count > 0) {
                _configMessage.value = "已加载 $count 个站点"
                loadSites(trimmed)
            } else {
                _configMessage.value = "加载失败：请检查地址或网络"
                _sites.value = emptyList()
                _home.value = LoadState.Error("配置加载失败")
            }
        }
    }

    fun clearConfigMessage() {
        _configMessage.value = null
    }

    private suspend fun loadSites(url: String) {
        val loaded = repo.getSites()
        _sites.value = loaded
        if (loaded.isEmpty()) {
            _home.value = LoadState.NeedConfig
            return
        }
        _home.value = LoadState.Loading
        val result = repo.home(loaded.first().key)
        _home.value = if (result.videos.isEmpty() && result.categories.isEmpty()) {
            LoadState.Error("站点首页暂无数据")
        } else {
            LoadState.Success(result)
        }
    }

    /** 切换首页站源。 */
    fun selectSite(site: Site) {
        viewModelScope.launch {
            _home.value = LoadState.Loading
            val result = repo.home(site.key)
            _home.value = LoadState.Success(result)
        }
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    /** 加载详情：ids 为 JSON 数组字符串（spider detailContent 约定）。 */
    fun loadDetail(id: String, siteKey: String? = null) {
        viewModelScope.launch {
            _detail.value = LoadState.Loading
            val key = siteKey ?: _sites.value.firstOrNull()?.key
            if (key == null) {
                _detail.value = LoadState.Error("尚未加载站点")
                return@launch
            }
            val ids = org.json.JSONArray().put(id).toString()
            val fallback = Vod(id = id, name = id, pic = "")
            val detail = repo.detail(key, ids, fallback)
            _detail.value = detail?.let { LoadState.Success(it) }
                ?: LoadState.Error("详情加载失败或无播放线路")
        }
    }

    /** 播放当前详情的第 index 集。 */
    fun playEpisode(index: Int) {
        val d = (_detail.value as? LoadState.Success)?.data ?: return
        val key = _sites.value.firstOrNull()?.key ?: run {
            _playMessage.value = "尚未加载站点"
            return
        }
        viewModelScope.launch {
            _playMessage.value = "解析播放地址中…"
            val ok = repo.play(key, d, index, d.vod.name)
            _playMessage.value = if (ok) null else "无法解析该集播放地址"
        }
    }

    fun clearPlayMessage() {
        _playMessage.value = null
    }

    /** 聚合搜索（经 IO 线程遍历站点）。 */
    fun search(keyword: String) {
        if (keyword.isBlank()) {
            _searchResult.value = LoadState.NeedConfig
            return
        }
        viewModelScope.launch {
            _searchResult.value = LoadState.Loading
            val result = repo.search(keyword)
            _searchResult.value = if (result.isEmpty()) {
                LoadState.Error("没有找到结果")
            } else {
                LoadState.Success(result)
            }
        }
    }
}
