package com.qiangzhe.yingshi.data

import com.google.gson.JsonParser
import com.qiangzhe.yingshi.data.ConfigParser.str
import com.qiangzhe.yingshi.model.Parse
import com.qiangzhe.yingshi.model.TvBoxConfig
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * 把"需要解析"的播放地址还原成真实流地址。
 * 顺序：直链 → JSON 解析接口 → 从解析网页里找 m3u8 → 直接在原页面里找 m3u8。
 */
class ParseResolver(private val configProvider: () -> TvBoxConfig?) {

    suspend fun resolve(url: String): String {
        if (isDirect(url)) return url
        val parses = configProvider()?.parses?.filter { it.url.startsWith("http") }.orEmpty()

        parses.filter { it.type == 0 }.forEach { p ->
            val real = runCatching { requestJsonParse(p, url) }.getOrNull()
            if (!real.isNullOrBlank() && isDirect(real)) return real
        }

        parses.filter { it.type != 0 }.forEach { p ->
            val html = runCatching { Http.getText(appendTarget(p.url, url), p.header.orEmpty()) }.getOrNull()
            val found = html?.let { M3U8_IN_TEXT.find(it)?.value }
            if (found != null) return found
        }

        val page = runCatching { Http.getText(url) }.getOrNull()
        M3U8_IN_TEXT.find(page.orEmpty())?.value?.let { return it }

        throw IllegalStateException("没有可用的解析接口，且未在页面中找到播放地址")
    }

    private suspend fun requestJsonParse(parse: Parse, target: String): String? {
        val text = Http.getText(appendTarget(parse.url, target), parse.header.orEmpty())
        val root = runCatching { JsonParser.parseString(text).asJsonObject }.getOrNull() ?: return null
        // parse == 1 表示返回的还是一个需要二次解析的页面，不是真实地址
        if (root.str("parse") == "1") return null
        return root.str("url").ifBlank { null }
    }

    private fun appendTarget(base: String, target: String): String {
        if (base.contains("{url}")) return base.replace("{url}", java.net.URLEncoder.encode(target, "UTF-8"))
        val http = base.toHttpUrlOrNull() ?: return "$base$target"
        return http.newBuilder()
            .setQueryParameter("url", target)
            .addQueryParameter("token", "")
            .build()
            .toString()
    }

    companion object {
        private val DIRECT = Regex(
            """(?i)\.(m3u8|mp4|flv|mpd|mkv|avi|mov|webm|ts)(\?.*)?$"""
        )
        private val M3U8_IN_TEXT = Regex("""https?://[^\s"'<>\\)]+?\.m3u8[^\s"'<>\\)]*""")

        fun isDirect(url: String): Boolean =
            DIRECT.containsMatchIn(url) || url.contains("m3u8", ignoreCase = true)
    }
}
