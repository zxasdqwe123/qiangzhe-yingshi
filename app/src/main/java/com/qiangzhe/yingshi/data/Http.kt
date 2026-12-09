package com.qiangzhe.yingshi.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.nio.charset.Charset
import java.util.concurrent.TimeUnit

/** 全 App 共用的网络层：超时、重定向、UA、编码识别都集中在这里。 */
object Http {

    const val UA =
        "Mozilla/5.0 (Linux; Android 17; OnePlus Ace 5 Ultra) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .build()
    }

    class HttpException(val code: Int, message: String) : Exception("HTTP $code $message")

    suspend fun getBytes(url: String, headers: Map<String, String> = emptyMap()): Pair<ByteArray, String?> =
        withContext(Dispatchers.IO) {
            val builder = Request.Builder().url(url).header("User-Agent", UA)
            headers.forEach { (k, v) -> builder.header(k, v) }
            client.newCall(builder.build()).execute().use { resp ->
                if (!resp.isSuccessful) throw HttpException(resp.code, resp.message)
                val body = resp.body ?: throw HttpException(resp.code, "空响应")
                body.bytes() to resp.header("Content-Type")
            }
        }

    suspend fun getText(url: String, headers: Map<String, String> = emptyMap()): String {
        val (bytes, contentType) = getBytes(url, headers)
        return decode(bytes, contentType)
    }

    /** 不少老 CMS 还在用 GBK，这里按响应头 + 试探来定编码。 */
    fun decode(bytes: ByteArray, contentType: String?): String {
        val declared = Regex("charset=([\\w-]+)", RegexOption.IGNORE_CASE)
            .find(contentType ?: "")?.groupValues?.get(1)?.uppercase()
        if (declared != null && declared != "UTF-8" && declared != "UTF8") {
            runCatching { return String(bytes, Charset.forName(declared)) }
        }
        val utf8 = String(bytes, Charsets.UTF_8)
        if (utf8.isNotEmpty() && utf8.count { it == '\uFFFD' } > utf8.length / 60) {
            runCatching { return String(bytes, Charset.forName("GB18030")) }
        }
        return utf8
    }
}
