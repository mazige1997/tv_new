package com.newtv.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.github.tvbox.kt.core.net.OkHttp
import com.lynx.tasm.provider.AbsTemplateProvider
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.Executors

/**
 * ReactLynx bundle provider with live-dev support.
 *
 * 发布模式(默认):与旧 AssetsTemplateProvider 一致,优先外部 override 文件,否则读 assets。
 * 开发模式:外部 files 目录存在 [DEV_SERVER_FILE](内容如
 *   http://192.168.6.164:3000/main.lynx.bundle)时,改为 HTTP 拉取 dev server 的 bundle。
 *   MainActivity 定时用 HEAD 比对 ETag,变化即重新 loadTemplate,实现"改 TSX/CSS 即时看效果"。
 *
 * 关键点:用的是本 App 自己的宿主,TvCoreModule(spider/Rust/播放器)全部在位,
 * 因此数据链路页面也能预览,这是官方 Explorer 沙盒做不到的。
 *
 * 外部文件随时可增删,不需重编 APK:
 *   开启:adb shell "echo -n 'http://<PC-IP>:3000/main.lynx.bundle' > /sdcard/Android/data/com.newtv.app/files/dev_server.txt"
 *   关闭:adb shell rm /sdcard/Android/data/com.newtv.app/files/dev_server.txt
 */
class DevTemplateProvider(context: Context) : AbsTemplateProvider() {
    private val appContext = context.applicationContext
    private val executor = Executors.newCachedThreadPool()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val http = OkHttp.client(5000)

    /** 上次成功加载到 LynxView 的 bundle 的 ETag;仅由 loadTemplate 成功分支更新。 */
    @Volatile private var cachedEtag: String? = null

    /** dev server bundle URL;null 表示发布模式。每次读取,支持运行时改配置。 */
    fun devServerUrl(): String? = try {
        val f = File(appContext.getExternalFilesDir(null), DEV_SERVER_FILE)
        if (!f.exists()) null else {
            val s = f.readText().trim()
            if (s.startsWith("http") && s.contains("://")) s else null
        }
    } catch (t: Throwable) {
        Log.w(TAG, "read $DEV_SERVER_FILE failed", t)
        null
    }

    fun isDevMode(): Boolean = devServerUrl() != null

    override fun loadTemplate(url: String, callback: Callback) {
        executor.execute {
            val devUrl = devServerUrl()
            if (devUrl != null) {
                try {
                    val req = Request.Builder().url(devUrl).build()
                    http.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful && resp.body != null) {
                            val bytes = resp.body!!.bytes()
                            cachedEtag = resp.header("ETag")
                            Log.i(TAG, "dev bundle loaded: $devUrl etag=$cachedEtag size=${bytes.size}")
                            callback.onSuccess(bytes)
                            return@execute
                        }
                        Log.w(TAG, "dev fetch HTTP ${resp.code}, fallback to local")
                    }
                } catch (t: Throwable) {
                    Log.w(TAG, "dev fetch failed, fallback to local: ${t.message}")
                }
            }
            loadLocal(url, callback)
        }
    }

    /**
     * HEAD 比对 ETag,变化返回 true。只检测,不更新 cachedEtag——
     * 由成功 loadTemplate 负责更新,避免 reload 失败后丢失重试机会。
     * 结果通过 [onResult] 回到主线程。
     */
    fun checkForUpdateAsync(onResult: (Boolean) -> Unit) {
        executor.execute {
            val changed = checkForUpdate()
            mainHandler.post { onResult(changed) }
        }
    }

    private fun checkForUpdate(): Boolean {
        val devUrl = devServerUrl() ?: return false
        return try {
            val req = Request.Builder().url(devUrl).head().build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    Log.w(TAG, "check HEAD HTTP ${resp.code}")
                    return false
                }
                val etag = resp.header("ETag")
                val changed = etag != null && etag != cachedEtag
                if (changed) Log.i(TAG, "dev bundle changed: $cachedEtag -> $etag")
                changed
            }
        } catch (t: Throwable) {
            Log.w(TAG, "checkForUpdate failed: ${t.message}")
            false
        }
    }

    /** 发布模式的加载逻辑:外部 override -> assets,与旧 AssetsTemplateProvider 一致。 */
    private fun loadLocal(url: String, callback: Callback) {
        try {
            val externalDir = appContext.getExternalFilesDir(null)
            val override = if (externalDir != null) File(externalDir, url) else null
            val input = if (override != null && override.exists() && override.length() > 0) {
                Log.i(TAG, "loadTemplate override: ${override.absolutePath}")
                override.inputStream()
            } else {
                appContext.assets.open(url)
            }
            input.use {
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var len: Int
                while (it.read(buffer).also { len = it } != -1) {
                    out.write(buffer, 0, len)
                }
                callback.onSuccess(out.toByteArray())
            }
        } catch (t: Throwable) {
            Log.e(TAG, "loadTemplate failed: $url", t)
            callback.onFailed(t.message ?: "asset not found")
        }
    }

    companion object {
        private const val TAG = "DevTemplateProvider"
        const val DEV_SERVER_FILE = "dev_server.txt"
        const val POLL_INTERVAL_MS = 1500L
        const val BUNDLE_URL = "main.lynx.bundle"
    }
}
