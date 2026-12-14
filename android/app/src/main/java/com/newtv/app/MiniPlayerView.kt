package com.newtv.app

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import xyz.doikki.videoplayer.exo.ExoMediaPlayerFactory
import xyz.doikki.videoplayer.ijk.IjkPlayerFactory
import xyz.doikki.videoplayer.player.AbstractPlayer
import xyz.doikki.videoplayer.player.PlayerFactory
import xyz.doikki.videoplayer.player.VideoView
import xyz.doikki.videoplayer.render.TextureRenderViewFactory

/**
 * 详情页小窗播放器(对齐优酷:点视频→小窗自动播放→点小窗进全屏)。
 *
 * 这是一个叠加在 LynxView 之上的原生 View——Lynx 页面无法内嵌原生播放器,
 * 故由 MainActivity 用 FrameLayout 承载:LynxView 铺底,MiniPlayerView 浮层。
 * 数据用前端已解析好的直链(DetailPage playEpisode 走 playerContent 解析后传入),
 * 原生不再重复解析。
 */
class MiniPlayerView(context: Context) : FrameLayout(context) {

    private var videoView: VideoView<AbstractPlayer>? = null
    private val handler = Handler(Looper.getMainLooper())
    private var onExpand: (() -> Unit)? = null
    private var onClose: (() -> Unit)? = null
    private var titleView: TextView? = null
    private var boundUrl = ""
    private var boundHeaders = ""
    private var boundTitle = ""

    /** 标记当前是否有有效播放内容(供 TvCoreModule 查询/避免空窗)。 */
    val isBound: Boolean get() = boundUrl.isNotBlank()

    /** 全屏续播时把绑定上下文回传给 PlayActivity。 */
    fun boundUrlValue(): String = boundUrl
    fun headersValue(): String = boundHeaders
    fun titleValue(): String = boundTitle

    init {
        // 小窗外框:16:9 由外部 LayoutParams 控制,这里负责圆角底色 + 白边。
        val card = GradientDrawable().apply {
            setColor(Color.parseColor("#0B1220"))
            cornerRadius = 14f
            setStroke(2, Color.parseColor("#3B82F6"))
        }
        background = card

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
            addOnStateChangeListener(object : VideoView.SimpleOnStateChangeListener() {
                override fun onPlayStateChanged(playState: Int) {
                    if (playState == VideoView.STATE_ERROR) {
                        // 播放失败:延迟隐藏空窗,不留在页面上干扰。
                        handler.postDelayed({ hide() }, 1500)
                    }
                }
            })
        }.also { videoView = it }
        addView(
            vv,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        )

        // 顶部半透明标题条:片名 + 关闭按钮。
        val bar = FrameLayout(context).apply {
            setBackgroundColor(Color.parseColor("#99000000"))
        }
        titleView = TextView(context).apply {
            setTextColor(Color.WHITE)
            textSize = 13f
            maxLines = 1
            gravity = Gravity.CENTER_VERTICAL
        }
        bar.addView(
            titleView,
            LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT).apply {
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                marginStart = 10
                rightMargin = 40
            }
        )
        val close = ImageView(context).apply {
            setImageResource(android.R.drawable.ic_menu_close_clear_cancel)
            setColorFilter(Color.WHITE)
            setOnClickListener { onClose?.invoke() }
        }
        bar.addView(
            close,
            LayoutParams(36, 36).apply { gravity = Gravity.END or Gravity.CENTER_VERTICAL }
        )
        addView(bar, LayoutParams(LayoutParams.MATCH_PARENT, 34).apply { gravity = Gravity.TOP })

        // 点击小窗(非关闭按钮区)进入全屏。拖动用于改位置。
        var downX = 0f
        var downY = 0f
        var moved = false
        setOnTouchListener { _, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.x; downY = ev.y; moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = ev.x - downX
                    val dy = ev.y - downY
                    if (Math.abs(dx) > 8 || Math.abs(dy) > 8) moved = true
                    if (moved) {
                        translationX += dx
                        translationY += dy
                        downX = ev.x; downY = ev.y
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        val p = parent
                        // 只响应视频区点击;标题条点击由子 view 消费。
                        if (ev.y > 34) onExpand?.invoke()
                    }
                    true
                }
                else -> false
            }
        }
        visibility = View.GONE
    }

    fun setCallbacks(expand: () -> Unit, close: () -> Unit) {
        onExpand = expand
        onClose = close
    }

    /** 绑定直链并自动起播。headers 为 JSON 对象字符串。 */
    fun bind(url: String, headers: String, title: String) {
        if (url.isBlank()) return
        boundUrl = url
        boundHeaders = headers
        boundTitle = title
        titleView?.text = title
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

    /** 释放播放器(页面销毁时)。 */
    fun release() {
        videoView?.release()
        videoView = null
    }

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
