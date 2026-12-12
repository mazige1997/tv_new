package com.github.tvbox.kt

import android.app.Activity
import android.app.Application

/**
 * 爬虫引擎依赖的 Application 单例入口。
 *
 * 新工程的 TvApplication 继承此类,使从旧工程复用的爬虫引擎(FileUtils/JsLoader/
 * JarLoader/SpiderApi 等)无需改动即可通过 KtApp.instance() 取得 Context、
 * cacheDir、filesDir、assets 等,保持已验证逻辑零改动。
 */
abstract class KtApp : Application() {

    override fun onCreate() {
        super.onCreate()
        instanceRef = this
    }

    /**
     * 爬虫引擎(SpiderApi.getScreenOrientation)取当前 Activity。
     * 新 app 为 Lynx 单 Activity 宿主,未维护 Activity 栈,返回 null;
     * 调用方已有 `?: KtApp.instance()` 兜底,用 Application context 读配置。
     * 若后续需要精确屏幕方向,可由宿主注册 ActivityLifecycleCallbacks 覆盖此方法。
     */
    open fun getCurrentActivity(): Activity? = null

    companion object {
        @Volatile
        private var instanceRef: KtApp? = null

        @JvmStatic
        fun instance(): KtApp =
            instanceRef ?: throw IllegalStateException("KtApp 尚未初始化")

        /** 供测试/预览注入;真实运行由 TvApplication.onCreate 自动设置。 */
        @JvmStatic
        fun setInstanceForTest(app: KtApp) {
            instanceRef = app
        }
    }
}
