package com.newtv.app

import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.util.Log
import com.lynx.jsbridge.LynxMethod
import com.lynx.jsbridge.LynxModule
import com.newtv.core.NativeCore
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL
import java.security.MessageDigest

/**
 * ReactLynx <-> Rust 桥接层。
 * JS 侧: NativeModules.TvCoreModule.md5Hex("xxx")
 * 原生侧: @LynxMethod 方法 -> NativeCore JNI -> tvbox-core crate。
 */
class TvCoreModule(context: Context) : LynxModule(context) {

    @LynxMethod
    fun getRustAvailable(): Boolean = NativeCore.available

    /**
     * 运行时设备形态:同一个 APK 在手机和电视上都用这份 UI。
     * TV 判定优先用系统 feature/uiMode,平板无触摸且大屏也按 TV 处理。
     * JS 侧据此加 form-tv / form-mobile 根 class,再结合 CSS media query 做响应式布局。
     */
    @LynxMethod
    fun getDeviceProfile(): String {
        val config = mContext.resources.configuration
        val uiMode = mContext.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
        val largeNoTouch = config.touchscreen == Configuration.TOUCHSCREEN_NOTOUCH &&
            (config.screenLayout and Configuration.SCREENLAYOUT_SIZE_MASK) >= Configuration.SCREENLAYOUT_SIZE_LARGE
        val isTv = mContext.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEVISION) ||
            uiMode?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
            largeNoTouch
        return JSONObject()
            .put("form", if (isTv) "tv" else "mobile")
            .put("isTv", isTv)
            .put("touchscreen", config.touchscreen != Configuration.TOUCHSCREEN_NOTOUCH)
            .put("widthDp", config.screenWidthDp)
            .put("heightDp", config.screenHeightDp)
            .put("density", mContext.resources.displayMetrics.density.toDouble())
            .toString()
    }

    @LynxMethod
    fun md5Hex(input: String): String {
        if (NativeCore.available) {
            NativeCore.md5Hex(input)?.let { return it }
        }
        return MessageDigest.getInstance("MD5")
            .digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }

    @LynxMethod
    fun joinUrl(parent: String, child: String): String {
        if (NativeCore.available) {
            NativeCore.joinUrl(parent, child)?.let { return it }
        }
        return try {
            URL(URL(parent), child).toString()
        } catch (_: Throwable) {
            child
        }
    }

    @LynxMethod
    fun parseLive(text: String): String = parseLiveText(text)

    /**
     * 从 URL 拉取直播源文本并解析,返回分组 JSON。
     * 直播源不能由前端跨域拉取,统一走原生 OkHttp -> Rust live::parse_to_json。
     */
    @LynxMethod
    fun fetchLive(url: String): String {
        if (url.isBlank()) return "[]"
        val text = try {
            com.github.tvbox.kt.core.net.OkHttp.string(url, 15000L)
        } catch (t: Throwable) {
            Log.w(TAG, "fetchLive failed: ${t.message}")
            ""
        }
        return parseLiveText(text)
    }

    /** 统一解析入口:Rust 优先,失败用 Kotlin 兜底(txt/m3u 基础解析)。 */
    private fun parseLiveText(text: String): String {
        if (text.isBlank()) return "[]"
        // 过滤订阅文件头部的"更新时间"伪行(migu 源首行形如 更新时间:...,http://127.0.0.1/)
        val cleaned = text.lineSequence()
            .filterNot { it.trimStart().startsWith("更新时间") }
            .joinToString("\n")
        if (NativeCore.available) {
            NativeCore.parseLive(cleaned)?.let { result ->
                if (result.isNotBlank() && result != "[]") return result
            }
        }
        return parseLiveFallback(cleaned)
    }

    /**
     * 纯 Kotlin 兜底:txt(名称,URL) / m3u 基础解析,输出与 Rust 相同的
     * [{group, channels:[{name, urls:[...]}]}] 结构。同名频道合并多线路。
     */
    private fun parseLiveFallback(text: String): String {
        val groups = LinkedHashMap<String, LinkedHashMap<String, MutableList<String>>>()
        val defaultGroup = "直播"
        val normalized = text.replace("\r\n", "\n").replace('\r', '\n')
        var currentGroup = defaultGroup
        var pendingName: String? = null
        for (raw in normalized.lines()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            if (line.contains("#genre#")) {
                currentGroup = line.substringBefore(',').trim().ifEmpty { defaultGroup }
                continue
            }
            if (line.startsWith("#EXTINF")) {
                pendingName = line.substringAfterLast(',').trim().ifEmpty { null }
                continue
            }
            if (line.startsWith("#")) continue
            val name: String
            val urlPart: String
            if (line.contains(",") && pendingName == null) {
                name = line.substringBefore(',').trim()
                urlPart = line.substringAfter(',').trim()
            } else if (pendingName != null) {
                name = pendingName ?: continue
                pendingName = null
                urlPart = line
            } else {
                continue
            }
            if (name.isEmpty() || name.startsWith("更新时间")) continue
            val channelMap = groups.getOrPut(currentGroup) { LinkedHashMap() }
            val urls = channelMap.getOrPut(name) { mutableListOf() }
            for (part in urlPart.split('#')) {
                val u = part.trim()
                if ((u.startsWith("http://") || u.startsWith("https://")) && !urls.contains(u)) {
                    urls.add(u)
                }
            }
        }
        if (groups.isEmpty()) return "[]"
        val root = JSONArray()
        for ((g, channels) in groups) {
            val gObj = JSONObject().put("group", g)
            val chArr = JSONArray()
            for ((name, urls) in channels) {
                if (urls.isEmpty()) continue
                val urlArr = JSONArray()
                urls.forEach { urlArr.put(it) }
                chArr.put(JSONObject().put("name", name).put("urls", urlArr))
            }
            if (chArr.length() > 0) gObj.put("channels", chArr)
            if (gObj.has("channels")) root.put(gObj)
        }
        return root.toString()
    }

    @LynxMethod
    fun decodeConfig(body: String, key: String?): String {
        if (NativeCore.available) {
            NativeCore.decodeConfig(body, key)?.let { return it }
        }
        // 兜底:仅处理明文 JSON,加密配置必须等 Rust 就绪
        return body.takeIf { it.trimStart().startsWith("{") } ?: ""
    }

    @LynxMethod
    fun purifyM3u8(tsUrlPre: String, content: String, adsJson: String): String {
        if (NativeCore.available) {
            NativeCore.purifyM3u8(tsUrlPre, content, adsJson)?.let { return it }
        }
        return content
    }

    @LynxMethod
    fun getAppConfig(): String {
        val prefs = mContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getString(KEY_CONFIG, "{}") ?: "{}"
    }

    @LynxMethod
    fun saveAppConfig(json: String): Boolean = try {
        JSONObject(json) // 提前校验,避免写入非法 JSON
        mContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_CONFIG, json).apply()
        true
    } catch (t: Throwable) {
        Log.w(TAG, "saveAppConfig failed", t)
        false
    }

    // ------------------------------------------------------------------
    // spider 站点数据(配置 -> 爬虫引擎 -> JSON)
    // ------------------------------------------------------------------

    /** 从订阅 URL 拉取并解码配置,返回加载出的站点数量。 */
    @LynxMethod
    fun loadSites(apiUrl: String, configKey: String?): Int =
        SiteRepository.get().loadFromUrl(apiUrl, configKey)

    /** 直接加载配置文本(明文或加密),返回站点数量。 */
    @LynxMethod
    fun loadConfigText(configText: String, configKey: String?): Int =
        SiteRepository.get().loadConfig(configText, configKey)

    /** 已加载站点是否非空。 */
    @LynxMethod
    fun hasSites(): Boolean = SiteRepository.get().hasSites()

    /** 站点列表(JSON 数组)。 */
    @LynxMethod
    fun getSites(): String = SiteRepository.get().getSites()

    /** 首页数据(JSON,原始 spider 结构)。 */
    @LynxMethod
    fun homeContent(key: String, filter: Boolean): String =
        SiteRepository.get().home(key, filter)

    /** 首页最近更新。 */
    @LynxMethod
    fun homeVideoContent(key: String): String =
        SiteRepository.get().homeVideo(key)

    /** 分类数据:extend 为 JSON 对象字符串。 */
    @LynxMethod
    fun categoryContent(key: String, tid: String, page: String, filter: Boolean, extend: String): String =
        SiteRepository.get().category(key, tid, page, filter, extend)

    /** 详情数据:ids 为 JSON 数组字符串。 */
    @LynxMethod
    fun detailContent(key: String, ids: String): String =
        SiteRepository.get().detail(key, ids)

    /** 搜索数据。 */
    @LynxMethod
    fun searchContent(key: String, keyword: String, quick: Boolean, page: String): String =
        SiteRepository.get().search(key, keyword, quick, page)

    /** 播放信息。 */
    @LynxMethod
    fun playerContent(key: String, flag: String, id: String, vipFlags: String): String =
        SiteRepository.get().player(key, flag, id, vipFlags)

    /**
     * 首屏推荐:优先取首个站点首页数据,失败回退演示数据。
     * 返回 {content, demo} 结构,便于前端判断。
     */
    @LynxMethod
    fun getRecommendList(): String {
        val repo = SiteRepository.get()
        if (repo.hasSites()) {
            val firstKey = runCatching {
                JSONArray(repo.getSites()).optJSONObject(0)?.optString("key")
            }.getOrNull()
            if (!firstKey.isNullOrBlank()) {
                val home = repo.home(firstKey, false)
                if (home.isNotBlank() && home != "{}") {
                    return JSONObject()
                        .put("demo", false)
                        .put("content", JSONObject(home))
                        .toString()
                }
            }
        }
        return JSONObject()
            .put("demo", true)
            .put("content", JSONArray().apply {
                DEMO_TITLES.forEachIndexed { index, title ->
                    put(
                        JSONObject()
                            .put("id", "demo-$index")
                            .put("title", title)
                            .put("poster", "https://picsum.photos/seed/newtv$index/190/270")
                            .put("desc", "Lynx + Rust 架构演示数据")
                            .put("year", "2026")
                            .put("score", "8.${index + 1}")
                    )
                }
            })
            .toString()
    }

    /**
     * 打开播放器。url 可为直链或 "parse:0<直链>"(spider playerContent 的 parse:0 约定)。
     * headers 为 JSON 对象字符串(可选);parse 保留 "0"/"1" 语义供后续第三方解析扩展。
     */
    @LynxMethod
    fun openPlayer(url: String, title: String) = openPlayerEx(url, title, "", "0")

    @LynxMethod
    fun openPlayerEx(url: String, title: String, headers: String, parse: String) {
        if (url.isBlank()) return
        try {
            val intent = Intent(mContext, PlayActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra(PlayActivity.EXTRA_URL, url)
                putExtra(PlayActivity.EXTRA_TITLE, title)
                putExtra(PlayActivity.EXTRA_HEADERS, headers)
                putExtra(PlayActivity.EXTRA_PARSE, parse)
            }
            mContext.startActivity(intent)
        } catch (t: Throwable) {
            Log.w(TAG, "openPlayer failed: $url", t)
        }
    }

    @LynxMethod
    fun exitApp() {
        (com.lynx.tasm.utils.ContextUtils.getActivity(mContext))?.moveTaskToBack(true)
    }

    companion object {
        private const val TAG = "TvCoreModule"
        private const val PREFS = "newtv_config"
        private const val KEY_CONFIG = "app_config"
        private val DEMO_TITLES = listOf("星际穿越", "千与千寻", "长安三万里", "沙丘", "流浪地球")
    }
}
