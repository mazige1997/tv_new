package com.newtv.app

import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import org.json.JSONArray
import org.json.JSONObject
import xyz.doikki.videoplayer.exo.ExoMediaPlayerFactory
import xyz.doikki.videoplayer.ijk.IjkPlayer
import xyz.doikki.videoplayer.ijk.IjkPlayerFactory
import xyz.doikki.videoplayer.player.AbstractPlayer
import xyz.doikki.videoplayer.player.PlayerFactory
import xyz.doikki.videoplayer.player.VideoView
import xyz.doikki.videoplayer.render.SurfaceRenderViewFactory
import xyz.doikki.videoplayer.render.TextureRenderViewFactory

/**
 * 全屏播放页。Compose 只负责 UI 导航;真正的视频解码交给 player 模块
 * DKPlayer VideoView(EXO / IJK 由设置页决定),与旧工程播放内核一致。
 *
 * 遥控器/键盘语义(对齐旧工程 VodController + LivePlayActivity):
 * - 点播:上/下键 = 上一集/下一集;播完自动下一集;左右键 = seek。
 * - 直播:上对下键 = 上/下一台(跳过同名台的多线路);左右键 = 同台上/下一线路。
 * - 返回/媒体停止键退出。
 *
 * 入口参数(见 TvCoreModule.openPlayerWithList):
 *  - url / title / headers / parse : 当前播放地址及元信息
 *  - isLive : 直播源(触屏设备强制横屏 + 沉浸式全屏)
 *  - urls   : 直播当前频道的全部线路(JSON 数组)
 *  - itemsJson : 播放列表 JSON 数组。
 *      点播:[{name,url}]  每项一集的"原始 epUrl",切集时走 spider.playerContent 解析
 *      直播:[{name,urls:[...]}] 每项一台,urls 为该台多线路
 *  - index : 当前在 itemsJson 中的位置
 *  - siteKey/flag/vipFlags : 点播切集时重新解析所需上下文
 */
class PlayActivity : AppCompatActivity() {

    /** 播放列表条目。live 时 urls 为该台线路;vod 时 url 为该集原始 epUrl。 */
    private data class Item(val name: String, val url: String, val urls: List<String>)

    private var videoView: VideoView<AbstractPlayer>? = null
    private val handler = Handler(Looper.getMainLooper())
    private val items = mutableListOf<Item>()
    private var currentIndex = 0
    private var lineIndex = 0
    private var headers: HashMap<String, String>? = null
    private var title: String = ""
    private var isLive = false
    private var autoSwitch = false
    private var siteKey = ""
    private var flag = ""
    private var vipFlags = "[]"

    /** 从小窗进全屏时的续播起点(ms);0 表示从头播放。 */
    private var startPositionMs = 0L

    /** 已由UI 层解析好的首播地址(index -> url),避免首集重复解析。 */
    private val resolvedMap = HashMap<Int, String>()

    /** 当前是否正在切集/切台,避免重复解析 */
    private var switching = false

    /** 轻量原生控制栏:手机点击 + TV 遥控器共用,对应旧工程 VodController 的上/下集、上/下台 */
    private var controller: LinearLayout? = null
    private var progressView: SeekBar? = null
    private var timeView: TextView? = null
    private var infoView: TextView? = null
    private var statusView: TextView? = null
    private var prevBtn: Button? = null
    private var nextBtn: Button? = null
    private var speedBtn: Button? = null
    private var lockBtn: Button? = null
    // 对齐旧工程 VodController 的完整按钮组
    private var playPauseBtn: Button? = null
    private var retryBtn: Button? = null
    private var refreshBtn: Button? = null
    private var scaleBtn: Button? = null
    private var playerBtn: Button? = null
    private var seriesBtn: Button? = null
    private var screenBtn: Button? = null
    private var danmuBtn: Button? = null
    private var introBtn: Button? = null
    private var outroBtn: Button? = null
    private var lineBtn: Button? = null
    private val hideControllerRunnable = Runnable { controller?.visibility = View.GONE }

    // ---- 播放进阶:倍速 / 屏显(网速/分辨率/时间) / 锁屏 / 片头片尾跳过 ----
    private var speed = 1.0f
    private var screenDisplay = false
    private var locked = false
    private var introSkipSeconds = 0
    private var outroSkipSeconds = 0
    private var introSkipped = false
    /** 去广告开启时,m3u8 走本地代理,由 Rust m3u8 引擎过滤广告分片。 */
    private var purifyEnabled = false

    /** 当前播放内核类型:1=IJK 2=EXO 3=MDK 4=MPV(播放中可切换,对齐旧 play_player)。 */
    private var playerType = 2

    /** 画面比例(0~5,对齐 DKPlayer setScreenScaleType)。 */
    private var scale = 0

    private val scaleNames = arrayOf("默认", "16:9", "4:3", "铺满", "原始", "裁剪")
    private val playerNames = arrayOf("", "IJK", "EXO", "MDK", "MPV")

    // ---- 轻量自绘弹幕(替代 DanmakuFlameMaster) ----
    private var danmakuView: DanmakuView? = null
    private var danmuOpen = false
    private var danmuApi = ""

    // ---- 外挂字幕(SRT/ASS):系统文件选择器 + 自绘字幕层 ----
    private var subtitleView: SubtitleView? = null
    private var subtitleBtn: Button? = null
    private val requestLoadSubtitle = 1001

    private val speeds = floatArrayOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f)

    /** 每秒刷新屏显与片头片尾跳过判断,替代旧 VodController 的定时 Handler。 */
    private val statusRunnable = object : Runnable {
        override fun run() {
            try {
                updateStatus()
                handleIntroOutro()
                syncDanmakuPosition()
            } catch (_: Throwable) {
            }
            handler.postDelayed(this, 1000L)
        }
    }

    private val retryRunnable = Runnable {
        if (!autoSwitch || isFinishing) return@Runnable
        if (isLive) switchLine(1, wrap = true) else playNext(true)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        val url = intent.getStringExtra(EXTRA_URL).orEmpty()
        if (url.isEmpty() && intent.getStringExtra(EXTRA_ITEMS).isNullOrBlank()) {
            Toast.makeText(this, "播放地址为空", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        isLive = intent.getBooleanExtra(EXTRA_IS_LIVE, false)
        if (isTouchDevice()) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            enterImmersive()
        }

        headers = parseHeaders(intent.getStringExtra(EXTRA_HEADERS))
        siteKey = intent.getStringExtra(EXTRA_SITE_KEY).orEmpty()
        flag = intent.getStringExtra(EXTRA_FLAG).orEmpty()
        vipFlags = intent.getStringExtra(EXTRA_VIP_FLAGS).orEmpty().ifBlank { "[]" }
        startPositionMs = intent.getLongExtra(EXTRA_POSITION_MS, 0L).coerceAtLeast(0L)

        parseItems(intent.getStringExtra(EXTRA_ITEMS))
        val requestedIndex = intent.getIntExtra(EXTRA_INDEX, -1)
        currentIndex = if (requestedIndex in items.indices) requestedIndex else 0

        // 没有列表时退化为单 URL 播放(items 里放一条),保证旧调用仍可用。
        if (items.isEmpty()) {
            val urlsFromExtra = parseUrls(intent.getStringExtra(EXTRA_URLS))
            items.add(Item(title, "", urlsFromExtra.ifEmpty { listOf(url) }))
            currentIndex = 0
        }

        // 直播:定位当前线路,使首播地址与传入 url 一致。
        if (isLive) {
            val urls = items.getOrNull(currentIndex)?.urls.orEmpty()
            lineIndex = urls.indexOf(stripParsePrefix(url)).takeIf { it >= 0 } ?: 0
        } else if (url.isNotBlank()) {
            // 点播首集:UI 层已 playerContent 解析过,直接复用,避免重复网络请求。
            resolvedMap[currentIndex] = stripParsePrefix(url)
        }

        val cfg = AppPrefs.read(this)
        // 字段名与设置页 AppConfig 对齐;兼容旧键 play_type/play_scale/auto_switch_line。
        autoSwitch = readBool(cfg, "autoSwitch", "auto_switch_line", true)
        playerType = readInt(cfg, "player", "play_type", 2)
        // 四个内置内核:1=IJK 2=EXO 3=MDK 4=MPV(对齐旧项目 PlayerHelper)。
        // 每个分支只在真正选中时才引用对应 Factory 类,避免未选中内核的 so 被提前加载。
        val factory: PlayerFactory<*> = when (playerType) {
            1 -> IjkPlayerFactory.create()
            3 -> MdkPlayerFactory.create()
            4 -> MpvPlayerFactory.create()
            else -> ExoMediaPlayerFactory.create()
        }
        scale = readInt(cfg, "scale", "play_scale", 0).coerceIn(0, 5)

        // IJK 解码/边下边播/字幕配置注入(仅 IJK 内核读取;对齐旧 IjkMediaPlayer)。
        val ijkCodec = readInt(cfg, "ijkCodec", "ijk_codec", 1).coerceIn(0, 2)
        val edgeCache = readBool(cfg, "edgeCache", "ijk_cache", false)
        val subtitleOn = readBool(cfg, "subtitle", "subtitle_on", true)
        IjkPlayer.Config.apply(
            ijkCodec,
            edgeCache,
            subtitleOn,
            isLive,
            cacheDir.absolutePath
        )

        // 播放进阶设置:倍速/屏显/片头片尾,键名对齐新增的 AppConfig。
        speed = readFloat(cfg, "speed", "play_speed", 1.0f).coerceIn(0.25f, 4.0f)
        screenDisplay = readBool(cfg, "screenDisplay", "screen_display", false)
        introSkipSeconds = readInt(cfg, "introSkip", "intro_skip", 0).coerceIn(0, 3600)
        outroSkipSeconds = readInt(cfg, "outroSkip", "outro_skip", 0).coerceIn(0, 3600)
        purifyEnabled = readBool(cfg, "purify", "m3u8_purify", false)

        // 弹幕配置(旧 DANMU_OPEN / DANMU_API / 外观设置)。
        danmuOpen = readBool(cfg, "danmuOpen", "danmu_open", false)
        danmuApi = AppPrefs.optString(cfg, "danmuApi", "")
        val danmuAlpha = readInt(cfg, "danmuAlpha", "danmu_alpha", 100)
        val danmuSize = readInt(cfg, "danmuSize", "danmu_size", 100)
        val danmuSpeed = readInt(cfg, "danmuSpeed", "danmu_speed", 100)

        // 渲染方式:0=TextureView(默认),1=SurfaceView(对齐旧 PLAY_RENDER)。
        val renderType = readInt(cfg, "renderType", "play_render", 0)
        val renderFactory = if (renderType == 1)
            SurfaceRenderViewFactory.create() else TextureRenderViewFactory.create()

        @Suppress("UNCHECKED_CAST")
        val view = VideoView<AbstractPlayer>(this).apply {
            setPlayerFactory(factory as PlayerFactory<AbstractPlayer>)
            setRenderViewFactory(renderFactory)
            setScreenScaleType(scale)
            // 关键:真正注册状态监听,旧版定义了 retryRunnable 却从未注册,换线/播完下一集都是死的。
            addOnStateChangeListener(object : VideoView.SimpleOnStateChangeListener() {
                override fun onPlayStateChanged(playState: Int) {
                    when (playState) {
                        VideoView.STATE_PREPARED -> {
                            // 每次起播(含切集/切台)后重新应用倍速,避免被 setUrl 复位。
                            if (speed != 1.0f) videoView?.setSpeed(speed)
                            introSkipped = false
                        }
                        VideoView.STATE_PLAYING -> {
                            // 小窗进全屏续播:必须在 PLAYING(player真正就绪)后 seek。
                            // 之前在 PREPARED seek 太早,ExoPlayer 内部 prepare 会覆盖 seek 位置,
                            // 且立刻清零导致无重试机会 → 表现为从头播放。这里先取目标再清零防重复。
                            if (startPositionMs > 0L) {
                                val target = startPositionMs
                                startPositionMs = 0L
                                videoView?.seekTo(target)
                            }
                        }
                        VideoView.STATE_PLAYBACK_COMPLETED -> {
                            if (isLive) scheduleRetry() else playNext(true)
                        }
                        VideoView.STATE_ERROR -> scheduleRetry()
                    }
                }
            })
        }.also { videoView = it }

        val root = FrameLayout(this)
        root.addView(
            view,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        buildController(root)
        // 弹幕层:叠在视频之上、控制栏之下;仅点播且开启时挂载。
        if (danmuOpen && !isLive) {
            val dmView = DanmakuView(this).apply {
                configure(danmuAlpha, danmuSize, danmuSpeed)
                setOnTouchListener { _, _ -> false }
            }
            root.addView(
                dmView,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
            danmakuView = dmView
        }
        // 外挂字幕层:常规播放器都挂载,未加载字幕时隐藏,不干扰画面。
        val subView = SubtitleView(this).apply {
            visibility = View.GONE
        }
        root.addView(
            subView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
        )
        subtitleView = subView
        setContentView(root)

        // 点击画面切换控制栏显隐,与旧工程点击唤醒底部控制条一致。
        view.setOnClickListener { toggleController() }

        playCurrent()
        showController()
        handler.postDelayed(statusRunnable, 1000L)
    }

    /**
     * 代码构建底部控制栏(避免新增 XML 布局)。
     * 全尺寸适配:手机/平板/21~100寸电视共用一套逻辑,按屏幕 dp 自动放大
     * 触控目标与字号;控制栏分四层:进度条 + 信息行 + 主操作行 + 高级行。
     * 按钮按权重均分铺满整行(大屏按钮更宽、小屏自动收紧换行),不留右侧空白。
     * 触摸/鼠标可直接点击;按钮保持 Android 可聚焦,遥控器方向键可移动焦点。
     */
    private fun buildController(root: FrameLayout) {
        val config = resources.configuration
        val shortDp = kotlin.math.min(config.screenWidthDp, config.screenHeightDp)
        val longDp = kotlin.math.max(config.screenWidthDp, config.screenHeightDp)
        // 屏幕越大,目标越大:手机基准 1x;平板 1.3~1.5x;大 TV 1.7~2.0x。
        // 注意:局部命名 uiScale,避免遮蔽成员 scale(画面比例 0~5)导致编译错误。
        val uiScale = when {
            longDp >= 1600 || shortDp >= 1000 -> 2.0f
            longDp >= 1200 || shortDp >= 760 -> 1.55f
            longDp >= 900 || shortDp >= 520 -> 1.25f
            else -> 1.0f
        }
        val touch = config.touchscreen != Configuration.TOUCHSCREEN_NOTOUCH
        // 触摸设备再放大一点,保证指尖容错;遥控设备靠焦点边框+更大间距。
        val targetScale = if (touch) uiScale * 1.08f else uiScale
        val density = resources.displayMetrics.density
        fun dp(value: Float): Int = (value * targetScale * density).toInt()
        val pad = dp(12f)
        val buttonHeight = dp(46f)
        val buttonTextSize = 14f * targetScale
        val infoTextSize = 15f * uiScale
        val statusTextSize = 12f * uiScale

        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            // 底部渐变遮罩:由深到透明,不生硬遮挡画面。
            // v2:更平滑的底部遮罩,从 88% 到全透明,不生硬切割画面。
            background = GradientDrawable(
                GradientDrawable.Orientation.BOTTOM_TOP,
                intArrayOf(Color.parseColor("#E3060B14"), Color.parseColor("#00060B14"))
            )
            setPadding(pad, dp(24f), pad, pad)
        }

        // 进度行:SeekBar(可鼠标/触摸拖动) + 时间文本;直播隐藏整行。
        val progressRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        progressView = SeekBar(this).apply {
            max = 1000
            progress = 0
            visibility = if (isLive) View.GONE else View.VISIBLE
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                .apply { rightMargin = dp(10f) }
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, value: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    val duration = videoView?.duration ?: 0L
                    // DKPlayer VideoView.seekTo 参数是 Long(毫秒),与播放器内部时间单位一致。
                    if (duration > 0) videoView?.seekTo(duration * value / 1000L)
                    showController()
                }

                override fun onStartTrackingTouch(sb: SeekBar?) = showController()
                override fun onStopTrackingTouch(sb: SeekBar?) = showController()
            })
        }
        timeView = TextView(this).apply {
            setTextColor(Color.parseColor("#B8C4D9"))
            textSize = statusTextSize
            maxLines = 1
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        progressRow.addView(progressView)
        progressRow.addView(timeView)

        val infoRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        infoView = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = infoTextSize
            maxLines = 1
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                .apply { rightMargin = dp(8f) }
        }
        statusView = TextView(this).apply {
            setTextColor(Color.parseColor("#FFD54F"))
            textSize = statusTextSize
            maxLines = 1
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        infoRow.addView(infoView)
        infoRow.addView(statusView)

        fun buttonBackground(): StateListDrawable {
            // DESIGN SYSTEM v2:与全站统一的主色 #2563EB / 深底 #1E293B / 边 #334155。
            // 焦点态用主色实心 + 亮边,普通态深底细边,层次更克制。
            fun shape(focused: Boolean): GradientDrawable = GradientDrawable().apply {
                cornerRadius = dp(12f).toFloat()
                setColor(Color.parseColor(if (focused) "#2563EB" else "#1E293B"))
                setStroke(
                    dp(1f),
                    Color.parseColor(if (focused) "#93C5FD" else "#334155")
                )
            }
            return StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_focused), shape(true))
                addState(intArrayOf(android.R.attr.state_pressed), shape(true))
                addState(intArrayOf(), shape(false))
            }
        }

        fun newButton(text: String): Button = Button(this).apply {
            this.text = text
            // setAllCaps/setMinHeight 显式调用:部分 TextView setter 没有对应 getter,
            // 不依赖 Kotlin 合成属性,避免不同 compileSdk 下的编译差异。
            setAllCaps(false)
            setMinHeight(buttonHeight)
            minimumWidth = 0
            textSize = buttonTextSize
            setTextColor(Color.WHITE)
            // v2:字重加粗,按钮标签更清晰。
            setTypeface(null, android.graphics.Typeface.BOLD)
            background = buttonBackground()
            setPadding(dp(8f), 0, dp(8f), 0)
            isFocusable = true
            isClickable = true
            maxLines = 1
        }

        val back = newButton("返回")
        prevBtn = newButton(if (isLive) "上一台" else "上一集")
        nextBtn = newButton(if (isLive) "下一台" else "下一集")
        speedBtn = newButton("倍速 ${formatSpeed(speed)}")
        lockBtn = newButton("锁定")
        subtitleBtn = newButton("字幕")

        // 主操作行:对齐旧工程 play_btn_group。
        playPauseBtn = newButton("暂停")
        seriesBtn = newButton("选集")
        // 高级行:对齐旧工程 play_advanced_group。
        retryBtn = newButton("重试")
        refreshBtn = newButton("刷新")
        scaleBtn = newButton("比例 ${scaleNames[scale]}")
        playerBtn = newButton("内核 ${playerNames.getOrElse(playerType) { "EXO" }}")
        screenBtn = newButton(if (screenDisplay) "屏显开" else "屏显关")
        introBtn = newButton(
            if (introSkipSeconds > 0) "片头${introSkipSeconds}s" else "片头"
        )
        outroBtn = newButton(
            if (outroSkipSeconds > 0) "片尾${outroSkipSeconds}s" else "片尾"
        )
        lineBtn = newButton("线路")
        // 弹幕按钮:只在弹幕视图已挂载时创建(设置页开启弹幕后进入播放才有),
        // 展示位置在"更多"高级设置弹窗内。
        if (danmakuView != null && danmuBtn == null) {
            danmuBtn = newButton("弹幕")
        }

        bar.addView(progressRow)
        bar.addView(infoRow)

        if (isLive) {
            // 直播:单行铺满;弹幕/字幕/选集/片头片尾与直播无关,不展示。
            addWeightRows(
                bar,
                listOf(back, prevBtn!!, nextBtn!!, lineBtn!!, refreshBtn!!, lockBtn!!),
                buttonHeight,
                maxPerRow = if (longDp >= 620) 6 else 3
            )
        } else {
            // 主操作行:用户明确要求只保留常用项(上一集/下一集/暂停/选集/重播),
            // 返回+更多收尾;其余全部收进"更多"高级弹窗(showAdvancedDialog)。
            val replayBtn = newButton("重播")
            replayBtn.setOnClickListener {
                // 重播:从头播放当前集(区别于高级面板里的"刷新"保进度重载)。
                videoView?.seekTo(0L)
                videoView?.start()
                showController()
            }
            val moreBtn = newButton("更多")
            moreBtn.setOnClickListener { showAdvancedDialog() }
            addWeightRows(
                bar,
                listOf(playPauseBtn!!, prevBtn!!, nextBtn!!, seriesBtn!!, replayBtn, back, moreBtn),
                buttonHeight,
                maxPerRow = if (longDp >= 620) 7 else 4
            )
        }

        back.setOnClickListener { finish() }
        playPauseBtn?.setOnClickListener {
            if (videoView?.isPlaying == true) videoView?.pause() else videoView?.start()
            updateButtonLabels()
            showController()
        }
        prevBtn?.setOnClickListener {
            if (isLive) switchChannel(-1) else playPrevious()
            showController()
        }
        nextBtn?.setOnClickListener {
            if (isLive) switchChannel(1) else playNext(false)
            showController()
        }
        seriesBtn?.setOnClickListener { showEpisodeDialog() }
        speedBtn?.setOnClickListener {
            // FloatArray.indexOf 在新 Kotlin 被隐藏,用 indexOfFirst 替代。
            val idx = speeds.indexOfFirst { it == speed }.let { if (it < 0) 2 else it }
            speed = speeds[(idx + 1) % speeds.size]
            videoView?.setSpeed(speed)
            persistCfg("speed" to speed)
            updateButtonLabels()
            showController()
        }
        lockBtn?.setOnClickListener { toggleLock() }
        subtitleBtn?.setOnClickListener { openSubtitlePicker() }
        retryBtn?.setOnClickListener {
            // 重试:丢弃已解析地址,重新走 spider.playerContent 解析并起播(对齐旧 replay(true))。
            resolvedMap.remove(currentIndex)
            playCurrent()
            showController()
        }
        refreshBtn?.setOnClickListener {
            // 刷新:保持当前地址与进度重新起播(对齐旧 replay(false))。
            videoView?.replay(false)
            showController()
        }
        scaleBtn?.setOnClickListener {
            scale = (scale + 1) % scaleNames.size
            videoView?.setScreenScaleType(scale)
            persistCfg("scale" to scale)
            updateButtonLabels()
            Toast.makeText(this, "画面比例:${scaleNames[scale]}", Toast.LENGTH_SHORT).show()
            showController()
        }
        playerBtn?.setOnClickListener {
            // 切换内核:1=IJK 2=EXO 3=MDK 4=MPV 循环;setUrl 重建播放器时使用新 Factory。
            playerType = if (playerType in 1..3) playerType + 1 else 1
            videoView?.setPlayerFactory(makeFactory(playerType))
            persistCfg("player" to playerType)
            updateButtonLabels()
            playCurrent()
            Toast.makeText(this, "播放内核:${playerNames.getOrElse(playerType) { "EXO" }}", Toast.LENGTH_SHORT).show()
            showController()
        }
        screenBtn?.setOnClickListener {
            screenDisplay = !screenDisplay
            persistCfg("screenDisplay" to screenDisplay)
            updateButtonLabels()
            showController()
        }
        danmuBtn?.setOnClickListener {
            val dm = danmakuView
            if (dm == null) {
                Toast.makeText(this, "请在设置中开启弹幕", Toast.LENGTH_SHORT).show()
            } else {
                dm.visibility = if (dm.visibility == View.VISIBLE) View.GONE else View.VISIBLE
                updateButtonLabels()
            }
            showController()
        }
        introBtn?.setOnClickListener {
            // 片头标记:取当前进度(仅前半段可设),对齐旧 VodController play_time_start。
            val duration = videoView?.duration ?: 0L
            val pos = videoView?.currentPosition ?: 0L
            if (duration <= 0 || pos > duration / 2) {
                Toast.makeText(this, "请在片头时段点击标记", Toast.LENGTH_SHORT).show()
            } else {
                introSkipSeconds = (pos / 1000L).toInt()
                persistCfg("introSkip" to introSkipSeconds)
                updateButtonLabels()
                Toast.makeText(this, "片头跳过:${introSkipSeconds}s", Toast.LENGTH_SHORT).show()
            }
            showController()
        }
        outroBtn?.setOnClickListener {
            // 片尾标记:取剩余时长(仅后半段可设),对齐旧 VodController play_time_end。
            val duration = videoView?.duration ?: 0L
            val pos = videoView?.currentPosition ?: 0L
            if (duration <= 0 || pos < duration / 2) {
                Toast.makeText(this, "请在片尾时段点击标记", Toast.LENGTH_SHORT).show()
            } else {
                outroSkipSeconds = ((duration - pos) / 1000L).toInt()
                persistCfg("outroSkip" to outroSkipSeconds)
                updateButtonLabels()
                Toast.makeText(this, "片尾跳过:${outroSkipSeconds}s", Toast.LENGTH_SHORT).show()
            }
            showController()
        }
        lineBtn?.setOnClickListener {
            // 直播线路改为弹窗点选(对齐点播"选集"),而非静默切下一条——用户能看到全部线路并主动选择。
            showLineDialog()
            showController()
        }

        root.addView(
            bar,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
        )
        controller = bar
        updateButtonLabels()
    }

    /** 内核类型 -> Factory(与 onCreate 的初始化逻辑一致)。 */
    @Suppress("UNCHECKED_CAST")
    private fun makeFactory(type: Int): PlayerFactory<AbstractPlayer> = when (type) {
        1 -> IjkPlayerFactory.create()
        3 -> MdkPlayerFactory.create()
        4 -> MpvPlayerFactory.create()
        else -> ExoMediaPlayerFactory.create()
    } as PlayerFactory<AbstractPlayer>

    /**
     * 按钮行:每个按钮 weight=1 等分铺满整行,超过 maxPerRow 自动换行。
     * 大屏一行放更多、按钮更宽;小屏收紧换行,消除右侧空白。
     */
    /**
     * 高级设置弹窗:倍速/比例/内核/重试/刷新/屏显/字幕/弹幕/片头/片尾/锁定。
     * 用户要求主操作行只留常用项,其余收纳于此;按钮对象复用 buildController
     * 创建的实例(监听/文案更新逻辑不变),打开时从控制栏挪进弹窗网格。
     */
    private fun showAdvancedDialog() {
        val density = resources.displayMetrics.density
        val longDp = kotlin.math.max(
            resources.configuration.screenWidthDp,
            resources.configuration.screenHeightDp
        )
        val advanced = mutableListOf(
            speedBtn!!, scaleBtn!!, playerBtn!!, retryBtn!!, refreshBtn!!,
            screenBtn!!, subtitleBtn!!, introBtn!!, outroBtn!!, lockBtn!!
        )
        // 弹幕按钮只在弹幕视图已挂载时展示(设置页开启弹幕后进入播放才有)。
        if (danmakuView != null) danmuBtn?.let { advanced.add(it) }
        val grid = android.widget.GridLayout(this).apply {
            columnCount = if (longDp >= 620) 4 else 3
            setPadding((16 * density).toInt(), (12 * density).toInt(), (16 * density).toInt(), 0)
        }
        for (b in advanced) {
            (b.parent as? android.view.ViewGroup)?.removeView(b)
            b.layoutParams = android.widget.GridLayout.LayoutParams().apply {
                columnSpec = android.widget.GridLayout.spec(
                    android.widget.GridLayout.UNDEFINED, 1f
                )
                width = 0
                setMargins(
                    (4 * density).toInt(), (4 * density).toInt(),
                    (4 * density).toInt(), (4 * density).toInt()
                )
            }
            grid.addView(b)
        }
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("高级设置")
            .setView(grid)
            .setNegativeButton("关闭", null)
            .show()
    }

    private fun addWeightRows(
        bar: LinearLayout,
        buttons: List<Button>,
        height: Int,
        maxPerRow: Int
    ) {
        var i = 0
        while (i < buttons.size) {
            val chunk = buttons.subList(i, kotlin.math.min(i + maxPerRow, buttons.size))
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            chunk.forEachIndexed { idx, b ->
                b.layoutParams = LinearLayout.LayoutParams(0, height, 1f).apply {
                    if (idx != chunk.lastIndex) rightMargin = dp6()
                }
                row.addView(b)
            }
            bar.addView(
                row,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp6() }
            )
            i += maxPerRow
        }
    }

    private fun dp6(): Int = (6f * resources.displayMetrics.density).toInt()

    /** 同步按钮文案:倍速/比例/内核/屏显/弹幕/片头片尾/播放暂停。 */
    private fun updateButtonLabels() {
        speedBtn?.text = "倍速 ${formatSpeed(speed)}"
        scaleBtn?.text = "比例 ${scaleNames.getOrElse(scale) { "默认" }}"
        playerBtn?.text = "内核 ${playerNames.getOrElse(playerType) { "EXO" }}"
        screenBtn?.text = if (screenDisplay) "屏显开" else "屏显关"
        danmuBtn?.text = when (danmakuView?.visibility) {
            View.VISIBLE -> "弹幕开"
            else -> "弹幕关"
        }
        introBtn?.text = if (introSkipSeconds > 0) "片头${introSkipSeconds}s" else "片头"
        outroBtn?.text = if (outroSkipSeconds > 0) "片尾${outroSkipSeconds}s" else "片尾"
        playPauseBtn?.text = if (videoView?.isPlaying == true) "暂停" else "播放"
    }

    /** 写回设置(键名与设置页 AppConfig 对齐),供比例/内核/倍速/片头片尾/屏显持久化。 */
    private fun persistCfg(vararg pairs: Pair<String, Any>) {
        try {
            val cfg = AppPrefs.read(this)
            for ((k, v) in pairs) {
                when (v) {
                    is Int -> cfg.put(k, v)
                    is Float -> cfg.put(k, v.toDouble())
                    is Boolean -> cfg.put(k, v)
                    is String -> cfg.put(k, v)
                }
            }
            AppPrefs.write(this, cfg)
        } catch (_: Throwable) {
        }
    }

    /**
     * 选集弹窗(对齐旧工程 showEpisodeDialog):GridLayout 自适应列数,
     * 当前集高亮,遥控器可聚焦方向键移动,触摸/鼠标直接点击。
     */
    private fun showEpisodeDialog() {
        if (items.isEmpty()) {
            Toast.makeText(this, "没有可选集数", Toast.LENGTH_SHORT).show()
            return
        }
        val config = resources.configuration
        val longDp = kotlin.math.max(config.screenWidthDp, config.screenHeightDp)
        val density = resources.displayMetrics.density
        val cols = when {
            longDp >= 1600 -> 10
            longDp >= 1200 -> 8
            longDp >= 900 -> 6
            else -> 4
        }
        val grid = android.widget.GridLayout(this).apply {
            columnCount = cols
            setPadding((16 * density).toInt(), (12 * density).toInt(), (16 * density).toInt(), (12 * density).toInt())
        }
        items.forEachIndexed { i, item ->
            val b = Button(this).apply {
                text = item.name
                setAllCaps(false)
                setMinHeight((44 * density).toInt())
                textSize = 13f
                maxLines = 1
                setTextColor(if (i == currentIndex) Color.WHITE else Color.parseColor("#B8C4D9"))
                background = GradientDrawable().apply {
                    cornerRadius = 10f * density
                    setColor(
                        Color.parseColor(
                            if (i == currentIndex) "#2E6BE6" else "#26344E"
                        )
                    )
                    setStroke(
                        (1 * density).toInt(),
                        Color.parseColor(if (i == currentIndex) "#9FC1FF" else "#3D4E6E")
                    )
                }
                isFocusable = true
                isClickable = true
                layoutParams = android.widget.GridLayout.LayoutParams().apply {
                    columnSpec = android.widget.GridLayout.spec(
                        android.widget.GridLayout.UNDEFINED, 1f
                    )
                    setMargins((4 * density).toInt(), (4 * density).toInt(), (4 * density).toInt(), (4 * density).toInt())
                    width = 0
                }
            }
            grid.addView(b)
        }
        val scroll = android.widget.ScrollView(this)
        scroll.addView(grid)
        val dialog = androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("选集(${currentIndex + 1}/${items.size})")
            .setView(scroll)
            .setNegativeButton("关闭", null)
            .create()
        for (i in 0 until grid.childCount) {
            val b = grid.getChildAt(i) as Button
            b.setOnClickListener {
                dialog.dismiss()
                if (i != currentIndex) {
                    currentIndex = i
                    playCurrent()
                }
            }
        }
        dialog.show()
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.8f).toInt(),
            (resources.displayMetrics.heightPixels * 0.7f).toInt()
        )
    }

    /** 直播:线路选择弹窗(对齐 showEpisodeDialog),列出当前台全部线路供点选。 */
    private fun showLineDialog() {
        val urls = items.getOrNull(currentIndex)?.urls.orEmpty()
        if (urls.isEmpty()) {
            Toast.makeText(this, "当前频道暂无可选线路", Toast.LENGTH_SHORT).show()
            return
        }
        val config = resources.configuration
        val longDp = kotlin.math.max(config.screenWidthDp, config.screenHeightDp)
        val density = resources.displayMetrics.density
        val cols = when {
            longDp >= 1600 -> 10
            longDp >= 1200 -> 8
            longDp >= 900 -> 6
            else -> 4
        }
        val grid = android.widget.GridLayout(this).apply {
            columnCount = cols
            setPadding((16 * density).toInt(), (12 * density).toInt(), (16 * density).toInt(), (12 * density).toInt())
        }
        urls.forEachIndexed { i, _ ->
            val b = Button(this).apply {
                text = "线路${i + 1}"
                setAllCaps(false)
                setMinHeight((44 * density).toInt())
                textSize = 13f
                maxLines = 1
                setTextColor(if (i == lineIndex) Color.WHITE else Color.parseColor("#B8C4D9"))
                background = GradientDrawable().apply {
                    cornerRadius = 10f * density
                    setColor(Color.parseColor(if (i == lineIndex) "#2E6BE6" else "#26344E"))
                    setStroke((1 * density).toInt(), Color.parseColor(if (i == lineIndex) "#9FC1FF" else "#3D4E6E"))
                }
                isFocusable = true
                isClickable = true
                layoutParams = android.widget.GridLayout.LayoutParams().apply {
                    columnSpec = android.widget.GridLayout.spec(android.widget.GridLayout.UNDEFINED, 1f)
                    setMargins((4 * density).toInt(), (4 * density).toInt(), (4 * density).toInt(), (4 * density).toInt())
                    width = 0
                }
            }
            grid.addView(b)
        }
        val scroll = android.widget.ScrollView(this)
        scroll.addView(grid)
        val name = items.getOrNull(currentIndex)?.name.orEmpty()
        val dialog = androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("线路 · $name")
            .setView(scroll)
            .setNegativeButton("关闭", null)
            .create()
        for (i in 0 until grid.childCount) {
            val b = grid.getChildAt(i) as Button
            b.setOnClickListener {
                dialog.dismiss()
                if (i != lineIndex) {
                    handler.removeCallbacks(retryRunnable)
                    lineIndex = i
                    playCurrent()
                    showController()
                }
            }
        }
        dialog.show()
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.8f).toInt(),
            (resources.displayMetrics.heightPixels * 0.7f).toInt()
        )
    }

    private fun showController() {
        controller?.visibility = View.VISIBLE
        updateControllerInfo()
        handler.removeCallbacks(hideControllerRunnable)
        handler.postDelayed(hideControllerRunnable, 5000L)
        // 遥控器唤醒控制栏时,焦点落回第一个操作按钮;触摸/鼠标点击不受影响。
        if (controller?.findFocus() == null) prevBtn?.requestFocus()
    }

    private fun toggleController() {
        if (controller?.visibility == View.VISIBLE) {
            controller?.visibility = View.GONE
            handler.removeCallbacks(hideControllerRunnable)
        } else {
            showController()
        }
    }

    private fun updateControllerInfo() {
        val idx = currentIndex + 1
        val total = items.size
        val info = if (isLive) {
            val lineInfo = items.getOrNull(currentIndex)?.urls?.size?.let { " · 线路${lineIndex + 1}/$it" } ?: ""
            "${items.getOrNull(currentIndex)?.name.orEmpty()} ($idx/$total)$lineInfo"
        } else {
            "${items.getOrNull(currentIndex)?.name.orEmpty()} ($idx/$total)"
        }
        infoView?.text = info
    }

    /** 屏显:进度/实时网速 / 分辨率 / 时间,对齐旧 VodController.myRunnable2。 */
    private fun updateStatus() {
        // 播放/暂停按钮文案跟随实际播放状态(外部暂停/续播也能同步)。
        updateButtonLabels()
        // 进度条只对点播展示;直播没有固定时长,不显示。
        if (isLive) {
            progressView?.visibility = View.GONE
            timeView?.visibility = View.GONE
        } else {
            val duration = videoView?.duration ?: 0L
            val position = videoView?.currentPosition ?: 0L
            val show = controller?.visibility == View.VISIBLE
            progressView?.visibility = if (show) View.VISIBLE else View.GONE
            timeView?.visibility = progressView?.visibility ?: View.GONE
            if (duration > 0) {
                progressView?.max = 1000
                progressView?.progress = ((position * 1000L) / duration).toInt().coerceIn(0, 1000)
                timeView?.text = "${formatTime(position)} / ${formatTime(duration)}"
            } else {
                // 流尚未就绪:保持进度条占位,时间显示占位符避免布局跳动。
                progressView?.progress = 0
                timeView?.text = "--:-- / --:--"
            }
        }
        if (!screenDisplay) {
            statusView?.visibility = View.GONE
            return
        }
        statusView?.visibility = View.VISIBLE
        val size = videoView?.videoSize
        val resolution = if (size != null && size.size >= 2) "${size[0]}x${size[1]}" else "----"
        val bps = videoView?.tcpSpeed ?: 0L
        val netSpeed = formatSpeed(bps)
        val time = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
            .format(java.util.Date())
        statusView?.text = "$time · $resolution · $netSpeed"
    }

    /** 弹幕/字幕跟随播放进度:每秒把 currentPosition 同步给覆盖层。 */
    private fun syncDanmakuPosition() {
        val pos = videoView?.currentPosition ?: 0L
        danmakuView?.setMediaPosition(pos)
        subtitleView?.update(pos)
    }

    /** 毫秒 -> "HH:MM:SS" 或 "MM:SS"。 */
    private fun formatTime(ms: Long): String {
        val total = ms / 1000
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) String.format(java.util.Locale.US, "%d:%02d:%02d", h, m, s)
        else String.format(java.util.Locale.US, "%02d:%02d", m, s)
    }

    /** 播放速度展示:IJK/EXO 返回的 getSpeed 单位与设置一致,统一格式化为 x 倍。 */
    private fun formatSpeed(value: Float): String =
        if (value == 1.0f) "1.0x" else String.format(java.util.Locale.US, "%.2fx", value)

    /** 网速字节/秒 -> 可读文本。 */
    private fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0) return "0 KB/s"
        return when {
            bytesPerSec >= 1024 * 1024 -> String.format(
                java.util.Locale.US, "%.1f MB/s", bytesPerSec / (1024 * 1024f)
            )
            else -> String.format(java.util.Locale.US, "%.0f KB/s", bytesPerSec / 1024f)
        }
    }

    /** 锁屏:锁定后隐藏控制栏,上下左右键不再切集/seek,避免误触;方向键确认键解锁。 */
    private fun toggleLock() {
        locked = !locked
        lockBtn?.text = if (locked) "解锁" else "锁定"
        if (locked) {
            controller?.visibility = View.GONE
            Toast.makeText(this, "已锁定,按菜单键或点解锁按钮解除", Toast.LENGTH_SHORT).show()
        } else {
            showController()
        }
    }

    /**
     * 片头片尾:播放到片头秒数内提供"跳过片头"按钮;
     * 片尾倒计时进入后自动下一集,对齐旧 VodController 的 mPlayerTimeSkipBtn。
     */
    private fun handleIntroOutro() {
        if (isLive) return
        val duration = videoView?.duration ?: 0L
        val pos = videoView?.currentPosition ?: 0L
        if (introSkipSeconds > 0 && !introSkipped && pos in 1L until (introSkipSeconds * 1000L)) {
            introSkipped = true
            speedBtn?.post {
                Toast.makeText(this, "片头跳过已启用", Toast.LENGTH_SHORT).show()
            }
            videoView?.seekTo((introSkipSeconds * 1000L).coerceAtMost(duration))
        }
        if (outroSkipSeconds > 0 && duration > 0) {
            val tailStart = duration - outroSkipSeconds * 1000L
            if (pos >= tailStart && pos < duration) {
                handler.removeCallbacks(retryRunnable)
                playNext(false)
            }
        }
    }

    /** 播放当前列表项。点播需走 spider.playerContent 解析原始 epUrl。 */
    private fun playCurrent() {
        val item = items.getOrNull(currentIndex) ?: return
        if (switching) return
        switching = true
        handler.removeCallbacks(retryRunnable)
        try {
            if (isLive) {
                val target = item.urls.getOrNull(lineIndex) ?: item.urls.firstOrNull().orEmpty()
                playUrl(stripParsePrefix(target), headers)
            } else {
                // 点播:优先用UI 层已解析的首播地址;切集时才走 spider.playerContent 解析原始 epUrl。
                val cached = resolvedMap[currentIndex]
                if (!cached.isNullOrBlank()) {
                    playUrl(cached, headers)
                } else {
                    val raw = item.url.ifBlank { item.urls.firstOrNull().orEmpty() }
                    if (siteKey.isNotBlank() && raw.isNotBlank()) {
                        val result = try {
                            SiteRepository.get().player(siteKey, flag, raw, vipFlags)
                        } catch (_: Throwable) {
                            ""
                        }
                        val obj = try { JSONObject(result) } catch (_: Throwable) { JSONObject() }
                        val parsed = obj.optString("url").ifBlank { obj.optString("playUrl") }
                        val hdr = obj.optJSONObject("header") ?: obj.optJSONObject("headers")
                        val finalUrl = if (parsed.isNotBlank()) parsed else stripParsePrefix(raw)
                        val finalHeaders = hdr?.let { parseHeaders(it.toString()) } ?: headers
                        resolvedMap[currentIndex] = stripParsePrefix(finalUrl)
                        playUrl(stripParsePrefix(finalUrl), finalHeaders)
                    } else {
                        playUrl(stripParsePrefix(raw), headers)
                    }
                }
            }
        } finally {
            switching = false
        }
    }

    private fun playUrl(url: String, hdr: HashMap<String, String>?) {
        if (url.isBlank()) return
        val finalUrl = if (purifyEnabled && url.contains(".m3u8", ignoreCase = true)) {
            toPurifyProxy(url, hdr)
        } else {
            url
        }
        // 关键:DKPlayer 的 setUrl 只改 mUrl 字段,不会重新加载播放器;
        // 而 start() 在播放态(isInPlaybackState)只 resume 旧流,不会用新 mUrl prepare。
        // 实测(adb 切台):信息行 index 变了但画面停在原频道,PesReader 序号连续无新 prepare。
        // 必须用 replay(true):内部 mMediaPlayer.reset()+startPrepare 会重新 setDataSource
        // 到新 mUrl;EXO keepRenderViewOnReset=true 保留 renderView 不黑屏,IJK/MDK/MPV
        // 走 startPrepare(true,true) rebind renderView 同样生效。首次播放 mMediaPlayer
        // 为 null 时 replay 会退回 start()->startPlay() 正常起播。此修复同时覆盖直播切台
        // 与点播切集(共用此入口,此前切集同样从未真正换 URL)。
        videoView?.setUrl(finalUrl, hdr)
        videoView?.replay(true)
        loadDanmakuForCurrent()
    }

    /** 按当前点播标题与集数加载弹幕(对齐旧 DanmuLoadController.check)。 */
    private fun loadDanmakuForCurrent() {
        val dm = danmakuView ?: return
        DanmakuLoader.cancel()
        dm.stop()
        // 集数:从当前项名字里抽取数字,抽不到用 1。
        val episode = extractEpisodeNumber(items.getOrNull(currentIndex)?.name.orEmpty())
        DanmakuLoader.load(danmuApi, title.ifBlank { items.getOrNull(currentIndex)?.name.orEmpty() }, episode,
            object : DanmakuLoader.Callback {
                override fun onXml(xml: String) {
                    if (isFinishing || danmakuView == null) return
                    val parsed = try {
                        com.newtv.core.NativeCore.parseDanmuXml(xml, 0L) ?: "[]"
                    } catch (_: Throwable) {
                        "[]"
                    }
                    danmakuView?.load(parsed)
                    danmakuView?.start()
                }
                override fun onFailed(reason: String) {
                    // 无弹幕不影响播放,静默处理(旧项目也是加载失败即关闭弹幕)。
                }
            })
    }

    private fun extractEpisodeNumber(name: String): String {
        val m = Regex("[0-9]+").find(name) ?: return "1"
        return m.value
    }

    /** 打开系统文件选择器挑选外挂字幕(.srt/.ass/.ssa/.vtt)。 */
    private fun openSubtitlePicker() {
        try {
            val intent = android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(android.content.Intent.CATEGORY_OPENABLE)
                type = "*/*"
                putExtra(
                    android.content.Intent.EXTRA_MIME_TYPES,
                    arrayOf("application/x-subrip", "text/plain", "text/vtt", "application/octet-stream")
                )
            }
            startActivityForResult(intent, requestLoadSubtitle)
        } catch (t: Throwable) {
            Toast.makeText(this, "无法打开字幕选择器", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: android.content.Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != requestLoadSubtitle || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        try {
            // 从 Uri 查询展示名(OpenableColumns),失败回退 lastPathSegment。
            val name = try {
                val cursor = contentResolver.query(uri, null, null, null, null)
                cursor?.use {
                    val idx = it.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && it.moveToFirst()) it.getString(idx) else null
                }
            } catch (_: Throwable) { null } ?: uri.lastPathSegment.orEmpty()
            if (!name.contains('.') || !name.substringAfterLast('.').lowercase().let {
                    it == "srt" || it == "ass" || it == "ssa" || it == "vtt"
                }) {
                Toast.makeText(this, "请选择 .srt/.ass/.ssa/.vtt 字幕文件", Toast.LENGTH_SHORT).show()
                return
            }
            val text = contentResolver.openInputStream(uri)?.use { it.bufferedReader(Charsets.UTF_8).readText() }
                ?: ""
            var cues = SubtitleEngine.parse(text)
            // 中文 ASS/SRT 常为 GBK 编码,UTF-8 解析为空时按 GBK 再试。
            if (cues.isEmpty()) {
                val gbk = contentResolver.openInputStream(uri)?.use {
                    it.bufferedReader(java.nio.charset.Charset.forName("GBK")).readText()
                } ?: ""
                cues = SubtitleEngine.parse(gbk)
            }
            if (cues.isEmpty()) {
                Toast.makeText(this, "字幕解析失败或内容为空", Toast.LENGTH_SHORT).show()
                return
            }
            subtitleView?.load(cues)
            Toast.makeText(this, "已加载字幕:${name}", Toast.LENGTH_SHORT).show()
        } catch (t: Throwable) {
            Toast.makeText(this, "字幕读取失败:${t.message ?: ""}", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * 去广告代理:把 m3u8 首播地址改写到本地 server 的 /proxy?go=live&type=m3u8,
     * ServerBridge 会用 Rust m3u8 引擎过滤广告分片,并把分片地址也重写为本地代理。
     * 本地 server 未就绪时回退原地址,避免黑屏。
     */
    private fun toPurifyProxy(url: String, hdr: HashMap<String, String>?): String {
        if (!com.newtv.core.NativeCore.available) return url
        return try {
            // 用实际绑定端口：9978 被占用时 rust 会分配其他端口，硬编码常量会让代理 URL 失效。
            val sb = StringBuilder(com.github.tvbox.kt.server.RemoteServer.getLoadAddress() +
                "proxy?go=live&type=m3u8&url=")
            sb.append(java.net.URLEncoder.encode(url, "UTF-8"))
            hdr?.get("User-Agent")?.let {
                sb.append("&ua=").append(java.net.URLEncoder.encode(it, "UTF-8"))
            }
            hdr?.get("Referer")?.let {
                sb.append("&referer=").append(java.net.URLEncoder.encode(it, "UTF-8"))
            }
            sb.toString()
        } catch (_: Throwable) {
            url
        }
    }

    /** 点播:下一集。manual=false 表示播完自动续播,到末尾结束。 */
    private fun playNext(manual: Boolean) {
        val next = currentIndex + 1
        if (next >= items.size) {
            if (manual) Toast.makeText(this, "已经是最后一集了", Toast.LENGTH_SHORT).show()
            else finish()
            return
        }
        currentIndex = next
        playCurrent()
    }

    private fun playPrevious() {
        val prev = currentIndex - 1
        if (prev < 0) {
            Toast.makeText(this, "已经是第一集了", Toast.LENGTH_SHORT).show()
            return
        }
        currentIndex = prev
        playCurrent()
    }

    /**
     * 直播:切台。上下键切到"下一台/上一台",跳过同名台的多线路条目。
 * items 每项已经是"一台"(urls 为该台多线路),因此 index±1 天然就是下一台,
     * 不会停在同台的另一个线路。仅当数据源把同一台拆成多条 item 时才需跳过同名。
     */
    private fun switchChannel(direction: Int) {
        if (items.size < 2) {
            Toast.makeText(this, "没有其他频道", Toast.LENGTH_SHORT).show()
            return
        }
        // 手动切台:先撤销 autoSwitch 挂起的自动换线,否则它会紧接着 switchLine()
        // 再次 playCurrent(),与本次切台的异步 prepare 竞争,导致画面停在旧帧(用户感觉"卡住")。
        handler.removeCallbacks(retryRunnable)
        val currentName = items.getOrNull(currentIndex)?.name.orEmpty()
        var idx = currentIndex
        val guard = items.size
        for (step in 0 until guard) {
            idx = (idx + direction + items.size) % items.size
            val name = items.getOrNull(idx)?.name.orEmpty()
            if (name != currentName || currentName.isEmpty()) break
        }
        currentIndex = idx
        lineIndex = 0
        playCurrent()
        showController()
    }

    /** 直播:切同台线路(左右键/自动重试共用)。manual=true 表示用户主动切,撤销挂起的重试防竞争。 */
    private fun switchLine(direction: Int, wrap: Boolean, manual: Boolean = false) {
        if (manual) handler.removeCallbacks(retryRunnable)
        val urls = items.getOrNull(currentIndex)?.urls.orEmpty()
        if (urls.size < 2) return
        val next = lineIndex + direction
        if (next in urls.indices) {
            lineIndex = next
        } else if (wrap) {
            lineIndex = (next + urls.size) % urls.size
        } else {
            return
        }
        playCurrent()
        showController()
    }

    private fun scheduleRetry() {
        handler.removeCallbacks(retryRunnable)
        if (autoSwitch) handler.postDelayed(retryRunnable, 800L)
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

    /** 解析播放列表:点播 [{name,url}],直播 [{name,urls:[...]}]。 */
    private fun parseItems(json: String?) {
        items.clear()
        if (json.isNullOrBlank()) return
        try {
            val arr = JSONArray(json)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val name = obj.optString("name").ifBlank { title }
                if (isLive) {
                    val lineArr = obj.optJSONArray("urls")
                    val urls = if (lineArr != null) {
                        (0 until lineArr.length()).mapNotNull { lineArr.optString(it).takeIf { s -> s.isNotBlank() } }
                    } else {
                        obj.optString("url").takeIf { it.isNotBlank() }?.let { listOf(it) } ?: emptyList()
                    }
                    items.add(Item(name, "", urls))
                } else {
                    val epUrl = obj.optString("url").ifBlank { obj.optString("id") }
                    items.add(Item(name, epUrl, emptyList()))
                }
            }
        } catch (t: Throwable) {
            android.util.Log.w(TAG, "parseItems failed", t)
        }
    }

    private fun readInt(cfg: JSONObject, newKey: String, oldKey: String, fallback: Int): Int {
        if (cfg.has(newKey)) return try { cfg.getInt(newKey) } catch (_: Throwable) { fallback }
        if (cfg.has(oldKey)) return try { cfg.getInt(oldKey) } catch (_: Throwable) { fallback }
        return fallback
    }

    private fun readFloat(cfg: JSONObject, newKey: String, oldKey: String, fallback: Float): Float {
        if (cfg.has(newKey)) return try { cfg.getDouble(newKey).toFloat() } catch (_: Throwable) { fallback }
        if (cfg.has(oldKey)) return try { cfg.getDouble(oldKey).toFloat() } catch (_: Throwable) { fallback }
        return fallback
    }

    private fun readBool(cfg: JSONObject, newKey: String, oldKey: String, fallback: Boolean): Boolean {
        if (cfg.has(newKey)) return try { cfg.getBoolean(newKey) } catch (_: Throwable) { fallback }
        if (cfg.has(oldKey)) return try { cfg.getBoolean(oldKey) } catch (_: Throwable) { fallback }
        return fallback
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        // 锁定态:屏蔽切集/seek/返回,仅菜单键(或方向确认键)解锁,避免遥控器误触。
        if (locked) {
            if (keyCode == KeyEvent.KEYCODE_MENU || keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                keyCode == KeyEvent.KEYCODE_ENTER
            ) {
                toggleLock()
                return true
            }
            return true
        }
        when (keyCode) {
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_MEDIA_STOP -> {
                finish()
                return true
            }
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
                val dir = if (keyCode == KeyEvent.KEYCODE_DPAD_UP) -1 else 1
                if (isLive) switchChannel(dir) else if (dir > 0) playNext(true) else playPrevious()
                showController()
                return true
            }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                if (isLive) {
                    switchLine(if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) -1 else 1, wrap = false, manual = true)
                } else {
                    val delta = if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) -10_000L else 10_000L
                    val target = (videoView?.currentPosition ?: 0L) + delta
                    videoView?.seekTo(target.coerceAtLeast(0L))
                    showController()
                }
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(statusRunnable)
        danmakuView?.stop()
        videoView?.pause()
    }

    override fun onResume() {
        super.onResume()
        videoView?.resume()
        danmakuView?.start()
        // onPause 移除了 statusRunnable，这里必须恢复，否则返回播放页后
        // 屏显刷新/弹幕同步/片头片尾跳过判断全部停止。
        handler.removeCallbacks(statusRunnable)
        handler.postDelayed(statusRunnable, 1000L)
    }

    override fun onDestroy() {
        handler.removeCallbacks(retryRunnable)
        handler.removeCallbacks(hideControllerRunnable)
        handler.removeCallbacks(statusRunnable)
        DanmakuLoader.cancel()
        danmakuView?.stop()
        danmakuView = null
        progressView = null
        timeView = null
        videoView?.release()
        videoView = null
        super.onDestroy()
    }

    companion object {
        private const val TAG = "PlayActivity"
        const val EXTRA_URL = "url"
        const val EXTRA_TITLE = "title"
        const val EXTRA_HEADERS = "headers"
        const val EXTRA_PARSE = "parse"
        const val EXTRA_IS_LIVE = "is_live"
        const val EXTRA_URLS = "urls"
        const val EXTRA_ITEMS = "items"
        const val EXTRA_INDEX = "index"
        const val EXTRA_SITE_KEY = "site_key"
        const val EXTRA_FLAG = "flag"
        const val EXTRA_VIP_FLAGS = "vip_flags"
        /** 小窗进全屏的续播起点(ms)。 */
        const val EXTRA_POSITION_MS = "position_ms"
    }
}
