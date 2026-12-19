package com.github.tvbox.kt.server

import android.util.Base64
import com.github.tvbox.kt.KtApp
import com.github.tvbox.kt.util.LOG
import com.newtv.core.NativeCore
import org.json.JSONObject

/**
 * 本地代理服务门面。
 *
 * 服务本体由 Rust `tvbox_core::server`(纯 std TcpListener)实现,取代旧 NanoHTTPD;
 * 本对象负责:
 * - 从 assets/web/ 读取静态管理页并 base64 注入 Rust;
 * - 传入可写根目录 / 外部存储根目录;
 * - 启动/停止服务,维护端口与地址(兼容旧 9978)。
 *
 * 需要 App 能力的路由由 Rust 回调 [com.newtv.app.ServerBridge]。
 */
object RemoteServer {

    const val serverPort: Int = 9978

    private const val TAG = "RemoteServer"
    private const val BRIDGE_CLASS = "com/newtv/app/ServerBridge"
    private val ASSET_FILES = listOf(
        "/index.html" to "web/index.html",
        "/style.css" to "web/style.css",
        "/ui.css" to "web/ui.css",
        "/jquery.js" to "web/jquery.js",
        "/script.js" to "web/script.js",
        "/transfer.html" to "web/transfer.html",
    )

    @Volatile
    private var started = false

    @Volatile
    private var boundPort = serverPort

    fun isStarted(): Boolean = started && NativeCore.isServerRunning()

    fun getServerAddress(): String = "http://${localIp()}:$boundPort/"

    fun getLoadAddress(): String = "http://127.0.0.1:$boundPort/"

    /** 实际绑定的端口（可能因 9978 被占用而不同于 serverPort）。 */
    fun getBoundPort(): Int = boundPort

    /** 启动服务。返回实际端口,0 表示失败。可重复调用(幂等)。 */
    @Synchronized
    fun start(): Int {
        if (isStarted()) return boundPort
        if (!NativeCore.available) {
            LOG.i("$TAG start skipped: native unavailable")
            return 0
        }
        val app = KtApp.instance()
        val writeRoot = app.filesDir.absolutePath
        val externalRoot = app.getExternalFilesDir(null)?.absolutePath ?: app.cacheDir.absolutePath
        val assetsJson = buildAssetsJson(app.assets)
        val port = try {
            NativeCore.startServer(
                serverPort,
                writeRoot,
                externalRoot,
                assetsJson,
                "",
                "",
                BRIDGE_CLASS,
            )
        } catch (t: Throwable) {
            LOG.i("$TAG start error: ${t.message}")
            0
        }
        if (port > 0) {
            boundPort = port
            started = true
            LOG.i("$TAG started at ${getLoadAddress()}")
        }
        return port
    }

    @Synchronized
    fun stop() {
        if (!NativeCore.available) return
        try {
            NativeCore.stopServer()
        } catch (t: Throwable) {
            LOG.i("$TAG stop error: ${t.message}")
        }
        started = false
    }

    /** 更新 /proxyM3u8 返回的内容。 */
    fun setM3u8(content: String) {
        if (!NativeCore.available || !isStarted()) return
        try {
            NativeCore.setServerM3u8(content)
        } catch (_: Throwable) {}
    }

    private fun buildAssetsJson(am: android.content.res.AssetManager): String {
        val root = JSONObject()
        for ((urlPath, assetPath) in ASSET_FILES) {
            try {
                val bytes = am.open(assetPath).use { it.readBytes() }
                val entry = org.json.JSONArray()
                entry.put(mimeOf(assetPath))
                entry.put(Base64.encodeToString(bytes, Base64.NO_WRAP))
                root.put(urlPath, entry)
            } catch (t: Throwable) {
                LOG.i("$TAG load asset $assetPath error: ${t.message}")
            }
        }
        return root.toString()
    }

    private fun mimeOf(path: String): String = when {
        path.endsWith(".html") -> "text/html; charset=utf-8"
        path.endsWith(".css") -> "text/css; charset=utf-8"
        path.endsWith(".js") -> "application/x-javascript; charset=utf-8"
        path.endsWith(".ico") -> "image/x-icon"
        else -> "text/plain; charset=utf-8"
    }

    private fun localIp(): String = try {
        val en = java.net.NetworkInterface.getNetworkInterfaces()
        var found = "127.0.0.1"
        while (en != null && en.hasMoreElements()) {
            val intf = en.nextElement()
            val addrs = intf.inetAddresses
            while (addrs.hasMoreElements()) {
                val addr = addrs.nextElement()
                if (!addr.isLoopbackAddress && addr is java.net.Inet4Address && addr.isSiteLocalAddress) {
                    found = addr.hostAddress ?: found
                }
            }
        }
        found
    } catch (_: Throwable) {
        "127.0.0.1"
    }
}
