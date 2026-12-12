package com.github.tvbox.kt.util

import okhttp3.ConnectionPool
import okhttp3.Dns
import okhttp3.OkHttpClient
import org.json.JSONObject
import java.net.InetAddress
import java.util.concurrent.TimeUnit
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * 精简 HTTP 客户端工厂(旧包名/旧签名,零改动复用爬虫引擎)。
 *
 * 旧工程此处整合 OkGo/Picasso/DNS-over-HTTPS/代理等,依赖较重;新工程只保留
 * 爬虫引擎实际需要的共享 OkHttpClient:信任证书(访问各类站点)+ 合理超时。
 * 让复制过来的 Connect/OkHttp 不动一行即可工作。
 */
object OkGoHelper {
    const val DEFAULT_MILLISECONDS: Long = 20000

    /** 内置 DoH 服务(对齐旧 OkGoHelper.DOH_JSON)。value 为空表示系统 DNS。 */
    val DOH_PROVIDERS = listOf(
        "系统DNS" to "",
        "腾讯" to "https://doh.pub/dns-query",
        "阿里" to "https://dns.alidns.com/dns-query",
        "360" to "https://doh.360.cn/dns-query",
        "Cloudflare" to "https://cloudflare-dns.com/dns-query"
    )

    @Volatile
    private var dohUrl: String = ""

    /** 由设置页注入 DoH 服务地址,传空则用系统 DNS。修改后需调用 reloadDns()。 */
    fun setDohUrl(url: String?) {
        val next = url?.trim().orEmpty()
        if (next != dohUrl) {
            dohUrl = next
            reloadDns()
        }
    }

    fun currentDohUrl(): String = dohUrl

    /**
     * 自定义 Dns:通过 DoH(RFC 8484 JSON API)解析域名,失败回退系统 DNS。
     * 只用 okhttp 核心 + org.json,不依赖 okhttp-dnsoverhttps 扩展。
     */
    private class DohDns(private val url: String) : Dns {
        private val bootstrap = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()

        override fun lookup(hostname: String): List<InetAddress> {
            if (hostname == "localhost" || hostname == "127.0.0.1") return listOf(InetAddress.getByName(hostname))
            return try {
                val req = okhttp3.Request.Builder()
                    .url("$url?name=$hostname&type=A")
                    .header("Accept", "application/dns-json")
                    .build()
                bootstrap.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    val answers = JSONObject(body).optJSONArray("Answer")
                    val result = mutableListOf<InetAddress>()
                    if (answers != null) {
                        for (i in 0 until answers.length()) {
                            val type = answers.optJSONObject(i)?.optInt("type", 0) ?: 0
                            if (type == 1) { // A 记录
                                val data = answers.optJSONObject(i)?.optString("data").orEmpty()
                                if (data.isNotBlank()) {
                                    try { result.add(InetAddress.getByName(data)) } catch (_: Throwable) {}
                                }
                            }
                        }
                    }
                    if (result.isNotEmpty()) result else Dns.SYSTEM.lookup(hostname)
                }
            } catch (_: Throwable) {
                Dns.SYSTEM.lookup(hostname)
            }
        }
    }

    private val pool = ConnectionPool(16, 10, TimeUnit.MINUTES)

    @Volatile
    private var client: OkHttpClient? = null

    @Synchronized
    fun getDefaultClient(): OkHttpClient {
        client?.let { return it }
        val trustAll = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<java.security.cert.X509Certificate>, authType: String) {}
            override fun checkServerTrusted(chain: Array<java.security.cert.X509Certificate>, authType: String) {}
            override fun getAcceptedIssuers(): Array<java.security.cert.X509Certificate> = arrayOf()
        }
        val sslContext = SSLContext.getInstance("TLS").apply {
            init(null, arrayOf<TrustManager>(trustAll), null)
        }
        val verifier = HostnameVerifier { _, _ -> true }
        val builder = OkHttpClient.Builder()
            .connectionPool(pool)
            .connectTimeout(DEFAULT_MILLISECONDS, TimeUnit.MILLISECONDS)
            .readTimeout(DEFAULT_MILLISECONDS, TimeUnit.MILLISECONDS)
            .writeTimeout(DEFAULT_MILLISECONDS, TimeUnit.MILLISECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .sslSocketFactory(sslContext.socketFactory, trustAll)
            .hostnameVerifier(verifier)
        if (dohUrl.isNotBlank()) builder.dns(DohDns(dohUrl))
        client = builder.build()
        return client!!
    }

    fun sharedClient(): OkHttpClient = getDefaultClient()

    fun sharedConnectionPool(): ConnectionPool = pool

    /** 保留旧签名,供可能的 jar/js 爬虫调用;无 OkGo 时为空实现。 */
    fun proxySelector(): java.net.ProxySelector = java.net.ProxySelector.getDefault()
    fun proxyAuthenticator(): okhttp3.Authenticator = okhttp3.Authenticator.NONE
    fun setProxyList(proxyRules: List<*>?) {}
    fun init() { getDefaultClient() }
    fun reloadDns() { synchronized(this) { client = null }; getDefaultClient() }
}
