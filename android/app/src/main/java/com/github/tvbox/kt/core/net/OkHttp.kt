package com.github.tvbox.kt.core.net

import okhttp3.Call
import okhttp3.Dns
import okhttp3.FormBody
import okhttp3.Headers
import okhttp3.Headers.Companion.toHeaders
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import java.util.concurrent.TimeUnit

/**
 * 精简 OkHttp 封装(旧包名/旧签名,零改动复用爬虫引擎)。
 *
 * 只实现从旧工程复制的爬虫代码实际调用到的 API;底层 client 由
 * [com.github.tvbox.kt.util.OkGoHelper] 提供(共享同一实例,okhttp 4.x)。
 */
object OkHttp {

    private val TIMEOUT = TimeUnit.SECONDS.toMillis(30)

    val TRUST_ALL_CERT: javax.net.ssl.X509TrustManager = object : javax.net.ssl.X509TrustManager {
        override fun checkClientTrusted(chain: Array<java.security.cert.X509Certificate>, authType: String) {}
        override fun checkServerTrusted(chain: Array<java.security.cert.X509Certificate>, authType: String) {}
        override fun getAcceptedIssuers(): Array<java.security.cert.X509Certificate> = arrayOf()
    }

    fun dns(): Dns = Dns.SYSTEM

    fun client(): OkHttpClient = com.github.tvbox.kt.util.OkGoHelper.getDefaultClient()
        ?: com.github.tvbox.kt.util.OkGoHelper.sharedClient()

    fun player(): OkHttpClient = client()

    fun client(timeout: Long): OkHttpClient = client().newBuilder()
        .connectTimeout(timeout, TimeUnit.MILLISECONDS)
        .readTimeout(timeout, TimeUnit.MILLISECONDS)
        .writeTimeout(timeout, TimeUnit.MILLISECONDS)
        .build()

    fun noRedirect(): OkHttpClient = noRedirect(TIMEOUT)

    fun noRedirect(timeout: Long): OkHttpClient = client().newBuilder()
        .followRedirects(false).followSslRedirects(false)
        .connectTimeout(timeout, TimeUnit.MILLISECONDS)
        .readTimeout(timeout, TimeUnit.MILLISECONDS)
        .build()

    fun reset() {}
    fun resetClient() {}

    fun string(url: String?): String {
        if (url.isNullOrBlank() || !url.startsWith("http")) return ""
        return try {
            newCall(url).execute().use { it.body?.string() ?: "" }
        } catch (_: Throwable) { "" }
    }

    fun string(url: String?, timeout: Long): String {
        if (url.isNullOrBlank() || !url.startsWith("http")) return ""
        return try {
            newCall(client(timeout), url).execute().use { it.body?.string() ?: "" }
        } catch (_: Throwable) { "" }
    }

    fun string(url: String?, headers: Map<String, String>?): String {
        if (url.isNullOrBlank() || !url.startsWith("http")) return ""
        return try {
            newCall(url, headers).execute().use { it.body?.string() ?: "" }
        } catch (_: Throwable) { "" }
    }

    fun newCall(url: String): Call = client().newCall(Request.Builder().url(url).build())
    fun newCall(url: String, tag: String?): Call = client().newCall(Request.Builder().url(url).tag(tag).build())
    fun newCall(client: OkHttpClient, url: String): Call = client.newCall(Request.Builder().url(url).build())
    fun newCall(client: OkHttpClient, url: String, tag: String?): Call =
        client.newCall(Request.Builder().url(url).tag(tag).build())
    fun newCall(url: String, headers: Map<String, String>?): Call =
        client().newCall(Request.Builder().url(url).headers(headers(headers)).build())

    fun newCall(url: String, headers: Map<String, String>?, params: Map<String, String>?): Call =
        client().newCall(Request.Builder().url(buildUrl(url, params)).headers(headers(headers)).build())

    fun newCall(url: String, headers: Map<String, String>?, body: RequestBody): Call =
        client().newCall(Request.Builder().url(url).headers(headers(headers)).post(body).build())

    fun newCall(url: String, body: RequestBody, tag: String?): Call =
        client().newCall(Request.Builder().url(url).post(body).tag(tag).build())

    fun newCall(client: OkHttpClient, url: String, body: RequestBody): Call =
        client.newCall(Request.Builder().url(url).post(body).build())

    fun cancel(tag: String?) = cancel(client(), tag)

    fun cancel(client: OkHttpClient?, tag: String?) {
        if (client == null || tag == null) return
        for (call in client.dispatcher.queuedCalls()) if (tag == call.request().tag()) call.cancel()
        for (call in client.dispatcher.runningCalls()) if (tag == call.request().tag()) call.cancel()
    }

    fun cancelAll() = cancelAll(client())
    fun cancelAll(client: OkHttpClient?) { client?.dispatcher?.cancelAll() }

    fun toBody(params: Map<String, String>?): FormBody {
        val b = FormBody.Builder()
        params?.forEach { (k, v) -> b.add(k, v) }
        return b.build()
    }

    private fun headers(headers: Map<String, String>?): Headers =
        if (headers == null) Headers.Builder().build() else headers.toHeaders()

    private fun buildUrl(url: String, params: Map<String, String>?): okhttp3.HttpUrl {
        val b = url.toHttpUrl().newBuilder()
        params?.forEach { (k, v) -> b.addQueryParameter(k, v) }
        return b.build()
    }
}
