package com.newtv.app

import android.content.Context
import org.json.JSONObject

/**
 * 全局配置存储。与 TvCoreModule 共用同一份 SharedPreferences,
 * 让 PlayActivity 等原生页面也能读取 Lynx 设置页写入的值。
 */
object AppPrefs {
    const val PREFS = "newtv_config"
    const val KEY_CONFIG = "app_config"

    fun read(context: Context): JSONObject = try {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_CONFIG, "{}") ?: "{}"
        JSONObject(raw)
    } catch (_: Throwable) {
        JSONObject()
    }

    fun write(context: Context, json: JSONObject) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_CONFIG, json.toString()).apply()
    }

    fun optInt(json: JSONObject, key: String, fallback: Int): Int = try {
        if (json.has(key)) json.getInt(key) else fallback
    } catch (_: Throwable) {
        fallback
    }

    fun optBoolean(json: JSONObject, key: String, fallback: Boolean): Boolean = try {
        if (json.has(key)) json.getBoolean(key) else fallback
    } catch (_: Throwable) {
        fallback
    }

    /** 兼容新旧两个键名:优先新键,缺失再读旧键,都没有用 fallback。 */
    fun optBoolean(json: JSONObject, newKey: String, oldKey: String, fallback: Boolean): Boolean =
        if (json.has(newKey)) optBoolean(json, newKey, fallback)
        else if (json.has(oldKey)) optBoolean(json, oldKey, fallback)
        else fallback

    fun optString(json: JSONObject, key: String, fallback: String = ""): String = try {
        if (json.has(key)) json.getString(key) else fallback
    } catch (_: Throwable) {
        fallback
    }
}
