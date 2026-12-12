package com.github.tvbox.kt.util

import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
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
        client = OkHttpClient.Builder()
            .connectionPool(pool)
            .connectTimeout(DEFAULT_MILLISECONDS, TimeUnit.MILLISECONDS)
            .readTimeout(DEFAULT_MILLISECONDS, TimeUnit.MILLISECONDS)
            .writeTimeout(DEFAULT_MILLISECONDS, TimeUnit.MILLISECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .sslSocketFactory(sslContext.socketFactory, trustAll)
            .hostnameVerifier(verifier)
            .build()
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
