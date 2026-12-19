/*
 * 数据仓储：Compose UI 与 TvCoreModule 门面之间的唯一入口。
 *
 * 对齐官方示例的分层：
 * - JetStreamCompose 的 MovieRepository（UI 不直接碰数据源）
 * - Jetcaster 的 PodcastsRepository（suspend + Flow）
 *
 * TvCoreModule 的 JNI/spider 方法是同步阻塞的，全部用 withContext(Dispatchers.IO) 切到 IO 线程。
 */
package com.newtv.data

import com.newtv.app.AppPrefs
import com.newtv.app.TvCoreModule
import com.github.tvbox.kt.KtApp
import com.github.tvbox.kt.core.net.OkHttp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class TvRepository {
    private val core: TvCoreModule by lazy { TvCoreModule(KtApp.instance()) }

    /** 完整应用配置（app_config JSON）。 */
    suspend fun getConfig(): AppConfig = withContext(Dispatchers.IO) {
        runCatching { AppConfig.fromJson(JSONObject(core.getAppConfig())) }.getOrDefault(AppConfig())
    }

    suspend fun saveConfig(config: AppConfig): Boolean = withContext(Dispatchers.IO) {
        core.saveAppConfig(config.toJson())
    }

    /** 当前配置地址（app_config.apiUrl）。 */
    suspend fun getApiUrl(): String = withContext(Dispatchers.IO) {
        AppPrefs.optString(AppPrefs.read(KtApp.instance()), KEY_API_URL)
    }

    /** 保存配置地址并加载站点，返回加载出的站点数。 */
    suspend fun saveApiUrlAndLoad(url: String): Int = withContext(Dispatchers.IO) {
        val cfg = AppPrefs.read(KtApp.instance())
        cfg.put(KEY_API_URL, url)
        AppPrefs.write(KtApp.instance(), cfg)
        core.loadSites(url, null)
    }

    /** 已加载站点列表。 */
    suspend fun getSites(): List<Site> = withContext(Dispatchers.IO) {
        val arr = runCatching { JSONArray(core.getSites()) }.getOrDefault(JSONArray())
        (0 until arr.length()).mapNotNull { i ->
            runCatching { Site.fromJson(arr.getJSONObject(i)) }.getOrNull()
        }
    }

    suspend fun hasSites(): Boolean = withContext(Dispatchers.IO) { core.hasSites() }

    /**
     * 首页数据（所选站点）。海报经本地代理（带 UA）以便 coil 加载。
     * 兼容两类 spider 的 home()：
     * - 传统站点：home() 直接返回 {class, list}；
     * - 薄壳订阅（如 myiptv 系列）：home() 只返回 {class}，视频在 homeVod() 的 {list}。
     * 对齐 TVBox 语义——首页推荐取 home，最近更新取 homeVod；home 的 list 为空时用后者兜底。
     */
    suspend fun home(key: String): HomeResult = withContext(Dispatchers.IO) {
        val raw = core.homeContent(key, false)
        val result = parseHome(raw)
        val videos = if (result.videos.isEmpty()) {
            val vodObj = runCatching { JSONObject(core.homeVideoContent(key)) }
                .getOrDefault(JSONObject())
            parseList(vodObj.optJSONArray("list"))
        } else result.videos
        result.copy(videos = videos.map { it.copy(pic = core.imageUrl(it.pic), siteKey = key) })
    }

    /** 分类数据。extend 为筛选条件 JSON 对象字符串（对齐重构前 HomePage 的 extend 回传）。 */
    suspend fun category(key: String, tid: String, page: String = "1", extend: String = "{}"): List<Vod> =
        withContext(Dispatchers.IO) {
            val raw = core.categoryContent(key, tid, page, false, extend)
            parseList(raw).map { it.copy(siteKey = key) }
        }

    /** 分类数据的 filters（对齐重构前条件筛选：从 category 原始 JSON 的 filters 解析）。 */
    suspend fun categoryFilters(key: String, tid: String): String = withContext(Dispatchers.IO) {
        val raw = core.categoryContent(key, tid, "1", false, "{}")
        // optJSONObject 无 filters 字段时返回 null；getOrDefault 只兜异常不兜 null，必须用 getOrNull ?:
        (runCatching { JSONObject(raw).optJSONObject("filters") }.getOrNull() ?: JSONObject()).toString()
    }

    /** 详情（ids 为 JSON 数组字符串），解析出线路/剧集。 */
    suspend fun detail(key: String, ids: String, fallback: Vod): VodDetail? = withContext(Dispatchers.IO) {
        val raw = core.detailContent(key, ids)
        if (raw.isBlank()) return@withContext null
        val parsed = parseVodDetail(raw, fallback)
        if (parsed.lines.isEmpty()) null else parsed.copy(vod = parsed.vod.copy(siteKey = key))
    }

    /** 聚合搜索（遍历所有可搜索站点）。 */
    suspend fun search(keyword: String): List<Vod> = withContext(Dispatchers.IO) {
        val result = mutableListOf<Vod>()
        val sites = getSites().filter { it.searchable }
        for (site in sites) {
                    runCatching {
                        val raw = core.searchContent(site.key, keyword, false, "1")
                        result.addAll(parseList(raw).map { it.copy(pic = core.imageUrl(it.pic), siteKey = site.key) })
                    }
        }
        result
    }

    /**
     * 播放一集：playerContent 解析直链 → openPlayerWithList 全屏播放。
     * 逐行对齐历史前端 DetailPage.tsx:157-205 的 playEpisode。
     * @return 是否成功起播
     */
    suspend fun play(
        siteKey: String,
        detail: VodDetail,
        episodeIndex: Int,
        title: String,
        fullScreen: Boolean = true,
        lineIndex: Int = 0,
    ): Boolean = withContext(Dispatchers.IO) {
        val line = detail.lines.getOrNull(lineIndex) ?: detail.lines.firstOrNull()
            ?: return@withContext false
        val episode = line.episodes.getOrNull(episodeIndex) ?: return@withContext false

        // playerContent(siteKey, flag, epUrl, vipFlags) -> playUrl/header/parse
        val vipJson = JSONArray().apply { detail.vipFlags.forEach { put(it) } }.toString()
        val raw = core.playerContent(siteKey, line.flag, episode.url, vipJson)
        val result = parsePlayerResult(raw, episode.url)
        if (result.url.isBlank()) return@withContext false

        // items: 该线路全部剧集 [{name,url}]，供全屏选集/切集
        val items = JSONArray().apply {
            line.episodes.forEach { ep ->
                put(JSONObject().put("name", ep.name).put("url", ep.url))
            }
        }.toString()

        // 小窗起播（对齐前端：详情页自动播首集 / 点剧集切集）
        core.showMiniPlayerWithList(
            result.url, result.headers, "",
            items, episodeIndex, siteKey, line.flag, vipJson,
        )
        if (fullScreen) {
            // 小窗收起保留状态 → 全屏播放（对齐前端：避免双播放器 + 返回续播）
            core.hideMiniForExpand()
            core.openPlayerWithList(
                result.url,
                "$title ${episode.name}",
                result.headers,
                result.parse,
                false,
                "[]",
                items,
                episodeIndex,
                siteKey,
                line.flag,
                vipJson,
            )
        }
        true
    }

    /**
     * 换源候选搜索（对齐前端 DetailPage.tsx:214-254 openSources）：
     * 遍历其他可换源站点搜片名，取同名结果。并发池限 4（对齐前端 MAX_CONCURRENT）。
     */
    suspend fun searchSources(title: String, excludeKey: String): List<MediaItem> =
        withContext(Dispatchers.IO) {
            val candidates = getSites().filter { it.key != excludeKey && it.searchable }
            val merged = java.util.Collections.synchronizedList(mutableListOf<MediaItem>())
            coroutineScope {
                candidates.chunked(4).forEach { batch ->
                    batch.map { site ->
                        async(Dispatchers.IO) {
                            runCatching {
                                val raw = core.searchContent(site.key, title, false, "1")
                                val root = runCatching { JSONObject(raw) }.getOrDefault(JSONObject())
                                val list = runCatching { root.getJSONArray("list") }.getOrDefault(JSONArray())
                                for (i in 0 until list.length()) {
                                    val vod = list.optJSONObject(i) ?: continue
                                    val found = MediaItem(
                                        id = vod.optString("vod_id", ""),
                                        title = vod.optString("vod_name", ""),
                                        poster = vod.optString("vod_pic", ""),
                                        siteKey = site.key,
                                        siteName = site.name,
                                    )
                                    if (found.id.isNotBlank() && isSameTitle(found.title, title)) merged.add(found)
                                }
                            }
                        }
                    }.awaitAll()
                }
            }
            merged
        }

    // ============ 直播 ============
    /** 拉取直播源文本并解析为频道列表（原生 OkHttp -> Rust/Kotlin 解析，UI 不跨域）。 */
    suspend fun loadLive(url: String): List<LiveChannel> = withContext(Dispatchers.IO) {
        parseLiveGroups(core.fetchLive(url))
    }

    /** 频道节目单（对齐重构前 fetchEpgAsync + currentProgram）。返回 [{title,start,end,now}]。 */
    suspend fun fetchEpg(address: String, channelName: String): String = withContext(Dispatchers.IO) {
        val date = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date())
        core.fetchEpg(address, channelName, date)
    }

    /**
     * 打开直播播放器（对齐重构前 LivePage.tsx:192-222 playChannel）。
     * itemsJson 每项一台 [{name,urls:[...]}]，供播放器内上/下切台、左右换线。
     */
    fun playLive(channels: List<LiveChannel>, index: Int) {
        val ch = channels.getOrNull(index) ?: return
        val url = ch.urls.firstOrNull() ?: return
        val urlsJson = JSONArray(ch.urls).toString()
        val items = JSONArray().apply {
            channels.forEach { c ->
                put(JSONObject().put("name", c.name).put("urls", JSONArray(c.urls)))
            }
        }.toString()
        core.openPlayerWithList(url, ch.name, "", "0", true, urlsJson, items, index, "", "", "[]")
    }

    /** 单站搜索（对齐重构前 SearchPage 的指定站点模式）。 */
    suspend fun searchSite(key: String, keyword: String): List<Vod> = withContext(Dispatchers.IO) {
        runCatching {
            parseList(core.searchContent(key, keyword, false, "1"))
                .map { it.copy(pic = core.imageUrl(it.pic), siteKey = key) }
        }.getOrDefault(emptyList())
    }

    /**
     * 豆瓣实时热门榜（电影+电视剧），作为搜索页热搜词。
     * 对齐主流 App 热搜用真实平台数据的做法；豆瓣接口需带 Referer，否则返回 403。
     * 返回 (排名, 片名) 列表，按排名排序、去重。
     */
    suspend fun loadDoubanHot(): List<Pair<Int, String>> = withContext(Dispatchers.IO) {
        val headers = mapOf(
            "Referer" to "https://m.douban.com/",
            "User-Agent" to "Mozilla/5.0 (iPhone; CPU iPhone OS 15_0 like Mac OS X) AppleWebKit/605.1.15",
        )
        val urls = listOf(
            "https://m.douban.com/rexxar/api/v2/subject_collection/movie_real_time_hotest/items?start=0&count=10",      // 电影实时热门
            "https://m.douban.com/rexxar/api/v2/subject_collection/tv_real_time_hotest/items?start=0&count=10",        // 剧集实时热门（含综艺）
            "https://m.douban.com/rexxar/api/v2/subject_collection/show_chinese_best_weekly/items?start=0&count=10",  // 一周口碑综艺榜
        )
        val out = mutableListOf<Pair<Int, String>>()
        val seen = mutableSetOf<String>()
        urls.forEach { url ->
            runCatching {
                val raw = OkHttp.string(url, headers)
                val root = JSONObject(raw)
                val arr = root.optJSONArray("subject_collection_items") ?: return@runCatching
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val title = item.optString("title", "").trim()
                    val rank = item.optInt("rank", i + 1)
                    if (title.isNotBlank() && seen.add(title)) out.add(rank to title)
                }
            }
        }
        out.sortedBy { it.first }
    }

    /** 观看历史。 */
    suspend fun getHistory(): List<MediaItem> = withContext(Dispatchers.IO) {
        parseMediaItems(core.getHistory())
    }

    suspend fun addHistory(item: MediaItem) = withContext(Dispatchers.IO) {
        core.addHistory(item.toJson())
    }

    suspend fun clearHistory() = withContext(Dispatchers.IO) { core.clearHistory() }

    /** 收藏。 */
    suspend fun getFavorites(): List<MediaItem> = withContext(Dispatchers.IO) {
        parseMediaItems(core.getFavorites())
    }

    suspend fun isFavorite(id: String): Boolean = withContext(Dispatchers.IO) { core.isFavorite(id) }

    suspend fun toggleFavorite(item: MediaItem) = withContext(Dispatchers.IO) {
        core.toggleFavorite(item.toJson())
    }

    /** 搜索历史词。 */
    suspend fun getSearchWords(): List<String> = withContext(Dispatchers.IO) {
        parseStringList(core.getSearchWords())
    }

    suspend fun addSearchWord(word: String) = withContext(Dispatchers.IO) { core.addSearchWord(word) }

    suspend fun clearSearchWords() = withContext(Dispatchers.IO) { core.clearSearchWords() }

    /** 设置动作。 */
    fun setDoh(url: String) = core.setDohUrl(url)
    fun clearCache() = core.clearAppCache()
    fun exportData(): String = core.exportData()
    fun openExternalUrl(url: String) = core.openExternalUrl(url)
    fun openSniffer(url: String) = core.openSniffer(url)
    fun setLogDisk(enabled: Boolean) = core.setLogDisk(enabled)
    fun getLogContent(): String = core.getLogContent()
    fun getAppVersion(): String = core.getAppVersion()
    fun getDohProviders(): String = core.getDohProviders()
    fun importData(json: String): Boolean = core.importData(json)

    /** 收起小窗（离开详情页）。 */
    fun hideMini() = core.hideMiniPlayer()

    /** 复制文本 / Toast（分享页用）。 */
    fun copyText(text: String) = core.copyText(text)
    fun showToast(message: String) = core.showToast(message)

    /** 分享/传输服务状态。 */
    suspend fun getTransferAddress(): String = withContext(Dispatchers.IO) { core.getTransferAddress() }
    suspend fun getPushPrefix(): String = withContext(Dispatchers.IO) { core.getPushAddressPrefix() }
    suspend fun isTransferRunning(): Boolean = withContext(Dispatchers.IO) { core.isTransferServerRunning() }
    suspend fun getTransferFiles(): List<TransferFile> = withContext(Dispatchers.IO) {
        val arr = runCatching { JSONArray(core.getTransferFiles()) }.getOrDefault(JSONArray())
        (0 until arr.length()).mapNotNull { i ->
            runCatching { TransferFile.fromJson(arr.getJSONObject(i)) }.getOrNull()
        }
    }
    suspend fun deleteTransferFile(name: String): Boolean = withContext(Dispatchers.IO) { core.deleteTransferFile(name) }
    fun showTransferQr() = core.showTransferQr()
    fun showPushQr() = core.showPushQr()
    fun showRemoteSearchQr() = core.showRemoteSearchQr()

    private fun parseMediaItems(raw: String): List<MediaItem> {
        val arr = runCatching { JSONArray(raw) }.getOrDefault(JSONArray())
        return (0 until arr.length()).mapNotNull { i ->
            runCatching { MediaItem.fromJson(arr.getJSONObject(i)) }.getOrNull()
        }
    }

    private fun parseStringList(raw: String): List<String> {
        val arr = runCatching { JSONArray(raw) }.getOrDefault(JSONArray())
        return (0 until arr.length()).mapNotNull { i -> runCatching { arr.getString(i) }.getOrNull() }
    }

    private fun parseHome(raw: String): HomeResult {
        val obj = runCatching { JSONObject(raw) }.getOrDefault(JSONObject())
        val categories = JSONArray().let { fallback ->
            val arr = runCatching { obj.getJSONArray("class") }.getOrDefault(fallback)
            (0 until arr.length()).mapNotNull { i ->
                runCatching {
                    val c = arr.getJSONObject(i)
                    Category(c.optString("type_id", ""), c.optString("type_name", ""))
                }.getOrNull()
            }
        }
        return HomeResult(categories, parseList(obj.optJSONArray("list")))
    }

    /**
     * 列表解析：兼容两种 spider 返回格式——顶层数组 [...]，或 TVBox 标准对象 {"list":[...]}。
     * 薄壳订阅（如 myiptv 系列）的 category/search 返回对象，直接 JSONArray(raw) 会解析失败得空列表。
     */
    private fun parseList(raw: String): List<Vod> {
        if (raw.isBlank()) return emptyList()
        val trimmed = raw.trim()
        return if (trimmed.startsWith("[")) {
            parseList(runCatching { JSONArray(trimmed) }.getOrDefault(JSONArray()))
        } else {
            val obj = runCatching { JSONObject(trimmed) }.getOrDefault(JSONObject())
            parseList(obj.optJSONArray("list"))
        }
    }

    private fun parseList(arr: JSONArray?): List<Vod> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            runCatching { Vod.fromJson(arr.getJSONObject(i)) }.getOrNull()
        }
    }

    companion object {
        const val KEY_API_URL = "apiUrl"
        val instance = TvRepository()
    }
}
