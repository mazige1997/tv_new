package com.newtv.app

import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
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
    fun getAppConfig(): String = AppPrefs.read(mContext).toString()

    @LynxMethod
    fun saveAppConfig(json: String): Boolean = try {
        val obj = JSONObject(json) // 提前校验,避免写入非法 JSON
        AppPrefs.write(mContext, obj)
        true
    } catch (t: Throwable) {
        Log.w(TAG, "saveAppConfig failed", t)
        false
    }

    @LynxMethod
    fun showToast(message: String) {
        try {
            android.widget.Toast.makeText(mContext, message, android.widget.Toast.LENGTH_SHORT).show()
        } catch (_: Throwable) {
        }
    }

    @LynxMethod
    fun getAppVersion(): String = try {
        mContext.packageManager.getPackageInfo(mContext.packageName, 0).versionName ?: ""
    } catch (_: Throwable) {
        ""
    }

    @LynxMethod
    fun openExternalUrl(url: String) {
        if (url.isBlank()) return
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            mContext.startActivity(intent)
        } catch (t: Throwable) {
            Log.w(TAG, "openExternalUrl failed: $url", t)
        }
    }

    // ------------------------------------------------------------------
    // 设置工具:日志落盘 / 数据备份恢复 / 配置导入(对齐旧项目"缓存与工具")
    // ------------------------------------------------------------------

    /** 设置日志落盘开关并立即生效(旧 LOG_DISK)。 */
    @LynxMethod
    fun setLogDisk(enabled: Boolean) {
        com.github.tvbox.kt.util.LOG.diskEnabled = enabled
    }

    /** 诊断日志文件路径,供设置页展示/复制。 */
    @LynxMethod
    fun getLogPath(): String = try {
        com.github.tvbox.kt.util.LOG.diagPath()
    } catch (_: Throwable) {
        ""
    }

    /** 读取诊断日志末尾若干字符(最多 16KB),供设置页查看。 */
    @LynxMethod
    fun getLogContent(): String = try {
        val path = com.github.tvbox.kt.util.LOG.diagPath()
        if (path.startsWith("(")) {
            path
        } else {
            val f = java.io.File(path)
            if (!f.exists()) "(暂无日志)" else {
                val all = f.readText(Charsets.UTF_8)
                if (all.length > 16384) all.takeLast(16384) else all
            }
        }
    } catch (t: Throwable) {
        "(读取失败:${t.message})"
    }

    /**
     * 数据备份:把 SharedPreferences 全部配置序列化为 JSON 字符串返回,
     * 前端写文件(通过 /transfer 或直接展示复制)。对齐旧"数据备份"。
     */
    @LynxMethod
    fun exportData(): String = try {
        val root = JSONObject()
        val all = prefs().all
        for ((k, v) in all) root.put(k, v)
        val config = AppPrefs.read(mContext)
        val cfgObj = JSONObject()
        config.keys().forEach { cfgObj.put(it, config.get(it)) }
        root.put("app_config", cfgObj)
        root.toString()
    } catch (t: Throwable) {
        Log.w(TAG, "exportData failed", t)
        "{}"
    }

    /** 数据恢复:合并备份 JSON 到 SharedPreferences(对齐旧"数据恢复")。 */
    @LynxMethod
    fun importData(json: String): Boolean = try {
        val root = JSONObject(json)
        val editor = prefs().edit()
        root.keys().forEach { key ->
            val v = root.get(key)
            when (v) {
                is String -> editor.putString(key, v)
                is Boolean -> editor.putBoolean(key, v)
                is Int -> editor.putInt(key, v)
                is Long -> editor.putLong(key, v)
                else -> editor.putString(key, v.toString())
            }
        }
        editor.apply()
        true
    } catch (t: Throwable) {
        Log.w(TAG, "importData failed", t)
        false
    }

    /**
     * 配置本地导入:直接读本地文件文本并交给 SiteRepository 解析。
     * path 为文件路径(clan:// 由前端转换,这里接受普通文件路径或 file:// 前缀)。
     */
    @LynxMethod
    fun importConfigFile(path: String): Int {
        if (path.isBlank()) return 0
        val file = try {
            java.io.File(path.removePrefix("file://"))
        } catch (_: Throwable) {
            return 0
        }
        if (!file.exists()) return 0
        val text = try {
            file.readText(Charsets.UTF_8)
        } catch (_: Throwable) {
            return 0
        }
        return loadConfigText(text, null)
    }

    /** 只清理应用内部缓存与 spider 缓存目录,不触碰外部存储。 */
    @LynxMethod
    fun clearAppCache(): Boolean = try {
        listOf(mContext.cacheDir, java.io.File(mContext.filesDir, "spider_cache")).forEach { dir ->
            if (dir.exists()) dir.deleteRecursively()
            dir.mkdirs()
        }
        true
    } catch (t: Throwable) {
        Log.w(TAG, "clearAppCache failed", t)
        false
    }

    /** 观看历史(JSON 数组),同一 id 只保留最新一条。 */
    @LynxMethod
    fun getHistory(): String = prefs().getString(KEY_HISTORY, "[]") ?: "[]"

    @LynxMethod
    fun addHistory(json: String): Boolean = try {
        val item = JSONObject(json)
        val id = item.optString("id")
        val title = item.optString("title")
        val cfg = AppPrefs.read(mContext)
        // 历史合并(旧 HISTORY_MERGE):同一片名只保留最新一条,其余按剧集名归并。
        val merge = AppPrefs.optBoolean(cfg, "historyMerge", "history_merge", false)
        val arr = JSONArray(getHistory())
        for (i in arr.length() - 1 downTo 0) {
            val old = arr.optJSONObject(i) ?: continue
            val sameId = old.optString("id") == id
            val sameTitle = merge && title.isNotBlank() && old.optString("title") == title
            if (sameId || sameTitle) arr.remove(i)
        }
        arr.put(item)
        // 对齐旧 HISTORY_NUM:0 不限制,1=100,2=300;默认 50。
        val limit = when (AppPrefs.optInt(AppPrefs.read(mContext), "historyNum", -1)) {
            0 -> Int.MAX_VALUE
            1 -> 100
            2 -> 300
            else -> MAX_HISTORY
        }
        while (arr.length() > limit) arr.remove(0)
        prefs().edit().putString(KEY_HISTORY, arr.toString()).apply()
        true
    } catch (t: Throwable) {
        Log.w(TAG, "addHistory failed", t)
        false
    }

    @LynxMethod
    fun clearHistory(): Boolean = try {
        prefs().edit().putString(KEY_HISTORY, "[]").apply()
        true
    } catch (_: Throwable) {
        false
    }

    private fun prefs() = mContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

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
     * 首屏推荐:取首个站点首页数据。
     * 不再返回星际穿越等演示数据——未配置订阅时首页显示空态引导去设置。
     * 返回 {content, demo:false} 结构,content 为站点首页 JSON 或空对象。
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
        // 无站点/无内容:返回空,由前端展示"去设置配置订阅地址"引导。
        return JSONObject()
            .put("demo", false)
            .put("content", JSONObject())
            .toString()
    }

    /**
     * 打开播放器。url 可为直链或 "parse:0<直链>"(spider playerContent 的 parse:0 约定)。
     * headers 为 JSON 对象字符串(可选);parse 保留 "0"/"1" 语义供后续第三方解析扩展。
     */
    @LynxMethod
    fun openPlayer(url: String, title: String) =
        openPlayerEx(url, title, "", "0", false, "[]")

    /**
     * isLive=true 时 PlayActivity 在触屏设备进入传感器横屏 + 沉浸式全屏;
     * urlsJson 为该频道的全部线路,配合设置里的自动换线使用。
     */
    @LynxMethod
    fun openPlayerEx(
        url: String,
        title: String,
        headers: String,
        parse: String,
        isLive: Boolean,
        urlsJson: String
    ) {
        openPlayerWithList(url, title, headers, parse, isLive, urlsJson, "[]", 0, "", "", "[]")
    }

    /**
     * 带播放列表的播放入口(对齐旧工程上/下集、直播切台)。
     * itemsJson:
     *  - 点播 [{name,url}]  url 为原始 epUrl,切集时由 PlayActivity 走 spider.playerContent 解析
     *  - 直播 [{name,urls:[...]}] 每项一台,urls 为该台多线路
     * index 为当前项;siteKey/flag/vipFlagsJson 供点播切集解析。
     */
    @LynxMethod
    fun openPlayerWithList(
        url: String,
        title: String,
        headers: String,
        parse: String,
        isLive: Boolean,
        urlsJson: String,
        itemsJson: String,
        index: Int,
        siteKey: String,
        flag: String,
        vipFlagsJson: String
    ) {
        if (url.isBlank() && itemsJson.isBlank()) return
        try {
            val intent = Intent(mContext, PlayActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra(PlayActivity.EXTRA_URL, url)
                putExtra(PlayActivity.EXTRA_TITLE, title)
                putExtra(PlayActivity.EXTRA_HEADERS, headers)
                putExtra(PlayActivity.EXTRA_PARSE, parse)
                putExtra(PlayActivity.EXTRA_IS_LIVE, isLive)
                putExtra(PlayActivity.EXTRA_URLS, urlsJson)
                putExtra(PlayActivity.EXTRA_ITEMS, itemsJson)
                putExtra(PlayActivity.EXTRA_INDEX, index)
                putExtra(PlayActivity.EXTRA_SITE_KEY, siteKey)
                putExtra(PlayActivity.EXTRA_FLAG, flag)
                putExtra(PlayActivity.EXTRA_VIP_FLAGS, vipFlagsJson)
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

    /**
     * 图片代理:把海报 URL 转成本地 Rust server 的代理地址,带浏览器 UA 规避防盗链。
     * 与旧工程 ImgUtil 走 OkHttp + UA 的行为一致。非 http 地址(本地资源/data URI)原样返回。
     */
    @LynxMethod
    fun imageUrl(url: String): String {
        if (!url.startsWith("http", ignoreCase = true)) return url
        if (!NativeCore.available || !com.github.tvbox.kt.server.RemoteServer.isStarted()) return url
        val base = com.github.tvbox.kt.server.RemoteServer.getLoadAddress()
        val encoded = java.net.URLEncoder.encode(url, "UTF-8")
        val ua = java.net.URLEncoder.encode(com.github.tvbox.kt.util.UA.randomOne(), "UTF-8")
        return "${base}proxy?go=img&url=$encoded&ua=$ua"
    }

    @LynxMethod
    fun copyText(text: String) {
        try {
            val cm = mContext.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            cm.setPrimaryClip(android.content.ClipData.newPlainText("newtv", text))
        } catch (t: Throwable) {
            Log.w(TAG, "copyText failed", t)
        }
    }

    // ---- 收藏(对齐旧工程 RoomDataManger 的收藏夹) ----

    @LynxMethod
    fun getFavorites(): String = prefs().getString(KEY_FAVORITES, "[]") ?: "[]"

    @LynxMethod
    fun toggleFavorite(json: String): Boolean = try {
        val item = JSONObject(json)
        val id = item.optString("id")
        val arr = JSONArray(getFavorites())
        var removed = false
        for (i in arr.length() - 1 downTo 0) {
            if (arr.optJSONObject(i)?.optString("id") == id) {
                arr.remove(i)
                removed = true
            }
        }
        if (!removed) arr.put(item)
        prefs().edit().putString(KEY_FAVORITES, arr.toString()).apply()
        true
    } catch (t: Throwable) {
        Log.w(TAG, "toggleFavorite failed", t)
        false
    }

    @LynxMethod
    fun isFavorite(id: String): Boolean {
        val arr = try { JSONArray(getFavorites()) } catch (_: Throwable) { return false }
        for (i in 0 until arr.length()) {
            if (arr.optJSONObject(i)?.optString("id") == id) return true
        }
        return false
    }

    @LynxMethod
    fun clearFavorites(): Boolean = try {
        prefs().edit().putString(KEY_FAVORITES, "[]").apply()
        true
    } catch (_: Throwable) {
        false
    }

    // ---- 传输(对齐旧工程 TransferActivity:浏览器访问本地服务上传文件) ----

    /** 传输页地址:手机/电脑浏览器访问此地址即可上传文件到设备。 */
    @LynxMethod
    fun getTransferAddress(): String {
        val base = com.github.tvbox.kt.server.RemoteServer.getServerAddress()
        return base + "transfer.html"
    }

    /** 推送地址前缀:手机浏览器访问 "前缀 + 编码后的播放URL" 即可推送到本机播放。 */
    @LynxMethod
    fun getPushAddressPrefix(): String =
        com.github.tvbox.kt.server.RemoteServer.getServerAddress() + "push/"

    /** 传输服务是否已启动;未启动时前端提示。 */
    @LynxMethod
    fun isTransferServerRunning(): Boolean =
        com.github.tvbox.kt.server.RemoteServer.isStarted()

    /** 已上传文件列表:[{name,size}]。目录与 Rust transfer_dir 一致。 */
    @LynxMethod
    fun getTransferFiles(): String {
        val arr = JSONArray()
        try {
            val dir = java.io.File(mContext.filesDir, "TVBox/Transfer")
            val files = dir.listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() }
            files?.forEach { f ->
                val obj = JSONObject()
                obj.put("name", f.name)
                obj.put("size", f.length())
                arr.put(obj)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "getTransferFiles failed", t)
        }
        return arr.toString()
    }

    /** 删除一个已上传文件,返回是否成功。 */
    @LynxMethod
    fun deleteTransferFile(name: String): Boolean = try {
        // 防目录穿越:只允许简单文件名。
        if (name.isBlank() || name.contains("/") || name.contains("\\") || name == "..") false
        else java.io.File(mContext.filesDir, "TVBox/Transfer/$name").let { it.isFile && it.delete() }
    } catch (_: Throwable) {
        false
    }

    // ---- 快速搜索历史词 ----

    @LynxMethod
    fun getSearchWords(): String = prefs().getString(KEY_SEARCH_WORDS, "[]") ?: "[]"

    @LynxMethod
    fun addSearchWord(word: String) {
        if (word.isBlank()) return
        try {
            val arr = JSONArray(getSearchWords())
            val words = (0 until arr.length()).map { arr.optString(it) }.toMutableList()
            words.remove(word)
            words.add(0, word)
            val trimmed = words.take(MAX_SEARCH_WORDS)
            prefs().edit().putString(KEY_SEARCH_WORDS, JSONArray(trimmed).toString()).apply()
        } catch (t: Throwable) {
            Log.w(TAG, "addSearchWord failed", t)
        }
    }

    @LynxMethod
    fun clearSearchWords() {
        prefs().edit().putString(KEY_SEARCH_WORDS, "[]").apply()
    }

    // ---- 安全 DNS(DoH) ----

    /** 注入 DoH 服务地址到网络层;传空恢复系统 DNS。设置保存/启动时调用。 */
    @LynxMethod
    fun setDohUrl(url: String) {
        try {
            com.github.tvbox.kt.util.OkGoHelper.setDohUrl(url)
        } catch (t: Throwable) {
            Log.w(TAG, "setDohUrl failed", t)
        }
    }

    /** DoH 服务列表:[{name,url}],供设置页展示。 */
    @LynxMethod
    fun getDohProviders(): String {
        val arr = JSONArray()
        com.github.tvbox.kt.util.OkGoHelper.DOH_PROVIDERS.forEach { (name, url) ->
            arr.put(JSONObject().put("name", name).put("url", url))
        }
        return arr.toString()
    }

    companion object {
        private const val TAG = "TvCoreModule"
        private const val PREFS = "newtv_config"
        private const val KEY_CONFIG = "app_config"
        private const val KEY_HISTORY = "watch_history"
        private const val KEY_FAVORITES = "favorites"
        private const val KEY_SEARCH_WORDS = "search_words"
        private const val MAX_HISTORY = 50
        private const val MAX_SEARCH_WORDS = 30
    }
}
