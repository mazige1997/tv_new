package com.newtv.app

import com.facebook.drawee.backends.pipeline.Fresco
import com.facebook.imagepipeline.core.ImagePipelineConfig
import com.facebook.imagepipeline.memory.PoolConfig
import com.facebook.imagepipeline.memory.PoolFactory
import com.lynx.service.http.LynxHttpService
import com.lynx.service.image.LynxImageService
import com.lynx.service.log.LynxLogService
import com.lynx.tasm.LynxEnv
import com.lynx.tasm.service.LynxServiceCenter
import com.github.tvbox.kt.KtApp
import com.github.tvbox.kt.server.RemoteServer

// 继承 KtApp:为复用的爬虫引擎提供 instance()/cacheDir/assets 等应用上下文。
class TvApplication : KtApp() {
    override fun onCreate() {
        super.onCreate() // KtApp.onCreate 设置 instance()
        initLynxService()
        initLynxEnv()
        // 启动 Rust 本地代理服务(spider proxy / file:// / 管理页)。
        RemoteServer.start()
    }

    private fun initLynxService() {
        val factory = PoolFactory(PoolConfig.newBuilder().build())
        val config = ImagePipelineConfig.newBuilder(applicationContext)
            .setPoolFactory(factory)
            .build()
        Fresco.initialize(applicationContext, config)

        LynxServiceCenter.inst().registerService(LynxImageService.getInstance())
        // LynxLogService / LynxHttpService 是 Kotlin object,直接传类名(Java 侧才用 .INSTANCE)。
        LynxServiceCenter.inst().registerService(LynxLogService)
        LynxServiceCenter.inst().registerService(LynxHttpService)
    }

    private fun initLynxEnv() {
        LynxEnv.inst().init(this, null, null, null)
        LynxEnv.inst().registerModule("TvCoreModule", TvCoreModule::class.java)
    }
}
