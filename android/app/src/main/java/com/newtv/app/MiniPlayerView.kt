package com.newtv.app

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import xyz.doikki.videoplayer.exo.ExoMediaPlayerFactory
import xyz.doikki.videoplayer.ijk.IjkPlayerFactory
import xyz.doikki.videoplayer.player.AbstractPlayer
import xyz.doikki.videoplayer.player.PlayerFactory
import xyz.doikki.videoplayer.player.VideoView
import xyz.doikki.videoplayer.render.TextureRenderViewFactory

/**
 * 详情页顶部通栏播放器(对齐优酷视频详情页参考图):
 * 页面顶部一个 16:9 大视频自动播放,左上角返回箭头 `<`(关闭小窗回到列表),
 * 点视频区进入全屏续播。无标题条、无边框、无拖动。
 *
 * Lynx 页面无法内嵌原生播放器,故由 MainActivity 用 FrameLayout 承载:
 * LynxView 铺底,MiniPlayerView 通栏浮在顶部。数据用前端 playerContent 解析好的直链。
 */
class MiniPlayerView(context: Context) : FrameLayout(context) {

    private var videoView: VideoView<AbstractPlayer>? = null
    private var onExpand: (() -> Unit)? = null
    private var onBack: (() -> Unit)? = null
    private var boundUrl = ""
    private var boundHeaders = ""
    private var boundTitle = ""

    val isBound: Boolean get() = boundUrl.isNotBlank()

    fun boundUrlValue(): String = boundUrl
    fun headersValue(): String = boundHeaders
    fun titleValue(): String = boundTitle

    init {
        setBackgroundColor(android.graphics.Color.BLACK)

        val cfg = AppPrefs.read(context)
        val playerType = AppPrefs.optInt(cfg, "player", 2)
        @Suppress("UNCHECKED_CAST")
        val factoryAny: PlayerFactory<*> = when (playerType) {
            1 -> IjkPlayerFactory.create()
            3 -> MdkPlayerFactory.create()
            4 -> MpvPlayerFactory.create()
            else -> ExoMediaPlayerFactory.create()
        }
        val factory = factoryAny as PlayerFactory<AbstractPlayer>
        val vv = VideoView<AbstractPlayer>(context).apply {
            setPlayerFactory(factory)
            setRenderViewFactory(TextureRenderViewFactory.create())
            // 铺满裁剪(CENTER_CROP):视频填满通栏容器,消除上下不等高的黑边。
            setScreenScaleType(VideoView.SCREEN_SCALE_CENTER_CROP)
            addOnStateChangeListener(object : VideoView.SimpleOnStateChangeListener() {
                override fun onPlayStateChanged(playState: Int) {
                    if (playState == VideoView.STATE_ERROR) {
                        postDelayed({ hide() }, 1500)
                    }
                }
            })
        }.also { videoView = it }
        addView(vv, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        // 左上角返回箭头(对齐参考图 `<`),点击关闭小窗回到列表。
        val back = TextView(context).apply {
            // 深色圆底 + 白色粗箭头:保证在亮/暗/黑场视频上都清晰可点。
            // 之前纯白箭头在浅色片头画面上看不见(不是被Surface吞,是对比度不足)。
            text = "‹"
            setTextColor(android.graphics.Color.WHITE)
            textSize = 44f
            setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
            // 更深(75%黑)的圆底,箭头不再"挖空";加淡边提升质感。
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(android.graphics.Color.parseColor("#CC000000"))
                setStroke(2, android.graphics.Color.parseColor("#33FFFFFF"))
            }
            setOnClickListener { onBack?.invoke() }
            // 抬 Z 保证浮在 TextureView Surface 之上。
            elevation = 100f
            translationZ = 100f
        }
        addView(
            back,
            LayoutParams(80, 80).apply {
                gravity = Gravity.TOP or Gravity.START
                setMargins(16, 16, 0, 0)
            }
        )

        // 点击视频区进全屏。
        setOnClickListener { onExpand?.invoke() }

        visibility = View.GONE
    }

    fun setCallbacks(expand: () -> Unit, close: () -> Unit) {
        onExpand = expand
        onBack = close
    }

    /** 绑定直链并自动起播。headers 为 JSON 对象字符串。 */
    fun bind(url: String, headers: String, title: String) {
        if (url.isBlank()) return
        boundUrl = url
        boundHeaders = headers
        boundTitle = title
        visibility = View.VISIBLE
        alpha = 1f
        translationX = 0f
        translationY = 0f
        val hdr = parseHeaders(headers)
        videoView?.setUrl(url, hdr)
        videoView?.start()
    }

    fun getPositionMs(): Long = videoView?.currentPosition ?: 0L

    fun pause() { videoView?.pause() }
    fun resume() { videoView?.start() }

    fun hide() {
        videoView?.pause()
        visibility = View.GONE
        boundUrl = ""
    }

    fun release() {
        videoView?.release()
        videoView = null
    }

    /** 进全屏时只隐藏(保留 VideoView/Surface),PlayActivity 返回后 restoreForReturn 恢复。 */
    fun hideForExpand() {
        videoView?.pause()
        visibility = View.GONE
    }

    /** 全屏返回后恢复小窗显示并从暂停处续播。 */
    fun restoreForReturn() {
        if (boundUrl.isBlank() || videoView == null) return
        visibility = View.VISIBLE
        videoView?.start()
    }

    /** 当前是否是"进全屏导致的隐藏"(有绑定内容但 view 不可见)。 */
    fun hiddenForExpand(): Boolean = boundUrl.isNotBlank() && visibility == View.GONE

    private fun parseHeaders(json: String): Map<String, String> {
        if (json.isBlank()) return emptyMap()
        return try {
            val obj = org.json.JSONObject(json)
            val out = HashMap<String, String>()
            obj.keys().forEach { out[it] = obj.optString(it) }
            out
        } catch (_: Throwable) {
            emptyMap()
        }
    }
}
