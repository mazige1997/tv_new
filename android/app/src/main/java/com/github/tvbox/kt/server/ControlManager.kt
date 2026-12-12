package com.github.tvbox.kt.server

/**
 * 本地服务地址适配(旧包名/旧签名,零改动复用爬虫引擎)。
 *
 * getAddress 返回形如 http://host:port/ 的地址,供 jar/js 爬虫拼接 file/、?do=js 等。
 * 新工程尚未启动 NanoHTTPD,这里返回占位地址:Local 分支固定 127.0.0.1,
 * 非 Local 分支取设备 WLAN IP(失败回退 127.0.0.1)。
 */
class ControlManager private constructor() {

    fun getAddress(local: Boolean): String {
        val ip = if (local) "127.0.0.1" else localIpAddress()
        return "http://$ip:${RemoteServer.serverPort}/"
    }

    private fun localIpAddress(): String = try {
        val en = java.net.NetworkInterface.getNetworkInterfaces()
        var found = "127.0.0.1"
        while (en != null && en.hasMoreElements()) {
            val intf = en.nextElement()
            val addrs = intf.inetAddresses
            while (addrs.hasMoreElements()) {
                val addr = addrs.nextElement()
                if (!addr.isLoopbackAddress && addr is java.net.Inet4Address && addr.isSiteLocalAddress) {
                    found = addr.hostAddress ?: found
                }
            }
        }
        found
    } catch (_: Throwable) {
        "127.0.0.1"
    }

    companion object {
        @Volatile
        private var instance: ControlManager? = null

        @JvmStatic
        fun get(): ControlManager = instance ?: synchronized(this) {
            instance ?: ControlManager().also { instance = it }
        }
    }
}
