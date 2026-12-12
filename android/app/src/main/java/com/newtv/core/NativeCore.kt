package com.newtv.core

/**
 * Rust 原生核心 JNI 入口。符号由 rust/jni/src/lib.rs 导出,
 * 包名必须与 JNI 函数名 Java_com_newtv_core_NativeCore_* 严格对应。
 */
object NativeCore {
    val available: Boolean = try {
        System.loadLibrary("tvbox_core")
        true
    } catch (t: Throwable) {
        false
    }

    external fun md5Hex(input: String): String?
    external fun joinUrl(parent: String, child: String): String?
    external fun parseLive(text: String): String?
    external fun parseLiveSimple(text: String): String?
    external fun decodeConfig(body: String, configKey: String?): String?
    external fun extractJar(body: String): ByteArray?
    external fun purifyM3u8(tsUrlPre: String, content: String, adsJson: String): String?
    external fun rewriteM3u8Proxy(
        content: String,
        baseUrl: String,
        proxyPrefix: String,
        headerQuery: String
    ): String?
    external fun parseDanmuXml(xml: String, startPosition: Long): String?
    external fun commentJsonToXml(body: String): String?
    external fun parseDanmuSearchList(body: String): String?
    external fun parseBuiltinDanmuSearchList(body: String, baseUrl: String): String?
    external fun parseDanmuUrl(body: String): String?

    // ---- 本地代理服务(Rust HTTP server) ----
    /** 启动服务。assetsJson: {"/index.html":["mime","<base64>"]}; 返回实际监听端口,0 表示失败。 */
    external fun startServer(
        port: Int,
        writeRoot: String,
        externalRoot: String,
        assetsJson: String,
        dashB64: String,
        m3u8: String,
        bridgeClass: String
    ): Int
    external fun stopServer()
    external fun isServerRunning(): Boolean
    external fun setServerM3u8(m3u8: String)
}
