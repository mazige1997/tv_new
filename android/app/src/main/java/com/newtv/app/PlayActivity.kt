package com.newtv.app

import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import org.json.JSONArray
import org.json.JSONObject
import xyz.doikki.videoplayer.exo.ExoMediaPlayerFactory
import xyz.doikki.videoplayer.ijk.IjkPlayerFactory
import xyz.doikki.videoplayer.player.AbstractPlayer
import xyz.doikki.videoplayer.player.PlayerFactory
import xyz.doikki.videoplayer.player.VideoView

/**
 * 全屏播放页。ReactLynx 只负责 UI 导航;真正的视频解码交给 player 模块的
 * DKPlayer VideoView(EXO / IJK 由设置页决定),与旧工程播放内核一致。
 *
 * 入口参数(见 TvCoreModule.openPlayerEx):
 *  - url      : 播放地址(可含 parse:0 直链标记)
 *  - title    : 标题,仅用于错误提示
 *  - headers  : JSON 对象字符串,播放请求头
 *  - parse    : "0" 表示直链
 *  - isLive   : 直播源,触屏设备强制横屏 + 沉浸式全屏
 *  - urls     : 直播频道多线路 JSON 数组,配合自动换线使用
 */
class PlayActivity : AppCompatActivity() {

    private var videoView: VideoView<AbstractPlayer>? = null
    private val handler = Handler(Looper.getMainLooper())
    private val urls = mutableListOf<String>()
    private var currentIndex = 0
    private var headers: HashMap<String, String>? = null
    private var title: String = ""
    private var isLive = false
    private var autoSwitch = false

    private val retryRunnable = Runnable {
        if (!autoSwitch || urls.size < 2 || isFinishing) return@Runnable
        currentIndex = (currentIndex + 1) % urls.size
        playAt(currentIndex)
        Toast.makeText(this, "自动换线 ${currentIndex + 1}/${urls.size}", Toast.LENGTH_SHORT).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val url = intent.getStringExtra(EXTRA_URL).orEmpty()
        title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        if (url.isEmpty()) {
            Toast.makeText(this, "播放地址为空", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        // 旧工程 LivePlayActivity.init():触屏设备直播锁定传感器横屏并隐藏系统栏。
        isLive = intent.getBooleanExtra(EXTRA_IS_LIVE, false)
        if (isTouchDevice()) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            enterImmersive()
        }

        headers = parseHeaders(intent.getStringExtra(EXTRA_HEADERS))
        val playUrl = stripParsePrefix(url)
        urls.clear()
        urls.addAll(parseUrls(intent.getStringExtra(EXTRA_URLS)).ifEmpty { listOf(playUrl) })
        currentIndex = urls.indexOf(playUrl).takeIf { it >= 0 } ?: 0

        val cfg = AppPrefs.read(this)
        autoSwitch = AppPrefs.optBoolean(cfg, "auto_switch_line", true)
        val playerType = AppPrefs.optInt(cfg, "play_type", 2)
        val factory: PlayerFactory<*> =
            if (playerType == 1) IjkPlayerFactory.create() else ExoMediaPlayerFactory.create()
        val scale = AppPrefs.optInt(cfg, "play_scale", 0).coerceIn(0, 5)

        @Suppress("UNCHECKED_CAST")
        val view = VideoView<AbstractPlayer>(this).apply {
            setPlayerFactory(factory as PlayerFactory<AbstractPlayer>)
            setScreenScaleType(scale)
            addOnStateChangeListener(object : VideoView.SimpleOnStateChangeListener() {
                override fun onPlayStateChanged(playState: Int) {
                    when (playState) {
                        VideoView.STATE_PLAYBACK_COMPLETED -> {
                            if (isLive) scheduleRetry() else finish()
                        }
                        VideoView.STATE_ERROR -> {
                            if (isLive) {
                                scheduleRetry()
                            } else {
                                Toast.makeText(
                                    this@PlayActivity, "播放失败:$title", Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    }
                }
            })
        }.also { videoView = it }

        setContentView(
            view,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        playAt(currentIndex)
    }

    private fun playAt(index: Int) {
        val target = urls.getOrNull(index) ?: return
        videoView?.setUrl(stripParsePrefix(target), headers)
        videoView?.start()
    }

    private fun scheduleRetry() {
        handler.removeCallbacks(retryRunnable)
        if (autoSwitch && urls.size > 1) handler.postDelayed(retryRunnable, 800L)
    }

    private fun isTouchDevice(): Boolean =
        packageManager.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN) &&
            !packageManager.hasSystemFeature(PackageManager.FEATURE_TELEVISION)

    private fun enterImmersive() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // 从后台回来/旋转后系统栏可能重新出现,再次收起。
        if (hasFocus && isTouchDevice() && isLive) enterImmersive()
    }

    private fun stripParsePrefix(url: String): String =
        if (url.startsWith("parse:0")) url.removePrefix("parse:0") else url

    private fun parseHeaders(json: String?): HashMap<String, String>? {
        if (json.isNullOrBlank()) return null
        return try {
            val obj = JSONObject(json)
            HashMap<String, String>().apply {
                obj.keys().forEach { put(it, obj.getString(it)) }
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun parseUrls(json: String?): List<String> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(json)
            (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    override fun onPause() {
        super.onPause()
        videoView?.pause()
    }

    override fun onResume() {
        super.onResume()
        videoView?.resume()
    }

    override fun onDestroy() {
        handler.removeCallbacks(retryRunnable)
        videoView?.release()
        videoView = null
        super.onDestroy()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        // TV 遥控器:返回/媒体返回键退出播放
        if (keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_MEDIA_STOP) {
            finish()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    companion object {
        const val EXTRA_URL = "url"
        const val EXTRA_TITLE = "title"
        const val EXTRA_HEADERS = "headers"
        const val EXTRA_PARSE = "parse"
        const val EXTRA_IS_LIVE = "is_live"
        const val EXTRA_URLS = "urls"
    }
}
