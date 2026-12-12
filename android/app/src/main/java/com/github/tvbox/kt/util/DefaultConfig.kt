package com.github.tvbox.kt.util

import com.github.tvbox.kt.server.ControlManager

/** 精简 DefaultConfig:仅提供复制代码用到的 checkReplaceProxy。 */
object DefaultConfig {
    fun checkReplaceProxy(urlOri: String): String {
        if (urlOri.startsWith("proxy://")) {
            return urlOri.replace("proxy://", ControlManager.get().getAddress(true) + "proxy?")
        }
        return urlOri
    }
}
