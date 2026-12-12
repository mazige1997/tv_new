package com.newtv.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.util.AttributeSet
import android.view.View
import org.json.JSONArray
import kotlin.math.max

/**
 * 轻量自绘弹幕层,替代旧项目的 DanmakuFlameMaster 重量级依赖。
 * 数据来自 Rust core parseDanmuXml 返回的 [{p,t},...],p 为 B 站参数串:
 *   `时间(秒),模式,字号,颜色,...`
 * 仅实现两种高频类型:滚动(左下->右)与固定顶部,足够对齐旧项目的默认观感。
 *
 * 时间轴与播放器 currentPosition(秒)同步:同一条弹幕在其出现时间之后的
 * DURATION 秒内可见,之后回收,避免与视频进度脱节。
 */
class DanmakuView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private data class Item(
        val time: Float,
        val mode: Int,
        val text: String,
        val color: Int,
        val fontSize: Float
    )

    private data class Active(
        val item: Item,
        var x: Float,
        val y: Float,
        val width: Float,
        val bornAt: Long
    )

    private val items = mutableListOf<Item>()
    private val active = mutableListOf<Active>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        // 黑色描边,保证浅色画面上可读,对齐旧 DANMAKU_STYLE_STROKEN。
        setShadowLayer(2f, 0f, 0f, Color.BLACK)
    }
    private val bounds = Rect()

    private var alphaPercent = 100
    private var sizePercent = 100
    private var speedPercent = 100
    private var mediaPositionMs = 0L
    private var lastTickMs = 0L
    private var running = false

    /** 滚动弹幕存活时长(毫秒):越长同屏弹幕越多。 */
    private val durationMs = 9000L

    override fun willNotDraw(): Boolean = false

    fun configure(alpha: Int, size: Int, speed: Int) {
        alphaPercent = alpha.coerceIn(10, 100)
        sizePercent = size.coerceIn(50, 200)
        speedPercent = speed.coerceIn(50, 200)
        paint.alpha = (255 * alphaPercent / 100f).toInt()
    }

    /** 载入解析后的弹幕 JSON。 */
    fun load(json: String) {
        items.clear()
        active.clear()
        try {
            val arr = JSONArray(json)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val p = o.optString("p")
                val text = o.optString("t")
                if (text.isEmpty()) continue
                val parts = p.split(",")
                val time = parts.getOrNull(0)?.toFloatOrNull() ?: 0f
                val mode = parts.getOrNull(1)?.toIntOrNull() ?: 1
                val color = parseBiliColor(parts.getOrNull(3))
                items.add(Item(time, mode, text, color, 18f))
            }
        } catch (_: Throwable) {
        }
        items.sortBy { it.time }
        invalidate()
    }

    /** 播放器进度回调(毫秒)。 */
    fun setMediaPosition(positionMs: Long) {
        mediaPositionMs = positionMs
    }

    fun start() {
        running = true
        lastTickMs = System.currentTimeMillis()
        invalidate()
    }

    fun stop() {
        running = false
        active.clear()
        invalidate()
    }

    fun isRunning(): Boolean = running

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!running) return
        val now = System.currentTimeMillis()
        val dt = if (lastTickMs > 0) max(0L, now - lastTickMs) else 0L
        lastTickMs = now
        val h = height.toFloat()
        val w = width.toFloat()
        if (w <= 0 || h <= 0) {
            scheduleTick()
            return
        }

        // 按媒体时间窗口取待显示弹幕:出现时间 <= 当前进度 <= 出现时间+存活窗。
        val nowSec = mediaPositionMs / 1000f
        val windowSec = durationMs / 1000f
        for (item in items) {
            if (item.time > nowSec || item.time < nowSec - windowSec) continue
            val already = active.any { it.item === item }
            if (already) continue
            val baseSize = item.fontSize * sizePercent / 100f * (resources.displayMetrics.density)
            paint.textSize = baseSize
            paint.getTextBounds(item.text, 0, item.text.length, bounds)
            val tw = paint.measureText(item.text)
            when (item.mode) {
                4, 5, 6 -> {
                    // 顶部固定:居中,按出现顺序错行。
                    val row = (active.count { it.item.mode in 4..6 } % 5)
                    active.add(Active(item, (w - tw) / 2f, baseSize + row * (baseSize + 8f), tw, now))
                }
                else -> {
                    // 滚动:从右侧进入。
                    val lanes = 6
                    val lane = (active.count { it.item.mode !in 4..6 } % lanes)
                    val y = baseSize + lane * (h - baseSize * 2f) / lanes + baseSize
                    active.add(Active(item, w + 8f, y, tw, now))
                }
            }
        }

        val iterator = active.iterator()
        while (iterator.hasNext()) {
            val a = iterator.next()
            paint.textSize = a.item.fontSize * sizePercent / 100f * resources.displayMetrics.density
            paint.color = a.item.color
            if (a.item.mode in 4..6) {
                // 固定弹幕停留 durationMs。
                if (now - a.bornAt > durationMs) { iterator.remove(); continue }
                canvas.drawText(a.item.text, a.x, a.y, paint)
            } else {
                // 滚动速度:约 (w + textWidth) / durationMs,speedPercent 调节。
                val speedPxPerMs = (w + a.width) / (durationMs.toFloat()) * (speedPercent / 100f)
                a.x -= speedPxPerMs * dt
                if (a.x + a.width < -8f) { iterator.remove(); continue }
                canvas.drawText(a.item.text, a.x, a.y, paint)
            }
        }
        scheduleTick()
    }

    private fun scheduleTick() {
        if (running) postInvalidateDelayed(33L)
    }

    /** B 站十进制颜色 -> Android ARGB。 */
    private fun parseBiliColor(raw: String?): Int {
        val v = raw?.toLongOrNull() ?: return Color.WHITE
        return (0xFF000000L or (v and 0xFFFFFFL)).toInt()
    }
}
