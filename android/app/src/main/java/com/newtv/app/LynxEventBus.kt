package com.newtv.app

import android.util.Log
import com.lynx.tasm.LynxView
import com.lynx.react.bridge.JavaOnlyArray

/**
 * 原生 -> Lynx 前端的全局事件通道。
 *
 * 对齐旧工程 ControlManager 的 DataReceiver:本地 Web 服务(/action)收到
 * search/api/liveApi/danmuApi 等遥控指令后,需要通知运行在 LynxView 里的前端。
 * Lynx 官方做法是通过 LynxView.sendGlobalEvent(name, JavaOnlyArray) 下发,
 * 前端用 useLynxGlobalEventListener 监听。MainActivity 持有 LynxView 实例,
 * 在此单例注册/注销,ServerBridge 从任意线程通过 emit 发送。
 */
object LynxEventBus {
    private const val TAG = "LynxEventBus"

    @Volatile
    private var lynxView: LynxView? = null

    fun register(view: LynxView?) {
        lynxView = view
    }

    fun unregister(view: LynxView?) {
        if (lynxView === view) lynxView = null
    }

    /**
     * 向前端发送全局事件。参数按变长字符串透传(前端监听器按顺序接收)。
     * 线程安全:Lynx sendGlobalEvent 内部会切到 JS 线程,这里不做额外线程切换。
     */
    fun emit(name: String, vararg params: String) {
        val view = lynxView
        if (view == null) {
            Log.w(TAG, "emit $name ignored: no LynxView registered")
            return
        }
        try {
            val arr = JavaOnlyArray()
            for (p in params) arr.pushString(p)
            view.sendGlobalEvent(name, arr)
            Log.i(TAG, "emit $name ${params.contentToString()}")
        } catch (t: Throwable) {
            Log.w(TAG, "emit $name error: ${t.message}")
        }
    }
}
