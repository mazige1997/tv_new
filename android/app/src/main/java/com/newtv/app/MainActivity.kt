package com.newtv.app

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import com.lynx.tasm.LynxLoadMeta
import com.lynx.tasm.LynxView
import com.lynx.tasm.LynxViewBuilder
import com.lynx.tasm.LynxViewClient
import com.lynx.xelement.XElementBehaviors

class MainActivity : AppCompatActivity() {

    private var lynxView: LynxView? = null
    private var devProvider: DevTemplateProvider? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var devPolling = false

    /** 详情页小窗播放器:叠加在 LynxView 之上的原生 View。
     *  静态引用供 TvCoreModule 的 @LynxMethod 调用(show/hide/expand)。 */
    private var miniPlayer: MiniPlayerView? = null

    companion object {
        private const val TAG = "MainActivity"
        private var instance: MainActivity? = null

        /** 供 TvCoreModule 调用:显示小窗并起播(直链)。 */
        fun showMini(url: String, headers: String, title: String) {
            instance?.mainHandler?.post {
                val p = instance?.miniPlayer ?: return@post
                p.setCallbacks(
                    expand = { instance?.expandMini() },
                    // 返回按钮=关详情页回列表:发 systemBack 让前端关详情+隐藏小窗(前端已处理 hideMiniPlayer)。
                    close = { LynxEventBus.emit("systemBack") },
                    // 视频真实尺寸确定后,把自适应高度(px)发前端,Lynx 占位区同步避免错位。
                    onSize = { h -> LynxEventBus.emit("miniPlayerSize", h.toString()) }
                )
                p.bind(url, headers, title)
            }
        }

        /** 隐藏小窗。 */
        fun hideMini() {
            instance?.mainHandler?.post { instance?.miniPlayer?.hide() }
        }

        /** 小窗当前进度(ms)。 */
        fun miniPositionMs(): Long = instance?.miniPlayer?.getPositionMs() ?: 0L

        /** 小窗是否正在显示有效内容。 */
        fun miniVisible(): Boolean = instance?.miniPlayer?.isBound == true &&
                instance?.miniPlayer?.visibility == android.view.View.VISIBLE
    }

    /** 开发模式定时检查 dev bundle 的 ETag,变化则重新 loadTemplate(整页刷新)。 */
    private val devPollTask = object : Runnable {
        override fun run() {
            if (!devPolling) return
            devProvider?.checkForUpdateAsync { changed ->
                if (changed && devPolling) {
                    Log.i(TAG, "dev bundle changed -> reload")
                    reloadTemplate()
                }
            }
            mainHandler.postDelayed(this, DevTemplateProvider.POLL_INTERVAL_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 沉浸式:内容延伸到状态栏下方,状态栏透明浮在内容上(主流视频App详情页:视频通栏到屏幕顶部)。
        // 普通页面(首页/设置/搜索)由前端 content 加 statusBar padding 避开状态栏;详情页视频区不加,
        // 让视频铺到屏幕顶部,消除视频与状态栏之间的空隙。
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        androidx.core.view.WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightStatusBars = true
        // 存储权限:启动时主动弹窗申请(日志落盘/jar加载需要写外部存储)。
        // targetSdk=28 走经典运行时权限;用户拒绝不影响主功能,只是不落盘日志。
        requestStoragePermissionIfNeeded()

        val provider = DevTemplateProvider(this).also { devProvider = it }
        val view = LynxViewBuilder()
            .setTemplateProvider(provider)
            // 注册 input/textarea 等内置元素,否则设置页输入框无法创建、点击无反应。
            .addBehaviors(XElementBehaviors().create())
            .build(this)
            .also { lynxView = it }

        view.addLynxViewClient(object : LynxViewClient() {
            override fun onLoadFailed(message: String?) {
                Log.e(TAG, "Lynx template load failed: $message")
            }
        })

        // 注册全局事件通道:本地 Web 服务(/action)收到远程搜索等指令后,
        // ServerBridge 通过 LynxEventBus 把事件下发到 Lynx 前端。
        LynxEventBus.register(view)

        // 容器:LynxView 铺底 + 详情页小窗播放器浮层。
        val container = FrameLayout(this).apply {
            addView(
                view,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
        }
        val mini = MiniPlayerView(this).apply {
            val w = resources.displayMetrics.widthPixels
            val h = (w * 9f / 16f).toInt()
            val lp = FrameLayout.LayoutParams(w, h)
            lp.gravity = android.view.Gravity.TOP or android.view.Gravity.CENTER_HORIZONTAL
            // 通栏到屏幕顶部:状态栏半透明浮在视频上(主流视频App详情页做法),
            // marginTop=0 消除状态栏与小窗之间的视觉空隙。
            lp.setMargins(0, 0, 0, 0)
            layoutParams = lp
        }.also { miniPlayer = it }
        container.addView(mini)
        setContentView(container)

        instance = this

        reloadTemplate()

        // dev_server.txt 存在时开启 ETag 轮询,实现 PC 改代码 -> MuMu 自动刷新。
        if (provider.isDevMode()) {
            devPolling = true
            mainHandler.post(devPollTask)
            Log.i(TAG, "dev mode ON: poll dev bundle every ${DevTemplateProvider.POLL_INTERVAL_MS}ms")
        }
    }

    /** 首次加载与热重载共用;loadTemplate(meta) 每次都会重新走 Provider 拉模板。 */
    private fun reloadTemplate() {
        val view = lynxView ?: return
        val meta = LynxLoadMeta.Builder().apply {
            setUrl(DevTemplateProvider.BUNDLE_URL)
        }.build()
        view.loadTemplate(meta)
    }

    /** 隐藏小窗实例方法(供 companion 与返回键调用)。 */
    private fun hideMini() {
        miniPlayer?.hide()
    }

    /** 点小窗进全屏:保存当前进度,启动 PlayActivity 续播,并收起小窗。 */
    private fun expandMini() {
        val p = miniPlayer ?: return
        if (!p.isBound) return
        val pos = p.getPositionMs()
        // 小窗的数据由前端 showMini 时传入;这里从 MiniPlayerView 读取保存的上下文。
        val url = p.boundUrlValue()
        if (url.isBlank()) return
        val intent = android.content.Intent(this, PlayActivity::class.java).apply {
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(PlayActivity.EXTRA_URL, url)
            putExtra(PlayActivity.EXTRA_TITLE, p.titleValue())
            putExtra(PlayActivity.EXTRA_HEADERS, p.headersValue())
            putExtra(PlayActivity.EXTRA_IS_LIVE, false)
            putExtra(PlayActivity.EXTRA_PARSE, "0")
            putExtra(PlayActivity.EXTRA_POSITION_MS, pos)
        }
        // 起全屏 Activity,小窗只隐藏(保留播放器);PlayActivity 返回时 onResume 恢复。
        p.hideForExpand()
        startActivity(intent)
    }

    /** 启动时申请存储权限(老板要求打开app弹窗)。targetSdk=28 走经典运行时权限。 */
    private fun requestStoragePermissionIfNeeded() {
        val write = android.Manifest.permission.WRITE_EXTERNAL_STORAGE
        if (androidx.core.content.ContextCompat.checkSelfPermission(this, write) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) return
        androidx.core.app.ActivityCompat.requestPermissions(
            this,
            arrayOf(
                android.Manifest.permission.READ_EXTERNAL_STORAGE,
                write
            ),
            1001
        )
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        // 存储权限结果无需特殊处理:拒绝仅影响日志落盘,主功能不依赖。
    }

    override fun onResume() {
        super.onResume()
        // 从全屏 PlayActivity 返回:若小窗是"进全屏隐藏"状态,恢复显示并续播。
        mainHandler.postDelayed({
            if (miniPlayer?.hiddenForExpand() == true) miniPlayer?.restoreForReturn()
        }, 150)
    }

    override fun onDestroy() {
        devPolling = false
        mainHandler.removeCallbacks(devPollTask)
        LynxEventBus.unregister(lynxView)
        lynxView?.destroy()
        lynxView = null
        miniPlayer?.release()
        miniPlayer = null
        if (instance === this) instance = null
        super.onDestroy()
    }

    /**
     * 手机/平板旋转或分屏尺寸变化时,Lynx 不重建 bundle;
     * 这里把最新 deviceProfile 推给前端,让 size-* / cols-N 根 class 实时更新。
     */
    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        LynxEventBus.emit("deviceProfileChanged", DeviceProfileProvider.read(this))
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // 返回键交给 Lynx 前端统一处理:详情→关详情、子页→返回、主页→退出。
        // 前端若未监听(极少数情况),下面兜底:小窗可见则收起,否则退出到桌面。
        LynxEventBus.emit("systemBack")
        // 兜底延时:前端消费了 systemBack 会 setBackHandled(true),这里不动作。
        mainHandler.postDelayed({
            if (!backHandled) {
                if (miniPlayer?.isBound == true && miniPlayer?.visibility == android.view.View.VISIBLE) {
                    hideMini()
                } else {
                    moveTaskToBack(true)
                }
            }
            backHandled = false
        }, 120)
    }

    /** 前端消费了 systemBack 事件后置位,阻止原生兜底退出。 */
    fun markBackHandled() { backHandled = true }
    private var backHandled = false
}
