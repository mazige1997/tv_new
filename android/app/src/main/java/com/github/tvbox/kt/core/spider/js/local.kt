package com.github.tvbox.kt.core.spider.js

import android.content.Context
import androidx.annotation.Keep
import com.github.tvbox.kt.KtApp
import com.whl.quickjs.wrapper.Function

/**
 * JS 爬虫本地存储桥(local),与旧版 local 行为一致。
 * 旧版用 Hawk(内部 SharedPreferences + 加密),这里直接走同包名的
 * SharedPreferences,键名与旧版一致,保证 JS 侧 local.get/set/delete 语义不变。
 */
class local {
    private val prefs by lazy {
        KtApp.instance().getSharedPreferences("newtv_js_local", Context.MODE_PRIVATE)
    }

    private fun key(str: String?, str2: String?) = "jsRuntime_${str}_${str2}"

    @Keep
    @Function
    fun delete(str: String?, str2: String?) {
        try {
            prefs.edit().remove(key(str, str2)).apply()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    @Keep
    @Function
    fun get(str: String?, str2: String?): String? {
        return try {
            val k = key(str, str2)
            if (prefs.contains(k)) prefs.getString(k, "") else {
                prefs.edit().remove(str).apply()
                str2
            }
        } catch (e: Exception) {
            str2
        }
    }

    @Keep
    @Function
    fun set(str: String?, str2: String?, str3: String?) {
        try {
            prefs.edit().putString(key(str, str2), str3).apply()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
