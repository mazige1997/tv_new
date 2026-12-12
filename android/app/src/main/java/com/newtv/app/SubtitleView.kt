package com.newtv.app

import android.content.Context
import android.graphics.Color
import android.util.AttributeSet
import android.view.Gravity
import android.widget.TextView

/**
 * 外挂字幕覆盖层:一个带描边的 TextView,按播放进度显示当前 Cue。
 * 相比引入完整字幕引擎,这里只做"取当前时间命中的字幕行"这一核心,
 * 对齐旧项目 SimpleSubtitleView 的观感(白字黑边、底部居中)。
 */
class SubtitleView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : TextView(context, attrs) {

    private var cues: List<SubtitleEngine.Cue> = emptyList()
    private var lastIndex = -1

    init {
        gravity = Gravity.CENTER
        textSize = 20f
        setTextColor(Color.WHITE)
        setShadowLayer(3f, 0f, 0f, Color.BLACK)
        // 半透明黑底提升可读性。
        setBackgroundColor(Color.parseColor("#99000000"))
        setPadding(24, 10, 24, 10)
        visibility = GONE
    }

    /** 载入解析后的字幕行。 */
    fun load(list: List<SubtitleEngine.Cue>) {
        cues = list
        lastIndex = -1
        visibility = GONE
        text = ""
    }

    fun hasCues(): Boolean = cues.isNotEmpty()

    /** 按媒体进度(毫秒)更新;仅在命中行变化时改文本,避免频繁重绘。 */
    fun update(positionMs: Long): Boolean {
        if (cues.isEmpty()) return false
        var lo = 0
        var hi = cues.size - 1
        var found = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val c = cues[mid]
            when {
                positionMs < c.startMs -> hi = mid - 1
                positionMs > c.endMs -> lo = mid + 1
                else -> { found = mid; break }
            }
        }
        if (found == lastIndex) return false
        lastIndex = found
        if (found < 0) {
            text = ""
            visibility = GONE
        } else {
            text = cues[found].text
            visibility = VISIBLE
        }
        return true
    }

    fun hide() {
        lastIndex = -1
        text = ""
        visibility = GONE
    }
}
