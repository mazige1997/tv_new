package com.newtv.app

import android.os.Bundle
import android.view.KeyEvent
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.Modifier
import com.newtv.ui.theme.NewTvTheme
import com.newtv.ui.App

/**
 * 主 Activity：Compose UI 宿主（结构对齐 tv-samples/JetStreamCompose 的 MainActivity）。
 * 小窗播放器作为原生 View 叠加在 Compose 内容之上，供详情页播放使用。
 */
class MainActivity : ComponentActivity() {

    companion object {
        private var instance: MainActivity? = null

        /** 显示小窗并起播，带完整剧集列表供进全屏选集用。 */
        fun showMini(
            url: String,
            headers: String,
            title: String,
            itemsJson: String = "[]",
            index: Int = 0,
            siteKey: String = "",
            flag: String = "",
            vipFlagsJson: String = "[]",
        ) {
            instance?.mainHandler?.post {
                val ctx = instance ?: return@post
                val p = ctx.miniPlayer ?: return@post
                p.setCallbacks(
                    expand = { ctx.expandMini() },
                    close = { ctx.onBackPressedDispatcher.onBackPressed() },
                )
                p.bind(url, headers, title)
                p.setPlaylistContext(itemsJson, index, siteKey, flag, vipFlagsJson)
            }
        }

        fun hideMini() {
            instance?.mainHandler?.post { instance?.miniPlayer?.hide() }
        }

        /** 进全屏前收起小窗：暂停+隐藏但保留状态，返回后续播。 */
        fun hideMiniForExpand() {
            instance?.mainHandler?.post { instance?.miniPlayer?.hideForExpand() }
        }

        fun miniPositionMs(): Long = instance?.miniPlayer?.getPositionMs() ?: 0L

        fun miniVisible(): Boolean = instance?.miniPlayer?.isBound == true &&
            instance?.miniPlayer?.visibility == android.view.View.VISIBLE
    }

    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var miniPlayer: MiniPlayerView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.WHITE
        androidx.core.view.WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightStatusBars = true
        requestStoragePermissionIfNeeded()

        setContent {
            NewTvTheme {
                App(onActivityBackPressed = { onBackPressedDispatcher.onBackPressed() })
            }
        }

        // 小窗播放器叠加到 Compose 之上（ComposeView 已在 decorView 中）。
        val mini = MiniPlayerView(this).apply {
            val w = resources.displayMetrics.widthPixels
            val h = (w * 9f / 16f).toInt()
            val lp = FrameLayout.LayoutParams(w, h)
            lp.gravity = android.view.Gravity.TOP or android.view.Gravity.CENTER_HORIZONTAL
            val statusBarRes = resources.getIdentifier("status_bar_height", "dimen", "android")
            val initTop = if (statusBarRes > 0) resources.getDimensionPixelSize(statusBarRes) else 0
            lp.setMargins(0, initTop, 0, 0)
            layoutParams = lp
        }.also { miniPlayer = it }

        // 叠加到 Compose 之上。注意：addContentView 传入的 params 会覆盖 view 自身的
        // layoutParams，必须传回 mini 构造好的 lp（16:9 宽度 + 顶部状态栏 margin），
        // 否则小窗会变 MATCH_PARENT、丢失顶部定位。
        addContentView(mini, mini.layoutParams)

        instance = this
    }

    /** 点小窗进全屏：续播并收起小窗。 */
    private fun expandMini() {
        val p = miniPlayer ?: return
        if (!p.isBound) return
        val url = p.boundUrlValue()
        if (url.isBlank()) return
        val pos = p.getPositionMs()
        val intent = android.content.Intent(this, PlayActivity::class.java).apply {
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(PlayActivity.EXTRA_URL, url)
            putExtra(PlayActivity.EXTRA_TITLE, p.titleValue())
            putExtra(PlayActivity.EXTRA_HEADERS, p.headersValue())
            putExtra(PlayActivity.EXTRA_IS_LIVE, false)
            putExtra(PlayActivity.EXTRA_PARSE, "0")
            putExtra(PlayActivity.EXTRA_POSITION_MS, pos)
            putExtra(PlayActivity.EXTRA_ITEMS, p.itemsJsonValue())
            putExtra(PlayActivity.EXTRA_INDEX, p.playIndexValue())
            putExtra(PlayActivity.EXTRA_SITE_KEY, p.siteKeyValue())
            putExtra(PlayActivity.EXTRA_FLAG, p.flagValue())
            putExtra(PlayActivity.EXTRA_VIP_FLAGS, p.vipFlagsValue())
        }
        p.hideForExpand()
        startActivity(intent)
    }

    override fun onResume() {
        super.onResume()
        mainHandler.postDelayed({
            if (miniPlayer?.hiddenForExpand() == true) miniPlayer?.restoreForReturn()
        }, 150)
    }

    override fun onDestroy() {
        miniPlayer?.release()
        miniPlayer = null
        if (instance === this) instance = null
        super.onDestroy()
    }

    private fun requestStoragePermissionIfNeeded() {
        val write = android.Manifest.permission.WRITE_EXTERNAL_STORAGE
        if (androidx.core.content.ContextCompat.checkSelfPermission(this, write) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) return
        androidx.core.app.ActivityCompat.requestPermissions(
            this,
            arrayOf(android.Manifest.permission.READ_EXTERNAL_STORAGE, write),
            1001,
        )
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
    }
}
