package com.newtv.app

import android.os.Bundle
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val view = LynxViewBuilder()
            .setTemplateProvider(AssetsTemplateProvider(this))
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

        val meta = LynxLoadMeta.Builder().apply {
            setUrl("main.lynx.bundle")
        }.build()
        view.loadTemplate(meta)
    }

    override fun onDestroy() {
        LynxEventBus.unregister(lynxView)
        lynxView?.destroy()
        lynxView = null
        super.onDestroy()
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
