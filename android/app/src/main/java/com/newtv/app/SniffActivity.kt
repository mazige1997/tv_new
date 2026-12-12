package com.newtv.app

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import java.util.concurrent.CopyOnWriteArrayList

/**
 * 视频网页嗅探(替代旧项目的 XWalk WebView,改用系统 WebView,零新增依赖)。
 * 加载目标网页时,通过 shouldInterceptRequest 观察请求 URL,命中视频扩展名
 * (.m3u8/.mp4/.flv 等)时记录到候选列表;用户点"查看嗅探结果"选择直链,
 * 走 PlayActivity 播放。
 */
class SniffActivity : AppCompatActivity() {

    private var webView: WebView? = null
    private val found = CopyOnWriteArrayList<String>()
    private var statusView: TextView? = null
    private var resultTextView: TextView? = null

    companion object {
        private const val TAG = "SniffActivity"
        const val EXTRA_URL = "sniff_url"

        fun start(context: Context, url: String = "") {
            val i = Intent(context, SniffActivity::class.java)
            i.putExtra(EXTRA_URL, url)
            context.startActivity(i)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "视频嗅探"

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0D1117"))
        }
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(16, 12, 16, 12)
        }
        val urlBtn = TextView(this).apply {
            text = "输入网址"
            setTextColor(Color.WHITE)
            textSize = 16f
            setPadding(16, 10, 16, 10)
            setOnClickListener { promptUrl() }
        }
        val resultBtn = TextView(this).apply {
            text = "嗅探结果(0)"
            setTextColor(Color.parseColor("#4DA3FF"))
            textSize = 16f
            setPadding(16, 10, 16, 10)
            setOnClickListener { showResults() }
        }
        resultTextView = resultBtn
        statusView = TextView(this).apply {
            text = "打开网页后自动嗅探视频地址"
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 13f
            setPadding(16, 0, 16, 8)
        }
        bar.addView(urlBtn)
        bar.addView(resultBtn)
        root.addView(bar, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(statusView, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        webView = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.userAgentString = "Mozilla/5.0 (Linux; Android 10) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36"
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                    request?.url?.toString()?.let { observe(it) }
                    return super.shouldInterceptRequest(view, request)
                }
                // 兼容老 API 的加载拦截。
                @Deprecated("Deprecated in Java")
                override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean = false
            }
        }
        root.addView(webView, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)

        val initial = intent.getStringExtra(EXTRA_URL).orEmpty()
        if (initial.isNotBlank()) loadUrl(initial) else promptUrl()
    }

    private fun promptUrl() {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            hint = "https://..."
        }
        AlertDialog.Builder(this)
            .setTitle("输入要嗅探的网页地址")
            .setView(input)
            .setPositiveButton("打开") { _, _ ->
                val url = input.text.toString().trim()
                if (url.isNotBlank()) loadUrl(url)
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun loadUrl(url: String) {
        val normalized = if (url.startsWith("http")) url else "http://$url"
        found.clear()
        updateStatus()
        webView?.loadUrl(normalized)
    }

    /** 命中常见视频扩展名则记录(去重)。 */
    private fun observe(url: String) {
        val lower = url.substringBefore("?").lowercase()
        val isVideo = lower.endsWith(".m3u8") || lower.endsWith(".mp4") ||
            lower.endsWith(".flv") || lower.endsWith(".ts") ||
            url.contains(".m3u8?") || url.contains("/hls/")
        if (!isVideo) return
        if (found.any { it == url }) return
        found.add(url)
        webView?.post { updateStatus() }
        Log.i(TAG, "sniffed: $url")
    }

    private fun updateStatus() {
        statusView?.text = if (found.isEmpty())
            "嗅探中…尚未发现视频地址(可播放一段视频触发)"
        else
            "已嗅探到 ${found.size} 个地址"
        resultTextView?.text = "嗅探结果(${found.size})"
    }

    private fun showResults() {
        if (found.isEmpty()) {
            Toast.makeText(this, "尚未嗅探到视频地址", Toast.LENGTH_SHORT).show()
            return
        }
        val items = found.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("嗅探结果(点击播放)")
            .setItems(items) { _, which ->
                val url = items[which]
                val title = url.substringAfterLast('/').substringBefore("?")
                nativeOpenPlayer(url, title)
            }
            .setPositiveButton("复制全部") { _, _ ->
                val all = found.joinToString("\n")
                AppPrefs.read(this) // 触发配置就绪,复制走剪贴板桥在 Lynx 侧;这里用系统剪贴板。
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                cm.setPrimaryClip(android.content.ClipData.newPlainText("sniff", all))
                Toast.makeText(this, "已复制 ${found.size} 个地址", Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    /** 直接以单 URL 打开播放器(点播,parse=0)。 */
    private fun nativeOpenPlayer(url: String, title: String) {
        val i = Intent(this, PlayActivity::class.java).apply {
            putExtra(PlayActivity.EXTRA_URL, url)
            putExtra(PlayActivity.EXTRA_TITLE, title)
            putExtra(PlayActivity.EXTRA_PARSE, "0")
        }
        startActivity(i)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK && webView?.canGoBack() == true) {
            webView?.goBack()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onDestroy() {
        webView?.destroy()
        webView = null
        super.onDestroy()
    }
}
