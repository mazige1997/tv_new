package com.newtv.app

import android.content.Context
import xyz.doikki.videoplayer.mdk.MdkPlayer
import xyz.doikki.videoplayer.player.PlayerFactory

/**
 * MDK 播放内核封装(请求头/直播低延迟参数),对齐旧工程 MdkMediaPlayer。
 * 底层 xyz.doikki.videoplayer.mdk.MdkPlayer 只保存 URL,header 需在此转成 mdk 属性。
 */
class MdkMediaPlayer(context: Context) : MdkPlayer(context) {

    override fun setOptions() {
        super.setOptions()
        // mdk 直播低延迟参数(官方 wiki 推荐)
        mMediaPlayer.setProperty("avformat.fflags", "+nobuffer")
        mMediaPlayer.setProperty("avformat.analyzeduration", "10000")
        mMediaPlayer.setProperty("avformat.probesize", "1000")
    }

    override fun setDataSource(path: String, headers: MutableMap<String, String>?) {
        applyHeaders(headers)
        super.setDataSource(path, null)
    }

    /** 把 header 转成 mdk 的 avio 属性(属性跨 media 持久,置空避免残留)。 */
    private fun applyHeaders(headers: Map<String, String>?) {
        var userAgent: String? = null
        var hasAccept = false
        val others = LinkedHashMap<String, String>()
        if (!headers.isNullOrEmpty()) {
            for ((k, v) in headers) {
                if (k.isEmpty() || v.isEmpty()) continue
                if (k.equals("User-Agent", ignoreCase = true)) {
                    userAgent = v.trim()
                } else {
                    if (k.equals("Accept", ignoreCase = true)) hasAccept = true
                    others[k] = v.trim()
                }
            }
        }
        if (userAgent.isNullOrEmpty()) userAgent = DEFAULT_UA
        if (!hasAccept) others["Accept"] = DEFAULT_ACCEPT
        mMediaPlayer.setProperty("avio.user_agent", userAgent)
        val sb = StringBuilder()
        for ((k, v) in others) sb.append(k).append(": ").append(v).append("\r\n")
        mMediaPlayer.setProperty("avio.headers", sb.toString())
    }

    companion object {
        private const val DEFAULT_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/138.0.0.0 Safari/537.36"
        private const val DEFAULT_ACCEPT =
            "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8,application/json;q=0.9"
    }
}

/** MDK 工厂:构造实例会触发底层 static 块 System.loadLibrary("mdk*"),so 由 CMake+jniLibs 打包。 */
class MdkPlayerFactory : PlayerFactory<MdkMediaPlayer>() {
    override fun createPlayer(context: Context): MdkMediaPlayer = MdkMediaPlayer(context)

    companion object {
        fun create(): MdkPlayerFactory = MdkPlayerFactory()
    }
}
