package com.newtv.app

import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration

/**
 * 运行时设备形态计算,供 TvCoreModule 与 MainActivity.onConfigurationChanged 共用。
 * 同一个 APK 在手机、平板、电视上都用这份 UI;Lynx 没有 @media,
 * 前端依赖这里返回的 form/longDp/shortDp/touchscreen 动态加根 class。
 */
object DeviceProfileProvider {
    fun read(context: Context): String {
        val config = context.resources.configuration
        val uiMode = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
        val largeNoTouch = config.touchscreen == Configuration.TOUCHSCREEN_NOTOUCH &&
            (config.screenLayout and Configuration.SCREENLAYOUT_SIZE_MASK) >= Configuration.SCREENLAYOUT_SIZE_LARGE
        val widthDp = config.screenWidthDp
        val heightDp = config.screenHeightDp
        // LynxView 初始化时 Activity 可能还没转到横屏，config 仍是竖屏；
        // 因此用长/短边而不是 width/height 判定，避免方向变化导致形态和列数跳变。
        val longDp = maxOf(widthDp, heightDp)
        val shortDp = minOf(widthDp, heightDp)
        val largeScreen = longDp >= 960
        val isTv = context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEVISION) ||
            uiMode?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
            largeNoTouch || largeScreen
        val profile = org.json.JSONObject()
            .put("form", if (isTv) "tv" else "mobile")
            .put("isTv", isTv)
            .put("touchscreen", config.touchscreen != Configuration.TOUCHSCREEN_NOTOUCH)
            .put("widthDp", widthDp)
            .put("heightDp", heightDp)
            .put("longDp", longDp)
            .put("shortDp", shortDp)
            .put("largeScreen", largeScreen)
            .put("density", context.resources.displayMetrics.density.toDouble())
            .toString()
        android.util.Log.d("TvCoreModule", "deviceProfile $profile")
        return profile
    }
}
