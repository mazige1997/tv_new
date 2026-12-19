package com.newtv.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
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
 * Compose 页面不直接承载原生播放器,故由 MainActivity 用 FrameLayout 叠加:
 * Compose 内容铺底,MiniPlayerView 通栏浮在顶部。数据用 UI 层 playerContent 解析好的直链。
 */
class MiniPlayerView(context: Context) : FrameLayout(context) {

    private var videoView: VideoView<AbstractPlayer>? = null
    private var onExpand: (() -> Unit)? = null
    private var onBack: (() -> Unit)? = null
    private var boundUrl = ""
    private var boundHeaders = ""
    private var boundTitle = ""
    // 完整剧集上下文:小窗进全屏时透传给 PlayActivity,让选集弹窗列出所有集数。
    private var itemsJson = "[]"
    private var playIndex = 0
    private var playSiteKey = ""
    private var playFlag = ""
    private var playVipFlags = "[]"

    val isBound: Boolean get() = boundUrl.isNotBlank()

    fun boundUrlValue(): String = boundUrl
    fun headersValue(): String = boundHeaders
    fun titleValue(): String = boundTitle
    fun itemsJsonValue(): String = itemsJson
    fun playIndexValue(): Int = playIndex
    fun siteKeyValue(): String = playSiteKey
    fun flagValue(): String = playFlag
    fun vipFlagsValue(): String = playVipFlags

    fun setPlaylistContext(
        items: String,
        index: Int,
        siteKey: String,
        flag: String,
        vipFlags: String
    ) {
        itemsJson = items.ifBlank { "[]" }
        playIndex = index.coerceAtLeast(0)
        playSiteKey = siteKey
        playFlag = flag
        playVipFlags = vipFlags.ifBlank { "[]" }
    }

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
            // 小窗固定16:9,CENTER_CROP铺满,画面无黑边、与下方内容精确对齐。
            setScreenScaleType(VideoView.SCREEN_SCALE_CENTER_CROP)
            addOnStateChangeListener(object : VideoView.SimpleOnStateChangeListener() {
                override fun onPlayStateChanged(playState: Int) {
                    when (playState) {
                        VideoView.STATE_ERROR -> postDelayed({ hide() }, 1500)
                    }
                }
            })
        }.also { videoView = it }
        addView(vv, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        // 左上角返回箭头:用 Path 自绘矢量"<",零字体依赖。
        // 根因:之前用字符 ‹(U+2039)是冷门标点,模拟器字体无该字形→渲染为空白("挖空圆")。
        // 自绘不依赖任何字体,任何设备都显示;抬 Z 保证浮在 TextureView Surface 之上。
        val back = BackArrowView(context).apply {
            // 点击由父容器 dispatchTouchEvent 按坐标统一处理(见下),这里只负责绘制。
            elevation = 100f
            translationZ = 100f
        }
        // 与详情页播放舞台的返回按钮对齐：10dp 边距 + 36dp 圆形按钮（不能写死 px）。
        val density = resources.displayMetrics.density
        val backSize = (36f * density).toInt()
        val backMargin = (10f * density).toInt()
        addView(
            back,
            LayoutParams(backSize, backSize).apply {
                gravity = Gravity.TOP or Gravity.START
                setMargins(backMargin, backMargin, 0, 0)
            }
        )

        // 不用子 View onClick(会被 DKPlayer 的 VideoView 触摸拦截吞掉)。
        // 统一在 dispatchTouchEvent 里按坐标判断:左上角返回区 vs 视频区全屏。
        visibility = View.GONE
    }

    override fun dispatchTouchEvent(event: android.view.MotionEvent): Boolean {
        if (visibility != View.VISIBLE) return super.dispatchTouchEvent(event)
        if (event.actionMasked == android.view.MotionEvent.ACTION_UP) {
            val x = event.x
            val y = event.y
            // 返回热区:左上角 56dp 见方(覆盖 36dp 箭头 + 10dp 边距及少量留白)。
            val hit = 56f * resources.displayMetrics.density
            if (x <= hit && y <= hit) {
                onBack?.invoke()
                return true
            }
            // 其余区域:进全屏。
            onExpand?.invoke()
            return true
        }
        // DOWN/MOVE 直接消费,避免传给 VideoView 触发它的手势/seek。
        return true
    }

    fun setCallbacks(expand: () -> Unit, close: () -> Unit) {
        onExpand = expand
        onBack = close
    }


    fun getPositionMs(): Long = videoView?.currentPosition ?: 0L

    fun pause() { videoView?.pause() }
    fun resume() { videoView?.start() }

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
        // 切集必须 replay(true):DKPlayer 的 setUrl 只改 mUrl 字段,start() 在播放态
        // 只 resume 旧流,不会用新 URL 重新 prepare → 表现为旧视频继续后台播放、切集无效。
        // replay(true) 内部 reset()+startPrepare() 真正切到新 URL(与 PlayActivity 切集/切台同源修复)。
        videoView?.setUrl(url, hdr)
        videoView?.replay(true)
    }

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

    /**
     * 自绘返回箭头 View:不依赖字体字形(避免 ‹ 等冷门字符缺字形变空白)。
     * 深色半透明圆底 + 白色 "<" 折线,在任意亮/暗视频画面上都清晰。
     */
    private class BackArrowView(context: Context) : View(context) {
        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#B3000000")
        }
        private val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.parseColor("#4DFFFFFF")
            strokeWidth = 2f
        }
        private val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.WHITE
            strokeWidth = 7f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val arrowPath = Path()

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val r = minOf(width, height) / 2f
            // 圆底 + 淡边
            canvas.drawCircle(cx, cy, r - 2, bgPaint)
            canvas.drawCircle(cx, cy, r - 3, edgePaint)
            // "<" 折线:从右上到左中再到右下
            val arm = minOf(width, height) * 0.20f
            arrowPath.reset()
            arrowPath.moveTo(cx + arm * 0.5f, cy - arm)
            arrowPath.lineTo(cx - arm, cy)
            arrowPath.lineTo(cx + arm * 0.5f, cy + arm)
            canvas.drawPath(arrowPath, arrowPaint)
        }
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
