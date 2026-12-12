package com.newtv.app

import android.content.Context
import android.util.Log
import com.lynx.tasm.provider.AbsTemplateProvider
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors

/** 从 assets 读取 ReactLynx 产出的 main.lynx.bundle。 */
class AssetsTemplateProvider(context: Context) : AbsTemplateProvider() {
    private val appContext = context.applicationContext
    private val executor = Executors.newCachedThreadPool()

    override fun loadTemplate(url: String, callback: Callback) {
        executor.execute {
            try {
                // 调试热替换:若应用外部文件目录存在同名 bundle,优先加载,
                // 便于 adb push 新 bundle 即时验证 UI,无需重编 APK;
                // 正常发布时该文件不存在,自动回退到 assets。
                val externalDir = appContext.getExternalFilesDir(null)
                val override = if (externalDir != null) java.io.File(externalDir, url) else null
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
    }

    companion object {
        private const val TAG = "AssetsTemplateProvider"
    }
}
