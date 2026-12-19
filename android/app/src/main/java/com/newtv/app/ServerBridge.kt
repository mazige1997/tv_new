package com.newtv.app

import android.util.Base64
import com.github.tvbox.kt.core.NativeCore
import com.github.tvbox.kt.core.net.OkHttp
import com.github.tvbox.kt.server.RemoteServer
import com.github.tvbox.kt.util.LOG
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder

/**
 * 本地代理服务的 Kotlin 能力桥。
 *
 * Rust 侧 `libtvbox_core.so` 内的 HTTP server(tvbox_core::server)通过 JNI 回调
 * 本对象的 `@JvmStatic dispatch(kind, payload)` 获取网络/平台能力。
 * 这样 core crate 保持纯 std、无 Android/OkHttp 依赖,Android 侧复用已验证的
 * OkHttp 4.9.0 与 Rust 的 M3U8 重写内核。
 *
 * payload / 返回值均为 JSON 字符串。kind:
 * - proxyDo / proxyGo:入参 params JSON,出参 FetchResult JSON
 *   `{"status":200,"mime":"...","body":"<base64>","headers":[[k,v],...]}`
 * - dnsQuery:入参域名,出参 `{"body":"<base64 dns message>"}`
 * - push:入参 url
 * - action:入参 `{"action":"...","params":{...}}`
 * - media:入参空,出参媒体信息 JSON
 */
object ServerBridge {

    private const val TAG = "ServerBridge"
    // 远程全局事件名。注意:ServerBridge 本身是 object(单例),不能再嵌套 companion object,
    // 否则 Kotlin 编译报 "companion object is not allowed in object",故常量直接置于此顶层。
    const val EVENT_REMOTE_SEARCH = "remoteSearch"
    const val EVENT_REMOTE_CONFIG = "remoteConfigChanged"

    /** Rust 工作线程回调入口。任何异常都吞掉并返回 null,避免跨 JNI 崩溃。 */
    @JvmStatic
    fun dispatch(kind: String, payload: String): String? = try {
        when (kind) {
            "proxyDo" -> proxyDo(payload)
            "proxyGo" -> proxyGo(payload)
            "dnsQuery" -> dnsQuery(payload)
            "push" -> { onPush(payload); "ok" }
            "action" -> { onAction(payload); "ok" }
            "media" -> mediaInfo()
            else -> null
        }
    } catch (t: Throwable) {
        LOG.i("$TAG dispatch[$kind] error: ${t.message}")
        null
    }

    // ------------------------------------------------------------------
    // 代理
    // ------------------------------------------------------------------

    /** spider 代理:?do=js|py|jar|direct。当前新工程已接 js/jar,py 走 SpiderNull。 */
    private fun proxyDo(payload: String): String? {
        val params = jsonToMap(payload)
        val doWhat = params["do"] ?: return null
        LOG.i("$TAG proxyDo do=$doWhat url=${params["url"]}")

        // 1) 让站点 spider 处理(js/jar),拿到 [code, mime, stream/url, headers]
        val spiderResult = SiteRepository.get().proxy(params)
        if (spiderResult != null) return normalizeProxyResult(spiderResult, params)

        // 2) spider 无结果:直连 url
        val url = params["url"] ?: return null
        return fetchDirect(decode(url), params)
    }

    /** 直播/去 BOM 代理:?go=live|bom。 */
    private fun proxyGo(payload: String): String? {
        val params = jsonToMap(payload)
        val what = params["go"] ?: return null
        val url = decode(params["url"] ?: "")
        LOG.i("$TAG proxyGo go=$what url=$url")
        return when (what) {
            "img" -> fetchDirect(url, params) // 图片代理:透传 UA/Referer 规避防盗链
            "bom" -> fetchDirect(url, params, stripBom = true)
            "live" -> {
                val type = params["type"] ?: "media"
                if (type == "m3u8") fetchAndRewriteM3u8(url, params)
                else fetchDirect(url, params)
            }
            else -> null
        }
    }

    /** 通用直连:OkHttp 抓字节并透传响应头。 */
    private fun fetchDirect(
        url: String,
        params: Map<String, String>,
        stripBom: Boolean = false
    ): String? {
        if (!url.startsWith("http", ignoreCase = true)) return null
        val request = buildRequest(url, params)
        val response = OkHttp.client().newCall(request).execute()
        return response.use { resp ->
            var bytes = resp.body?.bytes() ?: ByteArray(0)
            if (stripBom && bytes.size >= 3 &&
                bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()
            ) {
                bytes = bytes.copyOfRange(3, bytes.size)
            }
            val headers = JSONArray()
            copyHeader(resp, headers, "Content-Range")
            copyHeader(resp, headers, "Accept-Ranges")
            copyHeader(resp, headers, "Content-Length")
            copyHeader(resp, headers, "Cache-Control")
            buildFetchResult(
                resp.code,
                resp.header("Content-Type") ?: guessMime(params["type"], url),
                bytes,
                headers,
            )
        }
    }

    /** 抓 m3u8 并用 Rust 内核重写内链为本地代理地址。 */
    private fun fetchAndRewriteM3u8(url: String, params: Map<String, String>): String? {
        val request = buildRequest(url, params)
        val response = OkHttp.client().newCall(request).execute()
        return response.use { resp ->
            if (!resp.isSuccessful) return null
            var content = resp.body?.string() ?: ""
            if (content.startsWith("\uFEFF")) content = content.substring(1)
            val finalUrl = resp.request.url.toString()

            // 去广告(对齐旧 M3U8_PURIFY):开启时用 Rust m3u8 引擎剔除广告分片。
            val purify = try {
                AppPrefs.optBoolean(AppPrefs.read(com.github.tvbox.kt.KtApp.instance()), "purify", "m3u8_purify", false)
            } catch (_: Throwable) {
                false
            }
            if (purify && NativeCore.available && content.contains("#EXTM3U")) {
                // purifyM3u8 只在新包 com.newtv.core.NativeCore 提供,这里用全限定名。
                // 返回 {"content":"...","removedAds":N} JSON,需取 content 字段。
                val purifiedJson = com.newtv.core.NativeCore.purifyM3u8(finalUrl, content, "")
                if (!purifiedJson.isNullOrBlank()) {
                    try {
                        val obj = org.json.JSONObject(purifiedJson)
                        // 仅当确实是 purify 契约 JSON 时才替换,避免把 JSON 文本喂给播放器。
                        if (obj.has("content")) {
                            val purifiedContent = obj.optString("content")
                            if (purifiedContent.isNotBlank()) content = purifiedContent
                        }
                    } catch (_: Throwable) {
                        // 非 JSON(容错):老实现可能直接返回纯 m3u8 文本,原样使用。
                        if (purifiedJson.contains("#EXTM3U")) content = purifiedJson
                    }
                }
            }

            var rewritten: String? = null
            if (NativeCore.available) {
                // 用实际绑定端口（boundPort），不能用常量 serverPort：
                // 9978 被占用时 rust 会分配其他端口，硬编码常量会让重写出的代理 URL 指向错误端口，
                // 播放器加载 ts 分片全部失败。getLoadAddress() 已带 127.0.0.1:boundPort/ 尾斜杠。
                val prefix = RemoteServer.getLoadAddress() + "proxy?go=live&type="
                rewritten = NativeCore.rewriteM3u8Proxy(content, finalUrl, prefix, headerQuery(params))
            }
            val body = (rewritten ?: content).toByteArray(Charsets.UTF_8)
            buildFetchResult(200, "application/vnd.apple.mpegurl", body, JSONArray())
        }
    }

    /** 把 spider proxy 返回的 Array<Any?> 归一为 FetchResult JSON。 */
    private fun normalizeProxyResult(rs: Array<Any?>, params: Map<String, String>): String? {
        try {
            if (rs.size < 3) return null
            val code = rs[0] as? Int ?: 200
            val mime = rs[1] as? String ?: "application/octet-stream"
            val third = rs[2]
            val headers = JSONArray()
            if (rs.size >= 4 && rs[3] is Map<*, *>) {
                @Suppress("UNCHECKED_CAST")
                val map = rs[3] as Map<String, String>
                for ((k, v) in map) headers.put(JSONArray().put(k).put(v))
            }
            return when (third) {
                is java.io.InputStream -> {
                    val bytes = third.use { it.readBytes() }
                    try { third.close() } catch (_: Throwable) {}
                    buildFetchResult(code, mime, bytes, headers)
                }
                is String -> {
                    // spider 返回的是新 url → 跟随抓取
                    fetchDirect(decode(third), params)
                }
                is ByteArray -> buildFetchResult(code, mime, third, headers)
                else -> null
            }
        } catch (t: Throwable) {
            LOG.i("$TAG normalizeProxyResult error: ${t.message}")
            return null
        }
    }

    // ------------------------------------------------------------------
    // 其他能力
    // ------------------------------------------------------------------

    private fun dnsQuery(name: String): String {
        // DoH 能力在 Rust core 无依赖实现较复杂;这里返回空 DNS 消息,
        // 由上层按需接入 OkHttp DoH。保持协议结构完整。
        val obj = JSONObject()
        obj.put("body", "")
        return obj.toString()
    }

    private fun onPush(url: String) {
        // 推送 URL:对齐旧工程 PushReceiver,直接拉起播放器播放。
        LOG.i("$TAG onPush: $url")
        if (url.isBlank()) return
        try {
            val ctx = com.github.tvbox.kt.KtApp.instance()
            val intent = android.content.Intent(ctx, PlayActivity::class.java).apply {
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra(PlayActivity.EXTRA_URL, url)
                putExtra(PlayActivity.EXTRA_TITLE, "推送播放")
                putExtra(PlayActivity.EXTRA_HEADERS, "")
                putExtra(PlayActivity.EXTRA_PARSE, "0")
                putExtra(PlayActivity.EXTRA_IS_LIVE, false)
                putExtra(PlayActivity.EXTRA_ITEMS, "[]")
                putExtra(PlayActivity.EXTRA_INDEX, 0)
            }
            ctx.startActivity(intent)
        } catch (t: Throwable) {
            LOG.i("$TAG onPush start player error: ${t.message}")
        }
    }

    /**
     * 本地 Web 服务 /action 收到的遥控指令。对齐旧工程 ControlManager.DataReceiver:
     * search -> UI 层切到搜索页并搜索; api/liveApi/danmuApi/site -> 更新配置并通知UI 层刷新。
     * UI 通过 AppEventBus 的全局事件监听。
     */
    private fun onAction(payload: String) {
        try {
            val root = JSONObject(payload)
            val action = root.optString("action")
            val params = root.optJSONObject("params") ?: JSONObject()
            LOG.i("$TAG onAction: $action $params")
            val ctx = com.github.tvbox.kt.KtApp.instance()
            when (action) {
                // 远程搜索:浏览器输入关键词 -> UI 层搜索页自动开搜。
                "search" -> {
                    val word = params.optString("word", "").trim()
                    if (word.isNotEmpty()) AppEventBus.emitRemoteSearch(word)
                }
                // 点播配置地址:更新 app_config.apiUrl 并通知UI 层重新加载站点。
                "api" -> updateConfig(ctx, "apiUrl", params.optString("url", "").trim())
                // 首页站源:更新 app_config.homeSite，UI 层经全局事件切换并持久化。
                "site" -> updateConfig(ctx, "homeSite", params.optString("key", "").trim())
                // 直播源地址。
                "liveApi" -> updateConfig(ctx, "liveUrl", params.optString("url", "").trim())
                // 弹幕搜索接口。
                "danmuApi" -> updateConfig(ctx, "danmuApi", params.optString("url", "").trim())
                // 推送播放(/action do=push 形式;/push/ 路径走 onPush)。
                "push" -> {
                    val url = params.optString("url", "").trim()
                    if (url.isNotEmpty()) onPush(url)
                }
            }
        } catch (t: Throwable) {
            LOG.i("$TAG onAction error: ${t.message}")
        }
    }

    /** 更新 app_config 里的单个键,并发全局事件让UI 层重新读取配置。 */
    private fun updateConfig(ctx: android.content.Context, key: String, value: String) {
        val cfg = AppPrefs.read(ctx)
        cfg.put(key, value)
        AppPrefs.write(ctx, cfg)
        // 通知 UI:某个配置项被远程改动,请重新读取配置并按需重载数据。
        AppEventBus.emitRemoteConfig(key, value)
    }

    private fun mediaInfo(): String = try {
        SiteRepository.get().currentMediaInfo()
    } catch (_: Throwable) {
        "{}"
    }

    // ------------------------------------------------------------------
    // 工具
    // ------------------------------------------------------------------

    private fun buildFetchResult(
        status: Int,
        mime: String,
        body: ByteArray,
        headers: JSONArray,
    ): String {
        val obj = JSONObject()
        obj.put("status", status)
        obj.put("mime", mime)
        obj.put("body", Base64.encodeToString(body, Base64.NO_WRAP))
        obj.put("headers", headers)
        return obj.toString()
    }

    private fun buildRequest(url: String, params: Map<String, String>): Request {
        val b = Request.Builder().url(url)
        copyParamHeader(params, b, "ua", "User-Agent")
        copyParamHeader(params, b, "user-agent", "User-Agent")
        copyParamHeader(params, b, "referer", "Referer")
        copyParamHeader(params, b, "Referer", "Referer")
        copyParamHeader(params, b, "origin", "Origin")
        copyParamHeader(params, b, "Origin", "Origin")
        copyParamHeader(params, b, "cookie", "Cookie")
        copyParamHeader(params, b, "Cookie", "Cookie")
        copyParamHeader(params, b, "range", "Range")
        copyParamHeader(params, b, "Range", "Range")
        return b.build()
    }

    private fun copyParamHeader(
        params: Map<String, String>,
        b: Request.Builder,
        from: String,
        to: String,
    ) {
        val v = params[from]
        if (!v.isNullOrEmpty()) b.header(to, v)
    }

    private fun headerQuery(params: Map<String, String>): String {
        val sb = StringBuilder()
        appendQ(sb, params, "User-Agent", "ua")
        appendQ(sb, params, "user-agent", "ua")
        appendQ(sb, params, "Referer", "referer")
        appendQ(sb, params, "referer", "referer")
        appendQ(sb, params, "Origin", "origin")
        appendQ(sb, params, "cookie", "cookie")
        return sb.toString()
    }

    private fun appendQ(sb: StringBuilder, params: Map<String, String>, from: String, to: String) {
        if (sb.contains("&$to=")) return
        val v = params[from] ?: return
        if (v.isEmpty()) return
        sb.append('&').append(to).append('=').append(java.net.URLEncoder.encode(v, "UTF-8"))
    }

    private fun copyHeader(resp: okhttp3.Response, arr: JSONArray, key: String) {
        val v = resp.header(key)
        if (!v.isNullOrEmpty()) arr.put(JSONArray().put(key).put(v))
    }

    private fun guessMime(type: String?, url: String): String = when {
        type == "key" -> "application/octet-stream"
        url.contains(".m3u8", ignoreCase = true) -> "application/vnd.apple.mpegurl"
        url.contains(".mp4", ignoreCase = true) || url.contains(".m4s", ignoreCase = true) -> "video/mp4"
        url.contains(".aac", ignoreCase = true) -> "audio/aac"
        url.contains(".png", ignoreCase = true) -> "image/png"
        url.contains(".webp", ignoreCase = true) -> "image/webp"
        url.contains(".gif", ignoreCase = true) -> "image/gif"
        url.contains(".jpg", ignoreCase = true) || url.contains(".jpeg", ignoreCase = true) -> "image/jpeg"
        else -> "video/mp2t"
    }

    private fun decode(s: String): String = try {
        URLDecoder.decode(s, "UTF-8")
    } catch (_: Throwable) {
        s
    }

    private fun jsonToMap(json: String): MutableMap<String, String> {
        val map = LinkedHashMap<String, String>()
        try {
            val obj = JSONObject(json)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                map[k] = obj.optString(k)
            }
        } catch (_: Throwable) {}
        return map
    }
}
