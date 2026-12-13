package com.newtv.app

import android.content.Context
import xyz.doikki.videoplayer.mpv.MpvPlayer
import xyz.doikki.videoplayer.player.PlayerFactory

/**
 * MPV 播放内核封装(请求头/低延迟参数),对齐旧工程 MpvMediaPlayer。
 * 底层 xyz.doikki.videoplayer.mpv.MpvPlayer 只保存 URL,header 需转成 mpv 选项。
 */
class MpvMediaPlayer(context: Context) : MpvPlayer(context) {

    override fun setOptions() {
        super.setOptions()
        mMpvLib.setOptionString("cache", "no")
        mMpvLib.setOptionString("demuxer-lavf-o", "fflags=+nobuffer")
        mMpvLib.setOptionString("demuxer-lavf-analyzeduration", "10000")
        mMpvLib.setOptionString("demuxer-lavf-probesize", "1000")
        // 内置 libmpv 的 curl 缺系统 CA(实测 vid.dbokutv.com GTS 证书报
        // "SSL peer certificate ... was not OK"),公源证书参差不齐,
        // 对齐 TVBox 类应用惯例关闭严格校验;仅 https 走 mpv 的场景受影响。
        try {
            mMpvLib.setOptionString("tls-verify", "no")
        } catch (_: Throwable) {
        }
        try {
            mMpvLib.setOptionString("network-timeout", "15")
        } catch (_: Throwable) {
        }
    }

    override fun setDataSource(path: String, headers: MutableMap<String, String>?) {
        applyHeaders(headers)
        super.setDataSource(path, null)
    }

    private fun applyHeaders(headers: Map<String, String>?) {
        var userAgent: String? = null
        var referer: String? = null
        val others = LinkedHashMap<String, String>()
        if (!headers.isNullOrEmpty()) {
            for ((k, v) in headers) {
                if (k.isEmpty() || v.isEmpty()) continue
                when {
                    k.equals("User-Agent", ignoreCase = true) -> userAgent = v.trim()
                    k.equals("Referer", ignoreCase = true) -> referer = v.trim()
                    else -> others[k] = v.trim()
                }
            }
        }
        if (userAgent.isNullOrEmpty()) userAgent = DEFAULT_UA
        try {
            mMpvLib.setOptionString("user-agent", userAgent)
            if (!referer.isNullOrEmpty()) mMpvLib.setOptionString("referrer", referer)
            if (!others.containsKey("Accept")) others["Accept"] = DEFAULT_ACCEPT
            val sb = StringBuilder()
            for ((k, v) in others) {
                if (sb.isNotEmpty()) sb.append(',')
                sb.append(k).append(": ").append(v)
            }
            mMpvLib.setOptionString("http-header-fields", sb.toString())
        } catch (_: Throwable) {
        }
    }

    companion object {
        private const val DEFAULT_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/138.0.0.0 Safari/537.36"
        private const val DEFAULT_ACCEPT =
            "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8,application/json;q=0.9"
    }
}

/** MPV 工厂:构造实例会触发底层 static 块 System.loadLibrary("mpv*"),so 由 CMake+jniLibs 打包。 */
class MpvPlayerFactory : PlayerFactory<MpvMediaPlayer>() {
    override fun createPlayer(context: Context): MpvMediaPlayer = MpvMediaPlayer(context)

    companion object {
        fun create(): MpvPlayerFactory = MpvPlayerFactory()
    }
}
