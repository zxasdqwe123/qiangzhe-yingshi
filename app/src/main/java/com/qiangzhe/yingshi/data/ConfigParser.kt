package com.qiangzhe.yingshi.data

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.qiangzhe.yingshi.model.LiveChannel
import com.qiangzhe.yingshi.model.LiveSource
import com.qiangzhe.yingshi.model.Parse
import com.qiangzhe.yingshi.model.Site
import com.qiangzhe.yingshi.model.TvBoxConfig

/** 手写解析：配置文件千奇百怪，字段缺失、类型不对都不能崩。 */
object ConfigParser {

    fun parse(rawText: String): TvBoxConfig {
        // 加密接口（2423 / base64）先还原；网页等异常内容会在这里抛出可读原因
        val t = ConfigDecoder.decode(rawText).trim()
        if (t.startsWith("#EXTM3U")) return TvBoxConfig(lives = M3uParser.parse(t))
        val start = t.indexOf('{')
        val end = t.lastIndexOf('}')
        require(start >= 0 && end > start) { "不是有效的 JSON 配置" }
        val root = runCatching {
            JsonParser.parseString(t.substring(start, end + 1)).asJsonObject
        }.getOrElse { throw IllegalArgumentException("JSON 解析失败：${it.message}") }

        // 有些接口把真实内容包在 data 里
        val body = if (!root.has("sites") && !root.has("lives") && root.obj("data") != null) {
            root.obj("data")!!
        } else root

        return TvBoxConfig(
            sites = body.arr("sites")?.mapNotNull { it.asObject()?.let(::parseSite) } ?: emptyList(),
            lives = body.arr("lives")?.mapNotNull { it.asObject()?.let(::parseLive) } ?: emptyList(),
            parses = body.arr("parses")?.mapNotNull { it.asObject()?.let(::parseParse) } ?: emptyList(),
            flags = body.arr("flags")?.mapNotNull { runCatching { it.asString }.getOrNull() } ?: emptyList(),
            spider = body.str("spider").ifBlank { null },
            wallpaper = body.str("wallpaper").ifBlank { null },
            warningText = body.str("warningText").ifBlank { null },
        )
    }

    private fun parseSite(o: JsonObject) = Site(
        key = o.str("key"),
        name = o.str("name").ifBlank { o.str("key") },
        type = o.int("type"),
        api = o.str("api"),
        searchable = o.intOr(1, "searchable"),
        quickSearch = o.intOr(1, "quickSearch"),
        filterable = o.intOr(1, "filterable"),
        ext = o.str("ext").ifBlank { null },
        jar = o.str("jar").ifBlank { null },
        playerType = if (o.has("playerType")) o.int("playerType") else null,
        categories = o.arr("categories")?.mapNotNull { runCatching { it.asString }.getOrNull() },
        header = o.header(),
    )

    private fun parseLive(o: JsonObject): LiveSource? {
        val channels = o.arr("channels")?.mapNotNull { ch ->
            ch.asObject()?.let {
                LiveChannel(
                    name = it.str("name"),
                    urls = it.arr("urls")?.mapNotNull { u -> runCatching { u.asString }.getOrNull() }
                        ?: listOfNotNull(it.str("url").ifBlank { null }),
                )
            }
        }
        val url = o.str("url")
        if (url.isBlank() && channels.isNullOrEmpty()) return null
        return LiveSource(
            name = o.str("name").ifBlank { o.str("group") }.ifBlank { "直播" },
            type = o.int("type"),
            url = url,
            group = o.str("group").ifBlank { null },
            playerType = if (o.has("playerType")) o.int("playerType") else null,
            channels = channels,
        )
    }

    private fun parseParse(o: JsonObject): Parse? {
        val url = o.str("url")
        if (url.isBlank()) return null
        return Parse(
            name = o.str("name").ifBlank { "解析" },
            type = o.int("type"),
            url = url,
            ext = o.obj("ext")?.asStringMap(),
            header = o.header(),
        )
    }

    // ---- JsonObject 小工具 ----

    fun JsonElement.asObject(): JsonObject? = runCatching { asJsonObject }.getOrNull()

    fun JsonObject.str(vararg keys: String): String {
        for (k in keys) {
            val e = get(k) ?: continue
            if (e.isJsonNull) continue
            val s = runCatching { e.asString }.getOrNull() ?: continue
            if (s.isNotBlank()) return s.trim()
        }
        return ""
    }

    fun JsonObject.int(vararg keys: String): Int {
        for (k in keys) {
            val e = get(k) ?: continue
            if (e.isJsonNull) continue
            runCatching { return e.asInt }.onFailure {
                runCatching { return e.asString.trim().toDouble().toInt() }
            }
        }
        return 0
    }

    /** 字段不存在时用默认值（TVBox 里 0 和"没写"含义不同）。 */
    fun JsonObject.intOr(default: Int, vararg keys: String): Int =
        if (keys.any { has(it) }) int(*keys) else default

    fun JsonObject.obj(key: String): JsonObject? = get(key)?.takeIf { !it.isJsonNull }?.asObject()

    fun JsonObject.arr(key: String): JsonArray? =
        get(key)?.takeIf { !it.isJsonNull && it.isJsonArray }?.asJsonArray

    fun JsonObject.asStringMap(): Map<String, String> = entrySet()
        .mapNotNull { (k, v) -> runCatching { k to v.asString }.getOrNull() }.toMap()

    /** header 可能是对象，也可能是对象序列化后的字符串。 */
    private fun JsonObject.header(): Map<String, String>? {
        val e = get("header") ?: return null
        if (e.isJsonNull) return null
        e.asObject()?.let { return it.asStringMap().ifEmpty { null } }
        val s = runCatching { e.asString }.getOrNull()?.trim() ?: return null
        if (!s.startsWith("{")) return null
        return runCatching { JsonParser.parseString(s).asJsonObject.asStringMap() }.getOrNull()
    }
}

/** 解析 m3u 直播源：按 group-title 分组，同名频道的多个地址合并到一起。 */
object M3uParser {

    fun parse(text: String): List<LiveSource> {
        val groups = LinkedHashMap<String, LinkedHashMap<String, MutableList<String>>>()
        var pendingName: String? = null
        var pendingGroup = "未分组"
        text.lineSequence().forEach { raw ->
            val line = raw.trim()
            when {
                line.startsWith("#EXTINF") -> {
                    pendingName = line.substringAfterLast(',').trim()
                    pendingGroup = Regex("""group-title="([^"]*)"""")
                        .find(line)?.groupValues?.get(1)?.trim()?.ifBlank { null } ?: "未分组"
                }
                line.isEmpty() || line.startsWith("#") -> Unit
                else -> {
                    val name = pendingName?.ifBlank { null } ?: line
                    groups.getOrPut(pendingGroup) { LinkedHashMap() }
                        .getOrPut(name) { mutableListOf() }
                        .add(line)
                    pendingName = null
                }
            }
        }
        return groups.map { (group, channels) ->
            LiveSource(
                name = group,
                group = group,
                channels = channels.map { (name, urls) -> LiveChannel(name = name, urls = urls) },
            )
        }
    }
}
