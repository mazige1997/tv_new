package com.newtv.app

import android.os.Bundle
import android.view.KeyEvent
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONObject
import xyz.doikki.videoplayer.exo.ExoMediaPlayer
import xyz.doikki.videoplayer.exo.ExoMediaPlayerFactory
import xyz.doikki.videoplayer.player.VideoView

/**
 * 全屏播放页。ReactLynx 只负责 UI 导航;真正的视频解码交给 player 模块的
 * DKPlayer VideoView(默认 ExoPlayer),与旧工程 PlayFragment 使用同一套内核。
 *
 * 入口参数(见 TvCoreModule.openPlayer):
 *  - url     : 播放地址(可含 parse:0 直链标记,由 Rust 预处理)
 *  - title   : 标题,仅用于错误提示
 *  - headers : JSON 对象字符串,播放请求头
 *  - parse   : "0" 表示直链(前缀已在 stripParsePrefix 去掉)
 */
class PlayActivity : AppCompatActivity() {

    private var videoView: VideoView<ExoMediaPlayer>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val url = intent.getStringExtra(EXTRA_URL).orEmpty()
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        if (url.isEmpty()) {
            Toast.makeText(this, "播放地址为空", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        val headers = parseHeaders(intent.getStringExtra(EXTRA_HEADERS))
        val playUrl = stripParsePrefix(url)

        val view = VideoView<ExoMediaPlayer>(this).apply {
            setPlayerFactory(ExoMediaPlayerFactory.create())
            addOnStateChangeListener(object : VideoView.SimpleOnStateChangeListener() {
                override fun onPlayStateChanged(playState: Int) {
                    when (playState) {
                        VideoView.STATE_PLAYBACK_COMPLETED -> finish()
                        VideoView.STATE_ERROR -> Toast.makeText(
                            this@PlayActivity, "播放失败:$title", Toast.LENGTH_LONG
                        ).show()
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

        view.setUrl(playUrl, headers)
        view.start()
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

    override fun onPause() {
        super.onPause()
        videoView?.pause()
    }

    override fun onResume() {
        super.onResume()
        videoView?.resume()
    }

    override fun onDestroy() {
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
    }
}
