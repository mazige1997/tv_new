/*
 * 主 ViewModel：管理配置、站点、首页、搜索、详情、播放、换源、历史、收藏、分享。
 * 对齐官方 Jetcaster DiscoverScreenViewModel：
 * MutableStateFlow + StateFlow + viewModelScope.launch + sealed UiState。
 * 两个 flavor（leanback/mobile）共用这一个 ViewModel（位于 main sourceSet）。
 */
package com.newtv.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.newtv.data.AppConfig
import com.newtv.data.HomeResult
import com.newtv.data.LiveChannel
import com.newtv.data.LoadState
import com.newtv.data.MediaItem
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

    // ---- 配置（完整 app_config）----
    private val _config = MutableStateFlow(AppConfig())
    val config: StateFlow<AppConfig> = _config.asStateFlow()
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

    // ---- 首页分类（对齐重构前 HomePage 分类切换）----
    private val _activeCategory = MutableStateFlow("")
    val activeCategory: StateFlow<String> = _activeCategory.asStateFlow()
    private val _categoryVideos = MutableStateFlow<List<Vod>>(emptyList())
    val categoryVideos: StateFlow<List<Vod>> = _categoryVideos.asStateFlow()

    private val _categoryFilters = MutableStateFlow("{}")  // 当前分类的筛选组 JSON
    val categoryFilters: StateFlow<String> = _categoryFilters.asStateFlow()
    private val _selectedFilters = MutableStateFlow<Map<String, String>>(emptyMap())
    val selectedFilters: StateFlow<Map<String, String>> = _selectedFilters.asStateFlow()
    private val _categoryPage = MutableStateFlow(1)
    val categoryPage: StateFlow<Int> = _categoryPage.asStateFlow()

    fun selectCategory(cid: String) {
        _activeCategory.value = cid
        _selectedFilters.value = emptyMap()
        _categoryPage.value = 1
        if (cid.isEmpty()) return   // 空=推荐，首页显示 home state
        viewModelScope.launch {
            val key = _config.value.homeSite.ifBlank { _sites.value.firstOrNull()?.key } ?: return@launch
            _categoryVideos.value = repo.category(key, cid)
            _categoryFilters.value = repo.categoryFilters(key, cid)
        }
    }

    /** 选/取消筛选值（同组单选，再点已选取消），用新 extend 重新加载分类。 */
    fun chooseFilter(group: String, value: String) {
        val next = _selectedFilters.value.toMutableMap()
        if (next[group] == value) next.remove(group) else next[group] = value
        _selectedFilters.value = next
        _categoryPage.value = 1
        val cid = _activeCategory.value
        if (cid.isEmpty()) return
        val key = _config.value.homeSite.ifBlank { _sites.value.firstOrNull()?.key } ?: return
        val extend = org.json.JSONObject(next.mapValues { it.value }).toString()
        viewModelScope.launch { _categoryVideos.value = repo.category(key, cid, "1", extend) }
    }

    /** 分类加载更多（追加下一页）。 */
    fun loadMoreCategory() {
        val cid = _activeCategory.value
        if (cid.isEmpty()) return
        val key = _config.value.homeSite.ifBlank { _sites.value.firstOrNull()?.key } ?: return
        val page = _categoryPage.value + 1
        val extend = org.json.JSONObject(_selectedFilters.value.mapValues { it.value }).toString()
        viewModelScope.launch {
            val more = repo.category(key, cid, page.toString(), extend)
            if (more.isNotEmpty()) {
                _categoryVideos.value = _categoryVideos.value + more
                _categoryPage.value = page
            }
        }
    }

    // ---- 搜索 ----
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()
    private val _searchResult = MutableStateFlow<LoadState<List<Vod>>>(LoadState.NeedConfig)
    val searchResult: StateFlow<LoadState<List<Vod>>> = _searchResult.asStateFlow()
    private val _searchWords = MutableStateFlow<List<String>>(emptyList())
    val searchWords: StateFlow<List<String>> = _searchWords.asStateFlow()
    /** 搜索源：null=跟随配置（fastSearch 则聚合），"__all__"=聚合全部，其它=单站 key。 */
    private val _searchSource = MutableStateFlow<String?>(null)
    val searchSource: StateFlow<String?> = _searchSource.asStateFlow()

    /** 搜索发现热词：优先用首页真实片名（点必能搜到），无数据时用通用兜底。 */
    private val _hotWords = MutableStateFlow(listOf("热门", "电影", "电视剧", "综艺"))
    val hotWords: StateFlow<List<String>> = _hotWords.asStateFlow()

    /** 用首页影片名刷新热词（豆瓣热搜失败时的兜底）。 */
    private fun refreshHotWords(videos: List<com.newtv.data.Vod>) {
        val names = videos.map { it.name }.filter { it.isNotBlank() }.distinct().take(8)
        if (names.isNotEmpty() && !doubanHotLoaded) _hotWords.value = names
    }

    private var doubanHotLoaded = false

    /** 加载豆瓣实时热搜（电影+电视剧榜），作为搜索页热搜榜数据源。失败则保留首页派生热词。 */
    private suspend fun loadDoubanHotWords() {
        val hot = repo.loadDoubanHot()
        if (hot.isNotEmpty()) {
            doubanHotLoaded = true
            _hotWords.value = hot.take(8).map { it.second }
        }
    }

    fun selectSearchSource(key: String?) { _searchSource.value = key }
    fun showRemoteSearchQr() = repo.showRemoteSearchQr()

    // ---- 详情 + 播放 ----
    private val _detail = MutableStateFlow<LoadState<VodDetail>>(LoadState.Loading)
    val detail: StateFlow<LoadState<VodDetail>> = _detail.asStateFlow()
    private val _detailSiteKey = MutableStateFlow("")
    val detailSiteKey: StateFlow<String> = _detailSiteKey.asStateFlow()
    private val _lineIndex = MutableStateFlow(0)
    val lineIndex: StateFlow<Int> = _lineIndex.asStateFlow()
    private val _reversed = MutableStateFlow(false)
    val reversed: StateFlow<Boolean> = _reversed.asStateFlow()
    private val _playMessage = MutableStateFlow<String?>(null)
    val playMessage: StateFlow<String?> = _playMessage.asStateFlow()
    private val _miniStarted = MutableStateFlow("")
    val favorite = MutableStateFlow(false)

    // ---- 换源 ----
    private val _sourceOpen = MutableStateFlow(false)
    val sourceOpen: StateFlow<Boolean> = _sourceOpen.asStateFlow()
    private val _sourceCandidates = MutableStateFlow<List<MediaItem>>(emptyList())
    val sourceCandidates: StateFlow<List<MediaItem>> = _sourceCandidates.asStateFlow()
    private val _sourceSearching = MutableStateFlow(false)
    val sourceSearching: StateFlow<Boolean> = _sourceSearching.asStateFlow()

    // ---- 历史 / 收藏 ----
    private val _history = MutableStateFlow<List<MediaItem>>(emptyList())
    val history: StateFlow<List<MediaItem>> = _history.asStateFlow()
    private val _favorites = MutableStateFlow<List<MediaItem>>(emptyList())
    val favorites: StateFlow<List<MediaItem>> = _favorites.asStateFlow()

    // ---- 直播（对齐重构前 LivePage.tsx）----
    private val _liveChannels = MutableStateFlow<List<LiveChannel>>(emptyList())
    val liveChannels: StateFlow<List<LiveChannel>> = _liveChannels.asStateFlow()
    private val _liveGroups = MutableStateFlow<List<String>>(emptyList())
    val liveGroups: StateFlow<List<String>> = _liveGroups.asStateFlow()
    private val _liveLoading = MutableStateFlow(false)
    val liveLoading: StateFlow<Boolean> = _liveLoading.asStateFlow()
    private val _liveMessage = MutableStateFlow<String?>(null)
    val liveMessage: StateFlow<String?> = _liveMessage.asStateFlow()
    private val _epgList = MutableStateFlow<List<com.newtv.data.EpgProgram>>(emptyList())
    val epgList: StateFlow<List<com.newtv.data.EpgProgram>> = _epgList.asStateFlow()
    private val _epgChannel = MutableStateFlow("")
    val epgChannel: StateFlow<String> = _epgChannel.asStateFlow()
    // 分组密码锁（对齐重构前 LivePage.tsx:67-72 / 162-186）
    private val _unlocked = MutableStateFlow<Set<String>>(emptySet())
    val unlocked: StateFlow<Set<String>> = _unlocked.asStateFlow()
    private val _pendingGroup = MutableStateFlow<String?>(null)
    val pendingGroup: StateFlow<String?> = _pendingGroup.asStateFlow()
    private val _passwordDraft = MutableStateFlow("")
    val passwordDraft: StateFlow<String> = _passwordDraft.asStateFlow()
    private val _passwordError = MutableStateFlow("")
    val passwordError: StateFlow<String> = _passwordError.asStateFlow()

    companion object {
        /** 默认直播源（对齐重构前 types.ts DEFAULT_LIVE_URL）。 */
        const val DEFAULT_LIVE_URL = "http://migu.myiptv.us.ci/txt"
    }

    /** 加载直播频道：用设置里的直播源，空则默认 migu。分组去重，默认展示全部分组。 */
    fun loadLive() {
        viewModelScope.launch {
            _liveLoading.value = true
            _liveMessage.value = null
            val url = _config.value.liveUrl.ifBlank { DEFAULT_LIVE_URL }
            val channels = repo.loadLive(url)
            _liveChannels.value = channels
            _liveGroups.value = listOf("全部") + channels.map { it.group }.distinct()
            _liveLoading.value = false
            if (channels.isEmpty()) _liveMessage.value = "直播源加载失败，请检查网络或在设置里更换直播源"
        }
    }

    /** 点频道播放：记忆上次频道 + 切到该频道首线路（对齐重构前 playChannel）。 */
    /** 点频道：先校验分组密码（对齐重构前 playChannel → requireGroup）。 */
    fun playLive(name: String, group: String) {
        val ch = _liveChannels.value.firstOrNull { it.name == name && it.group == group } ?: return
        requireGroup(group) { playLiveUnlocked(ch) }
    }

    /** 已解锁分组的真正播放（播放列表只含无密码+已解锁+当前组，防止切台绕过密码）。 */
    private fun playLiveUnlocked(ch: LiveChannel) {
        val groupName = ch.group
        val playable = _liveChannels.value.filter { c ->
            c.groupPassword.isBlank() || _unlocked.value.contains(c.group) || c.group == groupName
        }
        val index = playable.indexOfFirst { it.name == ch.name && it.group == ch.group }
        if (index < 0) return
        if (_config.value.liveLastChannel != ch.name) patchConfig { liveLastChannel = ch.name }
        repo.playLive(playable, index)
    }

    /** 进分组/播放前校验密码；有密码未解锁则弹输入框。 */
    private fun passwordOf(group: String): String =
        _liveChannels.value.firstOrNull { it.group == group }?.groupPassword ?: ""

    fun isUnlocked(group: String): Boolean = _unlocked.value.contains(group)

    // 待密码校验通过后要继续执行的动作（如切分组/起播），修掉"输对密码却不进入"的问题。
    private var pendingGroupAction: (() -> Unit)? = null

    fun requireGroup(group: String, then: () -> Unit) {
        val pwd = passwordOf(group)
        if (pwd.isNotBlank() && !isUnlocked(group)) {
            _pendingGroup.value = group
            pendingGroupAction = then
            _passwordDraft.value = ""
            _passwordError.value = ""
            return
        }
        pendingGroupAction = null
        then()
    }

    fun setPasswordDraft(v: String) { _passwordDraft.value = v; _passwordError.value = "" }

    /** 提交密码：正确则解锁该组并继续原动作，错误提示。 */
    fun submitPassword() {
        val group = _pendingGroup.value ?: return
        if (_passwordDraft.value == passwordOf(group)) {
            _unlocked.value = _unlocked.value + group
            val action = pendingGroupAction
            pendingGroupAction = null
            _pendingGroup.value = null
            _passwordDraft.value = ""
            _passwordError.value = ""
            showToast("密码正确")
            action?.invoke()
        } else {
            _passwordError.value = "密码错误"
        }
    }

    fun cancelPassword() {
        pendingGroupAction = null
        _pendingGroup.value = null
        _passwordDraft.value = ""
        _passwordError.value = ""
    }

    private var liveAutoStarted = false

    /** 进直播页自动起播上次频道或第一个（对齐重构前 LivePage.tsx:224-240）。
     *  同一页面实例只自动播一次；切走页面由 onLiveDisposed 重置，切回来重新自动播。 */
    fun autoStartLive() {
        if (liveAutoStarted) return
        val channels = _liveChannels.value
        if (channels.isEmpty()) return
        liveAutoStarted = true
        val last = channels.firstOrNull { it.name == _config.value.liveLastChannel }
        val target = last ?: channels.first()
        requireGroup(target.group) { playLiveUnlocked(target) }
    }

    fun onLiveDisposed() { liveAutoStarted = false }

    /** 加载当前聚焦频道的节目单（对齐重构前 fetchEpgAsync）。 */
    fun loadEpg(channelName: String) {
        val address = _config.value.epgUrl
        if (address.isBlank()) { _epgList.value = emptyList(); _epgChannel.value = ""; return }
        _epgChannel.value = channelName
        viewModelScope.launch {
            _epgList.value = com.newtv.data.EpgProgram.parse(repo.fetchEpg(address, channelName))
        }
    }

    fun clearLiveMessage() { _liveMessage.value = null }

    // ---- 分享/传输 ----
    private val _transferAddress = MutableStateFlow("")
    val transferAddress: StateFlow<String> = _transferAddress.asStateFlow()
    private val _pushPrefix = MutableStateFlow("")
    val pushPrefix: StateFlow<String> = _pushPrefix.asStateFlow()
    private val _transferRunning = MutableStateFlow(false)
    val transferRunning: StateFlow<Boolean> = _transferRunning.asStateFlow()
    private val _transferFiles = MutableStateFlow<List<com.newtv.data.TransferFile>>(emptyList())
    val transferFiles: StateFlow<List<com.newtv.data.TransferFile>> = _transferFiles.asStateFlow()

    private var sourceSeq = 0  // 换源代际，作废过期结果

    init {
        viewModelScope.launch {
            val cfg = repo.getConfig()
            _config.value = cfg
            _apiUrl.value = cfg.apiUrl
            if (cfg.apiUrl.isNotBlank()) loadSites(cfg.apiUrl) else _home.value = LoadState.NeedConfig
            refreshSearchWords()
        }
        // 豆瓣热搜独立加载，不阻塞首页；失败时保留首页派生热词
        viewModelScope.launch { loadDoubanHotWords() }
    }

    /** 修改单个配置项并持久化（对齐前端 persist/patch）。 */
    fun patchConfig(transform: AppConfig.() -> Unit) {
        viewModelScope.launch {
            val next = _config.value.copy().apply(transform)
            val ok = repo.saveConfig(next)
            _config.value = next
            if (next.apiUrl != _apiUrl.value) _apiUrl.value = next.apiUrl
            _configMessage.value = if (ok) "已保存" else "保存失败"
        }
    }

    /** 保存配置地址历史（对齐前端 saveApi）。 */
    fun saveApiWithHistory(url: String) {
        val trimmed = url.trim()
        val history = _config.value.apiHistory
        val next = if (trimmed.isNotBlank() && !history.contains(trimmed)) {
            listOf(trimmed) + history.take(11)
        } else history
        patchConfig { apiUrl = trimmed; apiHistory = next }
        saveApiUrl(trimmed)
    }

    // ============ 配置 ============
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

    fun clearConfigMessage() { _configMessage.value = null }

    /** 首页加载失败后的重试入口（重新装载站点并拉取首页）。 */
    fun reloadHome() {
        viewModelScope.launch {
            _home.value = LoadState.Loading
            val url = _config.value.apiUrl
            if (url.isBlank() && _sites.value.isEmpty()) {
                _home.value = LoadState.NeedConfig
                return@launch
            }
            loadSites(url)
        }
    }

    private suspend fun loadSites(url: String) {
        var loaded = repo.getSites()
        // 关键：站点是内存态，App 重启后进程被 kill 会清空。配置里已存 apiUrl 但站点为空时，
        // 必须用 apiUrl 重新拉取订阅并装载 spider（对齐重构前 App.tsx boot 的 loadSitesAsync 兜底）。
        // 否则重启后表现为"明明配置了地址却提示尚未配置订阅"。
        if (loaded.isEmpty() && url.isNotBlank()) {
            repo.saveApiUrlAndLoad(url)
            loaded = repo.getSites()
        }
        _sites.value = loaded
        if (loaded.isEmpty()) {
            _home.value = if (url.isNotBlank()) LoadState.Error("配置加载失败") else LoadState.NeedConfig
            return
        }
        _home.value = LoadState.Loading
        // 优先用配置里选定的首页源 homeSite（对齐重构前 switchSite 落盘逻辑）
        val homeSite = _config.value.homeSite
        val site = loaded.firstOrNull { it.key == homeSite } ?: loaded.first()
        val result = repo.home(site.key)
        refreshHotWords(result.videos)
        _home.value = if (result.videos.isEmpty() && result.categories.isEmpty()) {
            LoadState.Error("站点首页暂无数据")
        } else LoadState.Success(result)
    }

    /** 切换首页站源：持久化 homeSite + 重载首页（对齐重构前 switchSite）。 */
    fun selectSite(site: Site) {
        viewModelScope.launch {
            val next = _config.value.copy().apply { homeSite = site.key }
            repo.saveConfig(next)
            _config.value = next
            _home.value = LoadState.Loading
            val result = repo.home(site.key)
            _home.value = if (result.videos.isEmpty() && result.categories.isEmpty()) {
                LoadState.Error("该站点首页暂无数据")
            } else LoadState.Success(result)
        }
    }

    // ============ 搜索 ============
    private var searchSeq = 0  // 搜索代际：输入防抖/快速切换时作废过期结果

    fun setSearchQuery(query: String) { _searchQuery.value = query }

    fun search(keyword: String, recordHistory: Boolean = true) {
        val kw = keyword.trim()
        if (kw.isBlank()) { _searchResult.value = LoadState.NeedConfig; return }
        val seq = ++searchSeq
        viewModelScope.launch {
            _searchResult.value = LoadState.Loading
            if (recordHistory) {
                repo.addSearchWord(kw)
                refreshSearchWords()
            }
            val source = _searchSource.value
            val result = if (source != null && source != "__all__") {
                repo.searchSite(source, kw)
            } else {
                // 未指定时跟随配置：fastSearch=false 用当前站点，否则聚合
                if (!_config.value.fastSearch && source == null) {
                    val key = _config.value.homeSite.ifBlank { _sites.value.firstOrNull()?.key }
                    if (key != null) repo.searchSite(key, kw) else repo.search(kw)
                } else repo.search(kw)
            }
            if (seq != searchSeq) return@launch  // 已有更新的搜索请求，丢弃旧结果
            _searchResult.value = if (result.isEmpty()) LoadState.Error("没有找到结果")
            else LoadState.Success(result)
        }
    }

    /** 清空输入框并回到搜索发现页。 */
    fun resetSearch() {
        searchSeq++
        _searchQuery.value = ""
        _searchResult.value = LoadState.NeedConfig
    }

    private suspend fun refreshSearchWords() { _searchWords.value = repo.getSearchWords() }

    fun clearSearchWords() {
        viewModelScope.launch { repo.clearSearchWords(); refreshSearchWords() }
    }

    // ============ 详情 ============
    fun loadDetail(id: String, siteKey: String? = null) {
        viewModelScope.launch {
            _detail.value = LoadState.Loading
            // 优先用传入 siteKey；否则从历史/收藏按 id 找回来源站点；
            // 再否则用当前首页站源（首页影片来自这里），最后才退回首个站点。
            val knownSite = (_history.value + _favorites.value).firstOrNull { it.id == id }?.siteKey
            val homeSite = _config.value.homeSite.ifBlank { null }
            val key = siteKey?.ifBlank { null } ?: knownSite?.ifBlank { null }
                ?: homeSite ?: _sites.value.firstOrNull()?.key
            if (key == null) { _detail.value = LoadState.Error("尚未加载站点"); return@launch }
            val ids = org.json.JSONArray().put(id).toString()
            val fallback = Vod(id = id, name = id, pic = "")
            val detail = repo.detail(key, ids, fallback)
            _detailSiteKey.value = key
            _detail.value = detail?.let { LoadState.Success(it) }
                ?: LoadState.Error("详情加载失败或无播放线路")
            if (detail != null) {
                _lineIndex.value = 0
                _reversed.value = false
                favorite.value = repo.isFavorite(id)
                // 小窗自动起播首集（对齐前端 useEffect firstUrl 变化）
                autoStartMini(detail, key)
            }
        }
    }

    /** 小窗自动起播首集：只在换片/换源时触发（signature 去重）。 */
    private suspend fun autoStartMini(detail: VodDetail, key: String) {
        val flag = detail.lines.firstOrNull()?.flag ?: return
        val firstUrl = detail.lines.firstOrNull()?.episodes?.firstOrNull()?.url ?: return
        val sig = "$key:$firstUrl"
        if (_miniStarted.value == sig) return
        _miniStarted.value = sig
        repo.play(key, detail, 0, detail.vod.name, fullScreen = false)
    }

    fun selectLine(index: Int) {
        _lineIndex.value = index
        // 换线后重新小窗起播该线首集
        val d = (_detail.value as? LoadState.Success)?.data ?: return
        viewModelScope.launch {
            repo.play(_detailSiteKey.value, d, 0, d.vod.name, fullScreen = false, lineIndex = index)
        }
    }

    fun toggleReverse() { _reversed.value = !_reversed.value }

    /** 播放指定集（全屏）。 */
    fun playEpisode(index: Int) {
        val d = (_detail.value as? LoadState.Success)?.data ?: return
        val key = _detailSiteKey.value.ifBlank { _sites.value.firstOrNull()?.key } ?: run {
            _playMessage.value = "尚未加载站点"; return
        }
        viewModelScope.launch {
            _playMessage.value = "解析播放地址中…"
            val ok = repo.play(key, d, index, d.vod.name, fullScreen = true, lineIndex = _lineIndex.value)
            val ep = d.lines.getOrNull(_lineIndex.value)?.episodes?.getOrNull(index)
            if (ok) {
                _playMessage.value = null
                repo.addHistory(MediaItem(
                    id = d.vod.id, title = d.vod.name, poster = d.vod.pic,
                    remarks = d.vod.remarks, siteKey = key, playFrom = d.lines.getOrNull(_lineIndex.value)?.flag ?: "",
                ))
            } else _playMessage.value = "无法解析该集播放地址"
        }
    }

    fun clearPlayMessage() { _playMessage.value = null }

    /** 离开详情页收起小窗。 */
    fun hideMini() { repo.hideMini() }

    fun showToast(msg: String) = repo.showToast(msg)
    fun copyText(text: String) = repo.copyText(text)

    // ============ 设置动作 ============
    fun clearCache() {
        repo.clearCache()
        showToast("缓存已清空")
    }
    fun clearHistory() { viewModelScope.launch { repo.clearHistory(); _history.value = emptyList(); showToast("历史已清空") } }
    fun exportData() { copyText(repo.exportData()); showToast("备份已复制") }
    fun openReleasePage() = repo.openExternalUrl("https://github.com/mazige1997/tv_new/releases")
    fun openSniffer() = repo.openSniffer("")
    fun setDoh(url: String) = repo.setDoh(url)
    fun setLogDisk(enabled: Boolean) = repo.setLogDisk(enabled)
    fun getLogContent(): String = repo.getLogContent()
    fun getAppVersion(): String = repo.getAppVersion()
    fun getDohProviders(): String = repo.getDohProviders()
    fun importData(json: String): Boolean {
        val ok = repo.importData(json)
        if (ok) {
            viewModelScope.launch { _config.value = repo.getConfig() }
        }
        return ok
    }

    // ============ 收藏 ============
    fun toggleFavorite() {
        val d = (_detail.value as? LoadState.Success)?.data ?: return
        viewModelScope.launch {
            val item = MediaItem(
                id = d.vod.id, title = d.vod.name, poster = d.vod.pic,
                remarks = d.vod.remarks, siteKey = _detailSiteKey.value,
            )
            repo.toggleFavorite(item)
            favorite.value = repo.isFavorite(d.vod.id)
            refreshFavorites()
        }
    }

    private suspend fun refreshFavorites() { _favorites.value = repo.getFavorites() }

    fun loadFavorites() { viewModelScope.launch { refreshFavorites() } }

    // ============ 换源 ============
    fun openSources() {
        val d = (_detail.value as? LoadState.Success)?.data ?: return
        val seq = ++sourceSeq
        _sourceOpen.value = true
        val candidates = _sites.value.filter { it.key != _detailSiteKey.value && it.searchable }
        if (candidates.isEmpty()) { _sourceCandidates.value = emptyList(); return }
        viewModelScope.launch {
            _sourceSearching.value = true
            val found = repo.searchSources(d.vod.name, _detailSiteKey.value)
            if (seq != sourceSeq) return@launch
            _sourceCandidates.value = found
            _sourceSearching.value = false
        }
    }

    fun closeSources() { _sourceOpen.value = false }

    /** 应用换源候选：切到该站点详情。 */
    fun applySource(candidate: MediaItem) {
        val seq = ++sourceSeq
        viewModelScope.launch {
            _sourceSearching.value = true
            val ids = org.json.JSONArray().put(candidate.id).toString()
            val fallback = Vod(candidate.id, candidate.title, candidate.poster)
            val detail = repo.detail(candidate.siteKey, ids, fallback)
            if (seq != sourceSeq) return@launch
            if (detail != null) {
                _detail.value = LoadState.Success(detail)
                _detailSiteKey.value = candidate.siteKey
                _lineIndex.value = 0
                _reversed.value = false
                _sourceOpen.value = false
                favorite.value = repo.isFavorite(candidate.id)
                autoStartMini(detail, candidate.siteKey)
            }
            _sourceSearching.value = false
        }
    }

    // ============ 历史 ============
    fun loadHistory() { viewModelScope.launch { _history.value = repo.getHistory() } }

    // ============ 分享/传输 ============
    fun loadShareInfo() {
        viewModelScope.launch {
            _transferAddress.value = repo.getTransferAddress()
            _pushPrefix.value = repo.getPushPrefix()
            _transferRunning.value = repo.isTransferRunning()
            _transferFiles.value = repo.getTransferFiles()
        }
    }

    fun deleteTransferFile(name: String) {
        viewModelScope.launch {
            if (repo.deleteTransferFile(name)) {
                _transferFiles.value = repo.getTransferFiles()
                showToast("已删除")
            } else showToast("删除失败")
        }
    }
    fun showTransferQr() = repo.showTransferQr()
    fun showPushQr() = repo.showPushQr()
    fun copyAddress() { repo.copyText(_transferAddress.value); repo.showToast("地址已复制") }
    fun copyPrefix() { repo.copyText(_pushPrefix.value); repo.showToast("前缀已复制") }
}
