package com.github.tvbox.kt.core

/**
 * 旧包名 NativeCore 的薄适配:委托到新工程 [com.newtv.core.NativeCore]。
 *
 * 从旧工程复制的爬虫引擎(MD5/HtmlParser 等)按原包名调用 NativeCore,
 * 这里保持旧包名与相同 API,内部转发到新包名下、JNI 符号已改为
 * Java_com_newtv_core_NativeCore_* 的实现,避免改动引擎源码。
 */
object NativeCore {
    val available: Boolean get() = com.newtv.core.NativeCore.available

    fun md5Hex(input: String): String =
        com.newtv.core.NativeCore.md5Hex(input) ?: md5Fallback(input)

    fun joinUrl(parent: String, child: String): String =
        com.newtv.core.NativeCore.joinUrl(parent, child) ?: child

    /** M3U8 代理内联重写:转发到新 JNI 入口,失败返回 null 由调用方回退原文。 */
    fun rewriteM3u8Proxy(
        content: String,
        baseUrl: String,
        proxyPrefix: String,
        headerQuery: String
    ): String? = try {
        com.newtv.core.NativeCore.rewriteM3u8Proxy(content, baseUrl, proxyPrefix, headerQuery)
    } catch (_: Throwable) {
        null
    }

    private fun md5Fallback(input: String): String = try {
        java.security.MessageDigest.getInstance("MD5")
            .digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    } catch (_: Throwable) {
        ""
    }
}
