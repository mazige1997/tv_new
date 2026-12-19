/*
 * 数据模型：解析订阅站点/spider 返回的 JSON，替代演示数据。
 * 字段对齐 .workbuddy/sub.json（站点）与 52home.json（vod_* 列表）的真实结构。
 */
package com.newtv.data

import org.json.JSONArray
import org.json.JSONObject

/** 订阅站点（配置 sites[] 中的一项）。 */
data class Site(
    val key: String,
    val name: String,
    val type: Int = 3,
    val searchable: Boolean = true,
) {
    companion object {
        fun fromJson(json: org.json.JSONObject): Site = Site(
            key = json.optString("key", ""),
            name = json.optString("name", json.optString("key", "")),
            type = json.optInt("type", 3),
            searchable = json.optInt("searchable", 1) == 1,
        )
    }
}

/** 影片条目（vod_* 系列字段）。 */
data class Vod(
    val id: String,
    val name: String,
    val pic: String,
    val remarks: String = "",
    val desc: String = "",
    val actor: String = "",
    val director: String = "",
    val area: String = "",
    val year: String = "",
    val category: String = "",
    /** 来源站点 key；用于详情/播放时准确回到对应站点。 */
    val siteKey: String = "",
) {
    companion object {
        fun fromJson(json: org.json.JSONObject): Vod = Vod(
            id = json.optString("vod_id", ""),
            name = json.optString("vod_name", "未命名"),
            pic = json.optString("vod_pic", ""),
            remarks = json.optString("vod_remarks", ""),
            desc = json.optString("vod_content", "").replace(Regex("<[^>]*>"), "").trim(),
            actor = json.optString("vod_actor", "").replace(Regex("<[^>]*>"), "").trim(),
            director = json.optString("vod_director", "").replace(Regex("<[^>]*>"), "").trim(),
            area = json.optString("vod_area", ""),
            year = json.optString("vod_year", ""),
            category = json.optString("vod_class", "").ifBlank { json.optString("vod_category", "") },
        )
    }
}

/** 分类（class[] 中的一项）。 */
data class Category(val id: String, val name: String)

/** 首页聚合结果：分类 + 影片列表。 */
data class HomeResult(val categories: List<Category>, val videos: List<Vod>)

/** 一集（name$url）。 */
data class Episode(val name: String, val url: String)

/** 一条播放线路（vod_play_from 的一项 + 对应剧集）。 */
data class PlayLine(val flag: String, val episodes: List<Episode>)

/**
 * 详情解析结果（对齐前端 types.ts 的 parseVodDetail / 旧工程 VodInfo）。
 * lines 为播放线路，vipFlags 为需第三方解析的线路标记。
 */
data class VodDetail(
    val vod: Vod,
    val lines: List<PlayLine>,
    val vipFlags: List<String>,
) {
    val firstFlag: String get() = lines.firstOrNull()?.flag ?: ""
}

/** 传输文件（分享页已上传文件列表）。 */
data class TransferFile(val name: String, val size: Long) {
    companion object {
        fun fromJson(json: JSONObject): TransferFile = TransferFile(
            name = json.optString("name", ""),
            size = json.optLong("size", 0L),
        )
    }
}

/** 播放地址复制/历史/收藏用的可序列化条目（对齐前端 MediaItem 的核心字段）。 */
data class MediaItem(
    val id: String,
    val title: String,
    val poster: String = "",
    val remarks: String = "",
    val siteKey: String = "",
    val siteName: String = "",
    val playUrl: String = "",
    val playFrom: String = "",
) {
    /** 转成 TvCoreModule 历史/收藏所需 JSON（字段 id/title/... 对齐前端 shown 对象）。 */
    fun toJson(): String = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("poster", poster)
        put("remarks", remarks)
        put("siteKey", siteKey)
        put("siteName", siteName)
        put("playUrl", playUrl)
        put("playFrom", playFrom)
    }.toString()

    companion object {
        fun fromJson(json: JSONObject): MediaItem = MediaItem(
            id = json.optString("id", ""),
            title = json.optString("title", ""),
            poster = json.optString("poster", ""),
            remarks = json.optString("remarks", ""),
            siteKey = json.optString("siteKey", ""),
            siteName = json.optString("siteName", ""),
            playUrl = json.optString("playUrl", ""),
            playFrom = json.optString("playFrom", ""),
        )
    }
}

/** 把历史/收藏条目转成 UI 卡片 Media。 */
fun MediaItem.toMedia(): com.newtv.ui.data.Media = com.newtv.ui.data.Media(
    id = id, posterUri = poster, name = title, remarks = remarks, siteKey = siteKey,
)

/** 标题归一化比较（对齐前端 isSameTitle: 去空白 + 忽略大小写 + 双向包含）。 */
fun isSameTitle(a: String, b: String): Boolean {
    val na = a.replace(Regex("\\s+"), "").lowercase()
    val nb = b.replace(Regex("\\s+"), "").lowercase()
    return na == nb || na.contains(nb) || nb.contains(na)
}

/** playerContent 解析结果（playUrl/url + header/headers + parse）。 */
data class PlayerResult(
    val url: String,
    val headers: String,
    val parse: String,
)

/** 从 spider detailContent 原始 JSON 解析详情（逐行对齐前端 types.ts:214-250）。 */
fun parseVodDetail(raw: String, fallback: Vod): VodDetail {
    val root = runCatching { org.json.JSONObject(raw) }.getOrDefault(org.json.JSONObject())
    val arr = runCatching { root.getJSONArray("list") }.getOrDefault(org.json.JSONArray())
    val vodJson = if (arr.length() > 0) runCatching { arr.getJSONObject(0) }.getOrNull() else null
    val vod = vodJson?.let { Vod.fromJson(it) } ?: fallback

    // TVBox 标准以 $$$ 分隔线路（部分旧源用 $$），避免把线路名解析出多余 $ 或丢掉首集。
    val splitGroups: (String) -> List<String> = { raw ->
        if (raw.contains("\$\$\$")) raw.split("\$\$\$") else raw.split("\$\$")
    }
    val flags = vodJson?.optString("vod_play_from", "")?.let(splitGroups)?.map { it.trim() }
        ?.filter { it.isNotEmpty() } ?: emptyList()
    val groups = vodJson?.optString("vod_play_url", "")?.let(splitGroups) ?: emptyList()

    val lines = mutableListOf<PlayLine>()
    val vipFlags = mutableListOf<String>()
    for (i in groups.indices) {
        val flag = flags.getOrNull(i) ?: "线路${i + 1}"
        val episodes = mutableListOf<Episode>()
        for (cell in groups[i].split('#')) {
            val part = cell.trim()
            if (part.isEmpty()) continue
            val sep = part.indexOf('$')
            val name = if (sep >= 0) part.substring(0, sep).trim() else "第${episodes.size + 1}集"
            val url = (if (sep >= 0) part.substring(sep + 1) else part).trim()
            if (!url.startsWith("http://", true) && !url.startsWith("https://", true) && !url.startsWith("//")) continue
            episodes.add(Episode(name.ifEmpty { "第${episodes.size + 1}集" }, url))
        }
        if (episodes.isEmpty()) continue
        if (flag.contains("vip", true)) vipFlags.add(flag)
        lines.add(PlayLine(flag, episodes))
    }
    return VodDetail(vod, lines, vipFlags)
}

/** 从 playerContent 原始 JSON 解析播放结果（对齐前端 DetailPage.tsx:124-177）。 */
fun parsePlayerResult(raw: String, fallbackUrl: String): PlayerResult {
    val obj = runCatching { org.json.JSONObject(raw) }.getOrDefault(org.json.JSONObject())
    val url = obj.optString("playUrl", "").ifBlank { obj.optString("url", "") }
        .ifBlank { fallbackUrl }
    val header = obj.optString("header", "").ifBlank { obj.optString("headers", "") }
    val parse = when (val p = obj.opt("parse")) {
        is Number -> p.toString()
        is String -> p
        else -> "0"
    }.ifBlank { "0" }
    return PlayerResult(url, header, parse)
}

/** 把数据层 Vod 转成 UI 层 Media（UI 组件沿用既有 Media 类型，避免大改）。 */
fun Vod.toMedia(): com.newtv.ui.data.Media = com.newtv.ui.data.Media(
    id = id,
    posterUri = pic,
    name = name,
    remarks = remarks,
    siteKey = siteKey,
)

/** 直播频道（对齐重构前 types.ts LiveChannel / LivePage.tsx parseLiveGroups）。 */
data class LiveChannel(
    val name: String,
    val group: String,
    val urls: List<String>,
    val epg: String = "",
    val groupPassword: String = "",
)

/** 分组名里的密码约定 `名_密码`（对齐重构前 types.ts:115-122 splitGroupPassword）。 */
fun splitGroupPassword(rawGroup: String): Pair<String, String> {
    val name = rawGroup.trim()
    val idx = name.lastIndexOf('_')
    return if (idx > 0 && idx < name.length - 1) name.substring(0, idx) to name.substring(idx + 1)
    else name to ""
}

/** 解析 fetchLive 返回的 [{group, channels:[{name, urls:[...]}]}]（对齐前端 parseLiveGroups）。 */
fun parseLiveGroups(raw: String?): List<LiveChannel> {
    if (raw.isNullOrBlank()) return emptyList()
    val groups = runCatching { JSONArray(raw) }.getOrDefault(JSONArray())
    val out = mutableListOf<LiveChannel>()
    for (i in 0 until groups.length()) {
        val g = groups.optJSONObject(i) ?: continue
        val (groupName, groupPwd) = splitGroupPassword(g.optString("group", "直播").ifBlank { "直播" })
        val channels = g.optJSONArray("channels") ?: continue
        for (j in 0 until channels.length()) {
            val ch = channels.optJSONObject(j) ?: continue
            val name = ch.optString("name", "").trim()
            val urlArr = ch.optJSONArray("urls")
            val urls = (0 until (urlArr?.length() ?: 0)).mapNotNull { k ->
                urlArr?.optString(k)?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
            }
            if (name.isEmpty() || name.startsWith("更新时间") || urls.isEmpty()) continue
            out.add(LiveChannel(name, groupName, urls, ch.optString("epg", ""), groupPwd))
        }
    }
    return out
}

/** 节目单条目（fetchEpg 返回 [{title,start,end,now}]）。 */
data class EpgProgram(val title: String, val start: String, val end: String, val now: Boolean) {
    companion object {
        fun parse(raw: String): List<EpgProgram> {
            val arr = runCatching { JSONArray(raw) }.getOrDefault(JSONArray())
            return (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                EpgProgram(
                    title = o.optString("title", ""),
                    start = o.optString("start", ""),
                    end = o.optString("end", ""),
                    now = o.optInt("now", 0) == 1,
                )
            }
        }
    }
}

/** 数据加载状态（对齐官方 sealed UiState 模式）。 */
sealed interface LoadState<out T> {
    data object Loading : LoadState<Nothing>
    data class Success<T>(val data: T) : LoadState<T>
    data class Error(val message: String) : LoadState<Nothing>
    /** 未配置订阅地址：空态引导去设置。 */
    data object NeedConfig : LoadState<Nothing>
}
