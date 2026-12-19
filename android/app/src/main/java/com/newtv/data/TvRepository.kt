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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class TvRepository {
    private val core: TvCoreModule by lazy { TvCoreModule(KtApp.instance()) }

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

    /** 首页数据（首个站点）。 */
    suspend fun home(key: String): HomeResult = withContext(Dispatchers.IO) {
        val raw = core.homeContent(key, false)
        parseHome(raw)
    }

    /** 分类数据。 */
    suspend fun category(key: String, tid: String, page: String = "1"): List<Vod> =
        withContext(Dispatchers.IO) {
            val raw = core.categoryContent(key, tid, page, false, "{}")
            parseList(raw)
        }

    /** 详情（ids 为 JSON 数组字符串），解析出线路/剧集。 */
    suspend fun detail(key: String, ids: String, fallback: Vod): VodDetail? = withContext(Dispatchers.IO) {
        val raw = core.detailContent(key, ids)
        if (raw.isBlank()) return@withContext null
        val parsed = parseVodDetail(raw, fallback)
        if (parsed.lines.isEmpty()) null else parsed
    }

    /** 聚合搜索（遍历所有可搜索站点）。 */
    suspend fun search(keyword: String): List<Vod> = withContext(Dispatchers.IO) {
        val result = mutableListOf<Vod>()
        val sites = getSites().filter { it.searchable }
        for (site in sites) {
            runCatching {
                val raw = core.searchContent(site.key, keyword, false, "1")
                result.addAll(parseList(raw))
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
    ): Boolean = withContext(Dispatchers.IO) {
        val line = detail.lines.firstOrNull() ?: return@withContext false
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

        // 小窗先切集再收起（对齐前端：避免双播放器 + 返回续播）
        core.showMiniPlayerWithList(
            result.url, result.headers, "",
            items, episodeIndex, siteKey, line.flag, vipJson,
        )
        core.hideMiniForExpand()
        // 全屏播放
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
        true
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

    private fun parseList(raw: String): List<Vod> =
        parseList(runCatching { JSONArray(raw) }.getOrDefault(JSONArray()))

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
