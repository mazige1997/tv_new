package com.github.tvbox.kt.core

import com.github.tvbox.kt.server.ControlManager
import com.github.tvbox.kt.server.RemoteServer

/**
 * 本地代理地址工具(旧包名/旧签名,零改动复用爬虫引擎)。
 * 新工程由 ControlManager 占位实现提供地址,端口来自 RemoteServer 实际绑定端口。
 */
object NativeProxy {

    private var port = RemoteServer.getBoundPort()

    fun set(port: Int) {
        NativeProxy.port = port
    }

    fun getPort(): Int = if (port > 0) port else RemoteServer.getBoundPort()

    fun getUrl(local: Boolean): String =
        "http://" + (if (local) "127.0.0.1" else localIp()) + ":" + getPort() + "/proxy"

    private fun localIp(): String = try {
        val en = java.net.NetworkInterface.getNetworkInterfaces()
        var found = "127.0.0.1"
        while (en != null && en.hasMoreElements()) {
            val addrs = en.nextElement().inetAddresses
            while (addrs.hasMoreElements()) {
                val a = addrs.nextElement()
                if (!a.isLoopbackAddress && a is java.net.Inet4Address && a.isSiteLocalAddress) {
                    found = a.hostAddress ?: found
                }
            }
        }
        found
    } catch (_: Throwable) {
        "127.0.0.1"
    }
}
