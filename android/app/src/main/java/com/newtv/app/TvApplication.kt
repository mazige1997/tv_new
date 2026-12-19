package com.newtv.app

import com.github.tvbox.kt.KtApp
import com.github.tvbox.kt.server.RemoteServer

// 继承 KtApp:为复用的爬虫引擎提供 instance()/cacheDir/assets 等应用上下文。
class TvApplication : KtApp() {
    override fun onCreate() {
        super.onCreate() // KtApp.onCreate 设置 instance()
        // 启动 Rust 本地代理服务(spider proxy / file:// / 管理页)。
        RemoteServer.start()
    }
}
