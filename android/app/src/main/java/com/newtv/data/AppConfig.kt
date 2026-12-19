/*
 * 应用配置：与历史前端 types.ts 的 AppConfig 一一对应，存于 app_config JSON。
 * 字段/默认值严格对齐被删前端与旧工程约定，避免重构后设置项丢失。
 */
package com.newtv.data

import org.json.JSONObject

data class AppConfig(
    var apiUrl: String = "",
    var liveUrl: String = "",
    var liveLastChannel: String = "",
    var player: Int = 2,                    // 1=IJK 2=EXO 3=MDK 4=MPV
    var scale: Int = 0,                     // 0默认 1=16:9 2=4:3 3=填充 4=原始 5=裁剪
    var autoSwitch: Boolean = true,
    var homeRec: String = "site",           // site / history
    var homeSite: String = "",
    var fastSearch: Boolean = true,         // 聚合搜索
    var apiHistory: List<String> = emptyList(),
    var debug: Boolean = false,
    var configRefreshMode: Int = 2,         // 0手动 1每次 2定时
    var configRefreshHours: Int = 24,       // 6/12/24
    var defaultLive: Boolean = false,
    var homeMultiRow: Boolean = true,
    var searchThumb: Boolean = false,
    var historyNum: Int = 0,                // 0不限 1=100 2=300
    var historyMerge: Boolean = false,
    var purify: Boolean = true,             // 去广告
    var speed: Float = 1.0f,
    var screenDisplay: Boolean = true,      // 屏显
    var introSkip: Int = 0,
    var outroSkip: Int = 0,
    var logDisk: Boolean = true,
    var wallpaper: Int = -1,
    var liveShowFlags: Int = 7,             // 1网速 2分辨率 4时间
    var danmuOpen: Boolean = true,
    var danmuApi: String = "",
    var danmuAlpha: Int = 80,
    var danmuSize: Int = 100,
    var danmuSpeed: Int = 100,
    var ijkCodec: Int = 1,                  // 0软解 1硬解 2硬解优先
    var renderType: Int = 0,                // 0 TextureView 1 SurfaceView
    var edgeCache: Boolean = false,
    var subtitle: Boolean = true,
    var dohUrl: String = "",
    var epgUrl: String = "",
) {
    fun toJson(): String = JSONObject().apply {
        put("apiUrl", apiUrl); put("liveUrl", liveUrl); put("liveLastChannel", liveLastChannel)
        put("player", player); put("scale", scale); put("autoSwitch", autoSwitch)
        put("homeRec", homeRec); put("homeSite", homeSite); put("fastSearch", fastSearch)
        put("apiHistory", org.json.JSONArray(apiHistory))
        put("debug", debug); put("configRefreshMode", configRefreshMode)
        put("configRefreshHours", configRefreshHours); put("defaultLive", defaultLive)
        put("homeMultiRow", homeMultiRow); put("searchThumb", searchThumb)
        put("historyNum", historyNum); put("historyMerge", historyMerge); put("purify", purify)
        put("speed", speed.toDouble()); put("screenDisplay", screenDisplay)
        put("introSkip", introSkip); put("outroSkip", outroSkip); put("logDisk", logDisk)
        put("wallpaper", wallpaper); put("liveShowFlags", liveShowFlags)
        put("danmuOpen", danmuOpen); put("danmuApi", danmuApi); put("danmuAlpha", danmuAlpha)
        put("danmuSize", danmuSize); put("danmuSpeed", danmuSpeed)
        put("ijkCodec", ijkCodec); put("renderType", renderType); put("edgeCache", edgeCache)
        put("subtitle", subtitle); put("dohUrl", dohUrl); put("epgUrl", epgUrl)
    }.toString()

    companion object {
        fun fromJson(json: JSONObject): AppConfig = AppConfig(
            apiUrl = json.optString("apiUrl", ""),
            liveUrl = json.optString("liveUrl", ""),
            liveLastChannel = json.optString("liveLastChannel", ""),
            player = json.optInt("player", 2),
            scale = json.optInt("scale", 0),
            autoSwitch = json.optBoolean("autoSwitch", true),
            homeRec = json.optString("homeRec", "site"),
            homeSite = json.optString("homeSite", ""),
            fastSearch = json.optBoolean("fastSearch", true),
            apiHistory = json.optJSONArray("apiHistory")?.let { arr ->
                (0 until arr.length()).mapNotNull { runCatching { arr.getString(it) }.getOrNull() }
            } ?: emptyList(),
            debug = json.optBoolean("debug", false),
            configRefreshMode = json.optInt("configRefreshMode", 2),
            configRefreshHours = json.optInt("configRefreshHours", 24),
            defaultLive = json.optBoolean("defaultLive", false),
            homeMultiRow = json.optBoolean("homeMultiRow", true),
            searchThumb = json.optBoolean("searchThumb", false),
            historyNum = json.optInt("historyNum", 0),
            historyMerge = json.optBoolean("historyMerge", false),
            purify = json.optBoolean("purify", true),
            speed = json.optDouble("speed", 1.0).toFloat(),
            screenDisplay = json.optBoolean("screenDisplay", true),
            introSkip = json.optInt("introSkip", 0),
            outroSkip = json.optInt("outroSkip", 0),
            logDisk = json.optBoolean("logDisk", true),
            wallpaper = json.optInt("wallpaper", -1),
            liveShowFlags = json.optInt("liveShowFlags", 7),
            danmuOpen = json.optBoolean("danmuOpen", true),
            danmuApi = json.optString("danmuApi", ""),
            danmuAlpha = json.optInt("danmuAlpha", 80),
            danmuSize = json.optInt("danmuSize", 100),
            danmuSpeed = json.optInt("danmuSpeed", 100),
            ijkCodec = json.optInt("ijkCodec", 1),
            renderType = json.optInt("renderType", 0),
            edgeCache = json.optBoolean("edgeCache", false),
            subtitle = json.optBoolean("subtitle", true),
            dohUrl = json.optString("dohUrl", ""),
            epgUrl = json.optString("epgUrl", ""),
        )
    }
}
