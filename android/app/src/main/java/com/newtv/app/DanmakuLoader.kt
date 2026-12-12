package com.newtv.app

import android.os.Handler
import android.os.Looper
import com.newtv.core.NativeCore
import java.net.URLEncoder
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * 弹幕加载器:把旧项目 DanmakuApi 的搜索/加载链路搬到 Kotlin + Rust。
 * - 配置 danmuApi 为空 -> 用内置接口 search/episodes 搜索;
 * - danmuApi 含 {name}/{episode} -> 占位替换后请求;
 * - danmuApi 以 /danmaku 结尾 -> 作为搜索接口,按 name POST;
 * - 其它 -> 视作弹幕直链/自定义查询接口,用 parseDanmuUrl 提取 xml 地址。
 * 解析统一走 Rust core(commentJsonToXml / parseDanmuXml),避免引入弹幕引擎依赖。
 */
object DanmakuLoader {

    private const val BUILTIN_API = "https://logvardanmu.konfan.cn/87654321"
    private val executor = Executors.newCachedThreadPool { r ->
        Thread(r, "danmu-load").apply { isDaemon = true }
    }
    private val mainHandler = Handler(Looper.getMainLooper())
    private val seq = AtomicInteger()

    interface Callback {
        /** 返回可直接喂给 DanmakuView.load 的 [{p,t}] JSON。 */
        fun onXml(xml: String)
        fun onFailed(reason: String)
    }

    fun load(api: String, title: String, episode: String, callback: Callback) {
        val mySeq = seq.incrementAndGet()
        executor.execute {
            try {
                val xml = loadSync(api, title, episode, mySeq)
                if (!isCurrent(mySeq)) return@execute
                if (xml.isNullOrBlank()) {
                    mainHandler.post { callback.onFailed("未找到弹幕") }
                } else {
                    mainHandler.post { callback.onXml(xml) }
                }
            } catch (t: Throwable) {
                if (!isCurrent(mySeq)) return@execute
                mainHandler.post { callback.onFailed(t.message ?: "弹幕加载失败") }
            }
        }
    }

    fun cancel() {
        seq.incrementAndGet()
    }

    private fun isCurrent(mySeq: Int) = seq.get() == mySeq

    private fun loadSync(api: String, title: String, episode: String, mySeq: Int): String? {
        val cfg = api.trim().ifBlank { BUILTIN_API }
        val http = com.github.tvbox.kt.core.net.OkHttp

        // 内置接口:GET {base}/api/v2/search/episodes?anime=标题&episode=集数
        if (cfg == BUILTIN_API || cfg.trimEnd('/').endsWith("/danmaku") || cfg.contains("/87654321")) {
            val base = cfg.trimEnd('/').removeSuffix("/87654321")
            val url = base + "/api/v2/search/episodes?anime=" + enc(title) +
                (if (episode.isBlank()) "" else "&episode=" + enc(episode))
            val body = http.string(url, 12000L)
            if (!isCurrent(mySeq)) return null
            if (body.isBlank()) return null
            val list = NativeCore.parseBuiltinDanmuSearchList(body, base) ?: "[]"
            val arr = org.json.JSONArray(list)
            if (arr.length() == 0) return null
            val first = arr.optJSONObject(0) ?: return null
            val innerUrl = first.optString("url")
            if (innerUrl.isBlank()) return null
            val commentBody = http.string(innerUrl, 12000L)
            if (!isCurrent(mySeq)) return null
            // 内置接口返回 comment JSON -> 转 XML。
            val xml = NativeCore.commentJsonToXml(commentBody)
            return if (xml.isNullOrBlank()) commentBody.takeIf { it.trimStart().startsWith("<") } else xml
        }

        // 占位符接口:{name}/{episode}
        if (cfg.contains("{name}") || cfg.contains("{episode}")) {
            val url = cfg.replace("{name}", enc(title)).replace("{episode}", enc(episode))
            val body = http.string(url, 12000L)
            if (!isCurrent(mySeq)) return null
            return extractXml(http, body, mySeq)
        }

        // 自定义接口:POST name/episode,或直接是 xml 直链。
        if (cfg.startsWith("http") && (cfg.contains(".xml", true) || cfg.contains("comment", true))) {
            val body = http.string(cfg, 12000L)
            if (!isCurrent(mySeq)) return null
            return body.takeIf { it.trimStart().startsWith("<") }
        }
        val params = HashMap<String, String>()
        params["name"] = title
        params["episode"] = episode
        val body = try {
            http.newCall(cfg, http.toBody(params), "danmaku-load").execute().use {
                it.body?.string() ?: ""
            }
        } catch (_: Throwable) {
            ""
        }
        if (!isCurrent(mySeq)) return null
        return extractXml(http, body, mySeq)
    }

    /** 响应可能是 XML 直文、JSON(含 url)、JSON 数组,统一取出 XML。 */
    private fun extractXml(http: com.github.tvbox.kt.core.net.OkHttp, body: String, mySeq: Int): String? {
        if (body.isBlank()) return null
        val trimmed = body.trimStart()
        if (trimmed.startsWith("<")) return body
        val url = NativeCore.parseDanmuUrl(body) ?: ""
        if (url.isBlank()) return null
        val xml = http.string(url, 12000L)
        if (!isCurrent(mySeq)) return null
        // comment JSON 直链也兼容。
        if (xml.trimStart().startsWith("<")) return xml
        val converted = NativeCore.commentJsonToXml(xml)
        return if (converted.isNullOrBlank()) null else converted
    }

    private fun enc(text: String): String = try {
        URLEncoder.encode(text, "UTF-8")
    } catch (_: Throwable) {
        text
    }
}
