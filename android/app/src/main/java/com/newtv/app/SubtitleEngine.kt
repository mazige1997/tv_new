package com.newtv.app

/**
 * 轻量外挂字幕解析器(SRT / ASS / VTT),无第三方依赖。
 * 结果统一为 [startMs, endMs, text],交给 SubtitleView 按播放进度渲染。
 * 解析规则对齐旧项目 FormatSRT/FormatASS 的核心语义:
 * - SRT/VTT:序号行 + `00:00:01,000 --> 00:00:03,000` + 文本行,空行分隔。
 * - ASS:`Dialogue:` 行按 Format 字段取 Start/End/Text,去掉 {\...} 内联样式。
 */
object SubtitleEngine {

    data class Cue(val startMs: Long, val endMs: Long, val text: String)

    // 正则预编译：字幕文件常含上千条 cue，每条 parseClock/strip 都构造 Regex 会反复编译，
    // 提到 object 级只编译一次（示例性能原则：昂贵对象只创建一次）。
    private val CLOCK_RE = Regex("(\\d+):(\\d{2}):(\\d{2})[.,](\\d+)")
    private val TAG_RE = Regex("<[^>]+>")
    private val ASS_INLINE_RE = Regex("\\{[^}]*\\}")
    private val SPACE_RE = Regex("\\s")

    fun parse(content: String): List<Cue> = when {
        content.contains("Dialogue:", ignoreCase = true) -> parseAss(content)
        content.contains("-->") -> parseSrt(content)
        else -> emptyList()
    }

    /** SRT/VTT:时间轴行 `HH:MM:SS,mmm --> HH:MM:SS,mmm`(VTT 用 '.')。 */
    private fun parseSrt(content: String): List<Cue> {
        val lines = content.replace("\r\n", "\n").replace('\r', '\n').lines()
        val out = mutableListOf<Cue>()
        var i = 0
        while (i < lines.size) {
            val line = lines[i].trim()
            val arrow = line.indexOf("-->")
            if (arrow > 0) {
                val start = parseClock(line.substring(0, arrow).trim())
                val endPart = line.substring(arrow + 3).trim()
                // 去掉 VTT 的 position/align 等尾部设置。
                val end = parseClock(endPart.split(SPACE_RE).firstOrNull() ?: endPart)
                val sb = StringBuilder()
                var j = i + 1
                while (j < lines.size && lines[j].trim().isNotEmpty()) {
                    if (sb.isNotEmpty()) sb.append('\n')
                    sb.append(stripTags(lines[j].trim()))
                    j++
                }
                if (start >= 0 && end > start && sb.isNotEmpty()) {
                    out.add(Cue(start, end, sb.toString()))
                }
                i = j
            } else {
                i++
            }
        }
        return out.sortedBy { it.startMs }
    }

    /** ASS:读取 [V4+ Styles] 的 Format 决定 Dialogue 字段顺序。 */
    private fun parseAss(content: String): List<Cue> {
        val lines = content.replace("\r\n", "\n").replace('\r', '\n').lines()
        var dialogueFormat = listOf("Layer", "Start", "End", "Style", "Name", "MarginL", "MarginR", "MarginV", "Effect", "Text")
        val out = mutableListOf<Cue>()
        for (raw in lines) {
            val line = raw.trim()
            if (line.startsWith("Format:", ignoreCase = true) &&
                line.contains("Start", ignoreCase = true) && line.contains("Text", ignoreCase = true)) {
                dialogueFormat = line.substringAfter(":").trim().split(",").map { it.trim() }
                continue
            }
            if (!line.startsWith("Dialogue:", ignoreCase = true)) continue
            val body = line.substringAfter(":").trim()
            // Text 字段可能含逗号,最多切 format.size 段,最后一段收掉剩余逗号。
            val parts = body.split(",", limit = dialogueFormat.size)
            if (parts.size < dialogueFormat.size) continue
            val startIdx = dialogueFormat.indexOfFirst { it.equals("Start", true) }
            val endIdx = dialogueFormat.indexOfFirst { it.equals("End", true) }
            val textIdx = dialogueFormat.indexOfFirst { it.equals("Text", true) }
            if (startIdx < 0 || endIdx < 0 || textIdx < 0) continue
            val start = parseClock(parts[startIdx].trim())
            val end = parseClock(parts[endIdx].trim())
            val text = stripAssInline(parts[textIdx])
            if (start >= 0 && end > start && text.isNotEmpty()) {
                out.add(Cue(start, end, text))
            }
        }
        return out.sortedBy { it.startMs }
    }

    /** `HH:MM:SS,cc` / `HH:MM:SS.mmm` / `H:MM:SS.cc` -> 毫秒。 */
    private fun parseClock(raw: String): Long {
        val s = raw.trim()
        val m = CLOCK_RE.find(s) ?: return -1L
        val h = m.groupValues[1].toLongOrNull() ?: return -1L
        val min = m.groupValues[2].toLongOrNull() ?: return -1L
        val sec = m.groupValues[3].toLongOrNull() ?: return -1L
        var frac = m.groupValues[4]
        // ASS 是百分秒(1-2 位),SRT/VTT 是毫秒(3 位),统一成毫秒。
        frac = when {
            frac.length >= 3 -> frac.substring(0, 3)
            frac.length == 2 -> frac + "0"
            frac.length == 1 -> frac + "00"
            else -> "000"
        }
        return ((h * 60 + min) * 60 + sec) * 1000L + frac.toLong()
    }

    /** 去掉 SRT/VTT 里的 HTML 标签。 */
    private fun stripTags(text: String): String =
        text.replace(TAG_RE, "")

    /** 去掉 ASS 内联样式 `{\...}` 与换行标记 `\N`/`\n`。 */
    private fun stripAssInline(text: String): String =
        text.replace(ASS_INLINE_RE, "")
            .replace("\\N", "\n")
            .replace("\\n", "\n")
            .trim()
}
