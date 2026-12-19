package com.newtv.app

import com.github.catvod.crawler.Spider
import com.github.catvod.crawler.SpiderNull
import com.github.tvbox.kt.bean.SourceBean
import com.github.tvbox.kt.core.net.OkHttp
import com.github.tvbox.kt.core.spider.JarLoader
import com.github.tvbox.kt.core.spider.JsLoader
import com.github.tvbox.kt.util.LOG
import com.google.gson.Gson
import com.google.gson.JsonObject
import org.json.JSONArray
import org.json.JSONObject

/**
 * spider 站点数据门面。
 *
 * 职责:配置加载/解码 -> sites 解析 -> Spider 工厂 -> home/category/detail/search/play。
 * 所有对外方法返回 JSON 字符串,由 TvCoreModule 门面提供给 Compose UI。
 *
 * 设计约束:
 * - 复用旧工程已验证的 JsLoader/JarLoader(JNI QuickJS + DexClassLoader),引擎零改动;
 * - 配置解码优先走 Rust(NativCore.decodeConfig),不可用时仅接受明文 JSON;
 * - 站点 spider 实例由 loader 内部缓存,这里只维护 key -> SourceBean 映射;
 * - 任何异常都返回结构完整的空 JSON,避免 JS 侧 JSON.parse 崩溃。
 */
class SiteRepository private constructor() {

    private val gson = Gson()
    private val jsLoader = JsLoader()
    private val jarLoader = JarLoader()
    private val sources = LinkedHashMap<String, SourceBean>()
    private var spiderConfig = "" // 配置顶层 spider 字段,部分站点 spider 逻辑依赖

    /** 当前配置是否已加载出有效站点 */
    fun hasSites(): Boolean = sources.isNotEmpty()

    /**
     * 从配置文本加载站点。configText 可为明文 JSON 或加密串(由 Rust 解码)。
     * configKey 为解码密钥(可空)。返回站点数量。
     */
    fun loadConfig(configText: String, configKey: String?): Int {
        synchronized(this) {
            if (configText.isBlank()) return 0
            val json = decodeConfig(configText, configKey)
            if (json.isBlank()) return 0
            // 先解析到临时容器，成功后再原子替换。避免坏配置清空已加载的有效站点。
            val parsed = LinkedHashMap<String, SourceBean>()
            var parsedSpider = ""
            try {
                val root = gson.fromJson(json, JsonObject::class.java) ?: return 0
                if (root.has("spider") && root.get("spider").isJsonPrimitive) {
                    parsedSpider = root.get("spider").asString
                }
                val sites = root.getAsJsonArray("sites") ?: return 0
                for (element in sites) {
                    if (!element.isJsonObject) continue
                    val bean = parseSite(element.asJsonObject) ?: continue
                    if (bean.key.isBlank() || bean.api.isBlank()) continue
                    parsed[bean.key] = bean
                }
                if (parsed.isEmpty()) return 0
            } catch (t: Throwable) {
                LOG.i("SiteRepository parseConfig error: ${t.message}")
                return 0
            }
            // 解析成功：原子替换（保留旧站点直到新数据就绪）。
            sources.clear()
            sources.putAll(parsed)
            spiderConfig = parsedSpider
            LOG.i("SiteRepository loaded sites=${parsed.size}")
            return parsed.size
        }
    }

    /** 从 URL 拉取配置文本并加载(返回站点数)。apiUrl 也可以是本地 JSON 文本。 */
    fun loadFromUrl(apiUrl: String, configKey: String?): Int {
        if (apiUrl.isBlank()) return 0
        val text = if (apiUrl.trimStart().startsWith("{") || apiUrl.trimStart().startsWith("[")) {
            apiUrl
        } else {
            try {
                OkHttp.string(apiUrl) ?: ""
            } catch (t: Throwable) {
                LOG.i("SiteRepository fetchConfig error: ${t.message}")
                ""
            }
        }
        return loadConfig(text, configKey)
    }

    /** 站点列表(JSON 数组):key/name/type/searchable/filterable/changeable */
    fun getSites(): String = JSONArray().apply {
        for ((key, bean) in sources) {
            put(
                JSONObject()
                    .put("key", key)
                    .put("name", bean.name.ifBlank { key })
                    .put("type", bean.type)
                    .put("searchable", bean.searchable)
                    .put("filterable", bean.filterable)
                    .put("changeable", bean.changeable)
                    .put("categories", JSONArray(bean.categories ?: emptyList<String>()))
            )
        }
    }.toString()

    fun home(key: String, filter: Boolean): String = safeCall(key) { sp ->
        sp.homeContent(filter)
    }

    fun homeVideo(key: String): String = safeCall(key) { sp ->
        sp.homeVideoContent()
    }

    fun category(
        key: String,
        tid: String,
        page: String,
        filter: Boolean,
        extendJson: String
    ): String = safeCall(key) { sp ->
        sp.categoryContent(tid, page, filter, parseExtend(extendJson))
    }

    fun detail(key: String, idsJson: String): String = safeCall(key) { sp ->
        sp.detailContent(parseStringList(idsJson))
    }

    fun search(key: String, keyword: String, quick: Boolean, page: String): String =
        safeCall(key) { sp ->
            sp.searchContent(keyword, quick, page)
        }

    fun player(key: String, flag: String, id: String, vipFlagsJson: String): String =
        safeCall(key) { sp ->
            sp.playerContent(flag, id, parseStringList(vipFlagsJson))
        }

    /**
     * 爬虫代理(供 ServerBridge 的 ?do=js/jar 调用)。
     * 与旧 ApiConfig.proxyLocal 一致:siteKey 指定站点时先走该站 spider.proxy,
     * 再依次尝试 jar/js loader 的 proxyInvoke。
     */
    fun proxy(params: Map<String, String>): Array<Any?>? {
        val siteKey = params["siteKey"]
        if (!siteKey.isNullOrBlank()) {
            val spider = try { getSpider(siteKey) } catch (_: Throwable) { null }
            if (spider != null) {
                try {
                    val r = spider.proxy(params)
                    if (r != null) return r
                } catch (t: Throwable) {
                    LOG.i("SiteRepository proxy[$siteKey] error: ${t.message}")
                }
            }
        }
        val doWhat = params["do"]
        val r = when (doWhat) {
            "js" -> jsLoader.proxyInvoke(params)
            else -> jarLoader.proxyInvoke(params)
        }
        return r
    }

    /** 当前媒体信息占位:新工程暂无播放 Fragment 暴露信息,返回空对象。 */
    fun currentMediaInfo(): String = "{}"

    // ------------------------------------------------------------------
    // 内部
    // ------------------------------------------------------------------

    /** 统一异常边界:spider 抛错/返回空时给出结构完整的空结果。 */
    private inline fun safeCall(key: String, block: (Spider) -> String?): String {
        val spider = getSpider(key) ?: return "{}"
        return try {
            val result = block(spider)
            if (result.isNullOrBlank()) "{}" else result
        } catch (t: Throwable) {
            LOG.i("SiteRepository call[$key] error: ${t.message}")
            "{}"
        }
    }

    /** spider 工厂:与旧 ApiConfig.getCSP 分支一致(js -> JsLoader, 其余 -> JarLoader)。 */
    private fun getSpider(key: String): Spider? {
        val bean = sources[key] ?: return null
        return try {
            when {
                bean.api.endsWith(".js", ignoreCase = true) || bean.api.contains(".js?") ->
                    jsLoader.getSpider(bean.key, bean.api, bean.ext, bean.jar)
                bean.api.contains(".py", ignoreCase = true) ->
                    SpiderNull() // Python 爬虫引擎未纳入本次接入
                else ->
                    jarLoader.getSpider(bean.key, bean.api, bean.ext, bean.jar)
            }
        } catch (t: Throwable) {
            LOG.i("SiteRepository getSpider[$key] error: ${t.message}")
            SpiderNull()
        }
    }

    private fun decodeConfig(text: String, key: String?): String {
        if (com.newtv.core.NativeCore.available) {
            com.newtv.core.NativeCore.decodeConfig(text, key)?.let { decoded ->
                if (decoded.isNotBlank() && decoded.trimStart().startsWith("{")) return decoded
            }
        }
        // 兜底:Rust 不可用/解码失败时仅接受明文 JSON
        return text.takeIf { it.trimStart().startsWith("{") } ?: ""
    }

    private fun parseSite(obj: JsonObject): SourceBean? = try {
        SourceBean().apply {
            key = optString(obj, "key")
            name = optString(obj, "name", key)
            type = optInt(obj, "type", -1)
            api = optString(obj, "api")
            searchable = optInt(obj, "searchable", 1)
            quickSearch = optInt(obj, "quickSearch", 1)
            changeable = optInt(obj, "changeable", 1)
            filterable = if (key.startsWith("py_")) 1 else optInt(obj, "filterable", 1)
            playerUrl = optString(obj, "playUrl")
            ext = optString(obj, "ext")
            jar = optString(obj, "jar")
            playerType = optInt(obj, "playerType", -1)
            timeout = optInt(obj, "timeout", 0)
            clickSelector = optString(obj, "click")
            style = optString(obj, "style")
            val cats = obj.get("categories")
            if (cats != null && cats.isJsonArray) {
                categories = ArrayList<String>().apply {
                    for (c in cats.asJsonArray) if (c.isJsonPrimitive) add(c.asString)
                }
            }
        }
    } catch (t: Throwable) {
        LOG.i("SiteRepository parseSite error: ${t.message}")
        null
    }

    private fun optString(obj: JsonObject, name: String, fallback: String = ""): String =
        if (obj.has(name) && obj.get(name).isJsonPrimitive) obj.get(name).asString else fallback

    private fun optInt(obj: JsonObject, name: String, fallback: Int): Int =
        try {
            if (obj.has(name) && obj.get(name).isJsonPrimitive) obj.get(name).asInt else fallback
        } catch (_: Throwable) {
            fallback
        }

    private fun parseExtend(json: String): HashMap<String, String>? {
        if (json.isBlank()) return null
        return try {
            HashMap<String, String>().apply {
                JSONObject(json).keys().forEach { key -> put(key, JSONObject(json).getString(key)) }
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun parseStringList(json: String): List<String>? {
        if (json.isBlank()) return null
        return try {
            val arr = JSONArray(json)
            ArrayList<String>().apply {
                for (i in 0 until arr.length()) add(arr.optString(i))
            }
        } catch (_: Throwable) {
            null
        }
    }

    companion object {
        @Volatile
        private var instance: SiteRepository? = null

        @JvmStatic
        fun get(): SiteRepository = instance ?: synchronized(this) {
            instance ?: SiteRepository().also { instance = it }
        }
    }
}
