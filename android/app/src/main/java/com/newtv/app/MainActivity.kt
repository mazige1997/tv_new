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

        /** 供 TvCoreModule 调用:显示小窗并起播(直链)。带完整剧集列表供进全屏选集用。 */
        fun showMini(
            url: String,
            headers: String,
            title: String,
            itemsJson: String = "[]",
            index: Int = 0,
            siteKey: String = "",
            flag: String = "",
            vipFlagsJson: String = "[]"
        ) {
            instance?.mainHandler?.post {
                val p = instance?.miniPlayer ?: return@post
                p.setCallbacks(
                    expand = { instance?.expandMini() },
                    // 返回按钮=关详情页回列表:发 systemBack 让前端关详情+隐藏小窗(前端已处理 hideMiniPlayer)。
                    close = { LynxEventBus.emit("systemBack") }
                )
                p.bind(url, headers, title)
                p.setPlaylistContext(itemsJson, index, siteKey, flag, vipFlagsJson)
            }
        }

        /** 隐藏小窗。 */
        fun hideMini() {
            instance?.mainHandler?.post { instance?.miniPlayer?.hide() }
        }

        /** 进全屏前收起小窗:暂停+隐藏但保留状态,全屏返回后 restoreForReturn 续播(FR-5.4)。 */
        fun hideMiniForExpand() {
            instance?.mainHandler?.post { instance?.miniPlayer?.hideForExpand() }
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
        // 状态栏纯白不透明 + 深色图标:与浅色页面连成一体,避免透明导致的灰白分段"白条"。
        // 视频小窗紧贴状态栏下沿(见下方 marginTop),状态栏可见且有极小间距(主流视频App做法)。
        window.statusBarColor = android.graphics.Color.WHITE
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
            // 顶部间距根因(真机View树证实):status_bar_height dimen 返回84px(28dp),
            // 但状态栏实际只画72px(24dp)——dimen与真实inset不符,导致视频下方多出12px空隙。
            // 初始用dimen兜底,attach后用真实WindowInsets修正为精确状态栏高度。
            val statusBarRes = resources.getIdentifier("status_bar_height", "dimen", "android")
            val initTop = if (statusBarRes > 0) resources.getDimensionPixelSize(statusBarRes) else 0
            lp.setMargins(0, initTop, 0, 0)
            layoutParams = lp
            addOnAttachStateChangeListener(object : android.view.View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: android.view.View) {
                    v.post {
                        val insets = androidx.core.view.ViewCompat.getRootWindowInsets(v)
                        val realTop = insets?.getInsets(androidx.core.view.WindowInsetsCompat.Type.statusBars())?.top
                        if (realTop != null && realTop > 0) {
                            val p = v.layoutParams as FrameLayout.LayoutParams
                            if (p.topMargin != realTop) {
                                p.topMargin = realTop
                                v.layoutParams = p
                            }
                        }
                    }
                }
                override fun onViewDetachedFromWindow(v: android.view.View) {}
            })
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
            // 透传完整剧集列表与解析上下文:全屏选集弹窗列出所有集数、切集能走 spider 解析。
            putExtra(PlayActivity.EXTRA_ITEMS, p.itemsJsonValue())
            putExtra(PlayActivity.EXTRA_INDEX, p.playIndexValue())
            putExtra(PlayActivity.EXTRA_SITE_KEY, p.siteKeyValue())
            putExtra(PlayActivity.EXTRA_FLAG, p.flagValue())
            putExtra(PlayActivity.EXTRA_VIP_FLAGS, p.vipFlagsValue())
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

    /**
     * TV 遥控器 D-pad 导航(老板实测方向键/OK键无反应,触摸正常):
     * Lynx 无内置空间导航引擎,这里捕获方向键/OK键,转发给前端焦点管理器处理
     * (前端用节点位置做上下左右最近元素选择 + OK 触发点击)。
     * BACK 键仍走 onBackPressed 的 systemBack 逻辑,不在此重复处理。
     */
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (event.action == android.view.KeyEvent.ACTION_DOWN) {
            val key = when (event.keyCode) {
                android.view.KeyEvent.KEYCODE_DPAD_UP -> "up"
                android.view.KeyEvent.KEYCODE_DPAD_DOWN -> "down"
                android.view.KeyEvent.KEYCODE_DPAD_LEFT -> "left"
                android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> "right"
                android.view.KeyEvent.KEYCODE_DPAD_CENTER,
                android.view.KeyEvent.KEYCODE_ENTER -> "center"
                else -> null
            }
            if (key != null) {
                LynxEventBus.emit("dpadKey", key)
                return true
            }
        }
        return super.dispatchKeyEvent(event)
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
