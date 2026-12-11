package dev.miniplay.recon.core

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager

/** 统一 HTTP 出口：游戏侧 wskacchm 用自签证书，明文 HTTP 与 HTTPS 混用。 */
object Net {

    private val trustAll = object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }

    private val sslContext: SSLContext = SSLContext.getInstance("TLS").apply {
        init(null, arrayOf(trustAll), SecureRandom())
    }

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .sslSocketFactory(sslContext.socketFactory, trustAll)
        .hostnameVerifier { _, _ -> true }
        .retryOnConnectionFailure(true)
        .build()

    private val jsonType = "application/json; charset=utf-8".toMediaType()

    class HttpError(message: String, val code: Int = 0) : Exception(message)

    fun get(url: String, headers: Map<String, String> = emptyMap(), timeoutSec: Int = 25): String {
        val builder = Request.Builder().url(url).get()
        for ((k, v) in headers) builder.header(k, v)
        val call = if (timeoutSec == 25) client.newCall(builder.build()) else {
            client.newBuilder()
                .readTimeout(timeoutSec.toLong(), TimeUnit.SECONDS)
                .build()
                .newCall(builder.build())
        }
        call.execute().use { resp ->
            val body = resp.body?.string() ?: ""
            if (!resp.isSuccessful && body.isBlank()) throw HttpError("HTTP ${resp.code}", resp.code)
            return body
        }
    }

    fun getBytes(url: String, headers: Map<String, String> = emptyMap()): ByteArray {
        val builder = Request.Builder().url(url).get()
        for ((k, v) in headers) builder.header(k, v)
        client.newCall(builder.build()).execute().use { resp ->
            return resp.body?.bytes() ?: ByteArray(0)
        }
    }

    fun postJson(url: String, json: String, headers: Map<String, String> = emptyMap()): String {
        val builder = Request.Builder().url(url).post(json.toRequestBody(jsonType))
        for ((k, v) in headers) builder.header(k, v)
        client.newCall(builder.build()).execute().use { resp ->
            return resp.body?.string() ?: ""
        }
    }

    fun postForm(url: String, form: String, headers: Map<String, String> = emptyMap()): String {
        val type = "application/x-www-form-urlencoded; charset=utf-8".toMediaType()
        val builder = Request.Builder().url(url).post(form.toRequestBody(type))
        for ((k, v) in headers) builder.header(k, v)
        client.newCall(builder.build()).execute().use { resp ->
            return resp.body?.string() ?: ""
        }
    }

    fun encode(value: String): String = java.net.URLEncoder.encode(value, "UTF-8")
}
