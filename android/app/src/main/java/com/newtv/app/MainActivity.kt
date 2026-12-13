package com.newtv.app

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import com.lynx.tasm.LynxLoadMeta
import com.lynx.tasm.LynxView
import com.lynx.tasm.LynxViewBuilder
import com.lynx.tasm.LynxViewClient
import com.lynx.xelement.XElementBehaviors

class MainActivity : AppCompatActivity() {

    private var lynxView: LynxView? = null
    private var devProvider: DevTemplateProvider? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var devPolling = false

    /** 开发模式定时检查 dev bundle 的 ETag,变化则重新 loadTemplate(整页刷新)。 */
    private val devPollTask = object : Runnable {
        override fun run() {
            if (!devPolling) return
            devProvider?.checkForUpdateAsync { changed ->
                if (changed && devPolling) {
                    Log.i(TAG, "dev bundle changed -> reload")
                    reloadTemplate()
                }
            }
            mainHandler.postDelayed(this, DevTemplateProvider.POLL_INTERVAL_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val provider = DevTemplateProvider(this).also { devProvider = it }
        val view = LynxViewBuilder()
            .setTemplateProvider(provider)
            // 注册 input/textarea 等内置元素,否则设置页输入框无法创建、点击无反应。
            .addBehaviors(XElementBehaviors().create())
            .build(this)
            .also { lynxView = it }

        view.addLynxViewClient(object : LynxViewClient() {
            override fun onLoadFailed(message: String?) {
                Log.e(TAG, "Lynx template load failed: $message")
            }
        })

        // 注册全局事件通道:本地 Web 服务(/action)收到远程搜索等指令后,
        // ServerBridge 通过 LynxEventBus 把事件下发到 Lynx 前端。
        LynxEventBus.register(view)

        setContentView(
            view,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        reloadTemplate()

        // dev_server.txt 存在时开启 ETag 轮询,实现 PC 改代码 -> MuMu 自动刷新。
        if (provider.isDevMode()) {
            devPolling = true
            mainHandler.post(devPollTask)
            Log.i(TAG, "dev mode ON: poll dev bundle every ${DevTemplateProvider.POLL_INTERVAL_MS}ms")
        }
    }

    /** 首次加载与热重载共用;loadTemplate(meta) 每次都会重新走 Provider 拉模板。 */
    private fun reloadTemplate() {
        val view = lynxView ?: return
        val meta = LynxLoadMeta.Builder().apply {
            setUrl(DevTemplateProvider.BUNDLE_URL)
        }.build()
        view.loadTemplate(meta)
    }

    override fun onDestroy() {
        devPolling = false
        mainHandler.removeCallbacks(devPollTask)
        LynxEventBus.unregister(lynxView)
        lynxView?.destroy()
        lynxView = null
        super.onDestroy()
    }

    /**
     * 手机/平板旋转或分屏尺寸变化时,Lynx 不重建 bundle;
     * 这里把最新 deviceProfile 推给前端,让 size-* / cols-N 根 class 实时更新。
     */
    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        LynxEventBus.emit("deviceProfileChanged", DeviceProfileProvider.read(this))
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // TV 上返回键优先退出到桌面,避免 LynxView 持有导致黑屏
        moveTaskToBack(true)
    }

    companion object {
        private const val TAG = "MainActivity"
    }
}
