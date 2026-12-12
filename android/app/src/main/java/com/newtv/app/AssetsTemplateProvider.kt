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
                appContext.assets.open(url).use { input ->
                    val out = ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    var len: Int
                    while (input.read(buffer).also { len = it } != -1) {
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
