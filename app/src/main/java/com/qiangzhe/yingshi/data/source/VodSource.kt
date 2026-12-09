package com.qiangzhe.yingshi.data.source

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.qiangzhe.yingshi.data.ConfigParser.arr
import com.qiangzhe.yingshi.data.ConfigParser.asObject
import com.qiangzhe.yingshi.data.ConfigParser.int
import com.qiangzhe.yingshi.data.ConfigParser.str
import com.qiangzhe.yingshi.data.Http
import com.qiangzhe.yingshi.model.Category
import com.qiangzhe.yingshi.model.Episode
import com.qiangzhe.yingshi.model.PlaySource
import com.qiangzhe.yingshi.model.Site
import com.qiangzhe.yingshi.model.VodItem
import com.qiangzhe.yingshi.model.VodPage
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.parser.Parser

/** 一个"站点"就是一整套点播接口：分类、列表、详情、搜索。 */
interface VodSource {
    val site: Site
    suspend fun categories(): List<Category>
    suspend fun list(categoryId: String, page: Int): VodPage
    suspend fun detail(vodId: String): VodItem?
    suspend fun search(keyword: String, page: Int): VodPage
}

object SourceFactory {
    fun create(site: Site): VodSource? = when {
        !site.supported -> null
        site.type == 0 -> CmsXmlSource(site)
        site.type == 1 -> CmsJsonSource(site)
        else -> null
    }
}

/** 把 `第1集$http://...#第2集$http://...` 这种字符串拆成剧集。 */
fun parseEpisodes(text: String): List<Episode> = text.split("#").mapNotNull { part ->
    val seg = part.trim()
    if (seg.isEmpty()) return@mapNotNull null
    val idx = seg.indexOf('$')
    if (idx < 0) {
        Episode("正片", seg)
    } else {
        Episode(seg.substring(0, idx).trim().ifBlank { "正片" }, seg.substring(idx + 1).trim())
    }
}.filter { it.url.isNotBlank() }

/** 播放来源（线路）与剧集串按 `$$$` 对齐拆分。 */
fun parsePlaySources(from: String, url: String): List<PlaySource> {
    if (url.isBlank()) return emptyList()
    val froms = from.split("$$$").map { it.trim() }
    return url.split("$$$").mapIndexedNotNull { index, group ->
        val episodes = parseEpisodes(group)
        if (episodes.isEmpty()) null
        else PlaySource(froms.getOrNull(index)?.ifBlank { null } ?: "线路${index + 1}", episodes)
    }
}

private fun buildUrl(api: String, params: Map<String, String>): String {
    val base = api.toHttpUrlOrNull() ?: throw IllegalArgumentException("接口地址无效：$api")
    val builder = base.newBuilder()
    params.forEach { (k, v) -> builder.setQueryParameter(k, v) }
    return builder.build().toString()
}

// ---------------- 苹果 CMS · JSON 接口（type 1） ----------------

class CmsJsonSource(override val site: Site) : VodSource {

    private suspend fun get(params: Map<String, String>): JsonObject {
        val text = Http.getText(buildUrl(site.api, params), site.header ?: emptyMap())
        return runCatching { JsonParser.parseString(text).asJsonObject }
            .getOrElse { throw IllegalStateException("${site.name} 返回的不是 JSON") }
    }

    override suspend fun categories(): List<Category> {
        val root = runCatching { get(mapOf("ac" to "class")) }.getOrNull()
            ?: runCatching { get(mapOf("ac" to "list")) }.getOrNull()
        val arr = root?.arr("class") ?: return emptyList()
        return arr.mapNotNull { it.asObject() }.map {
            Category(it.str("type_id", "id"), it.str("type_name", "name"))
        }.filter { it.name.isNotBlank() }
    }

    override suspend fun list(categoryId: String, page: Int): VodPage {
        val params = mutableMapOf("ac" to "list", "pg" to page.toString())
        if (categoryId.isNotBlank()) params["t"] = categoryId
        return parsePage(get(params))
    }

    override suspend fun detail(vodId: String): VodItem? =
        parsePage(get(mapOf("ac" to "detail", "ids" to vodId))).list.firstOrNull()

    override suspend fun search(keyword: String, page: Int): VodPage =
        parsePage(get(mapOf("ac" to "list", "wd" to keyword, "pg" to page.toString())))

    private fun parsePage(root: JsonObject): VodPage {
        val list = root.arr("list")?.mapNotNull { it.asObject()?.let(::mapVod) } ?: emptyList()
        return VodPage(
            list = list,
            page = root.int("page").coerceAtLeast(1),
            pageCount = root.int("pagecount").coerceAtLeast(1),
            total = root.int("total"),
            limit = root.int("limit"),
        )
    }

    private fun mapVod(o: JsonObject) = VodItem(
        id = o.str("vod_id", "id"),
        name = o.str("vod_name", "name"),
        pic = o.str("vod_pic", "pic"),
        remarks = o.str("vod_remarks", "last", "note"),
        content = o.str("vod_content", "vod_blurb", "des"),
        year = o.str("vod_year", "year"),
        area = o.str("vod_area", "area"),
        typeName = o.str("type_name", "vod_class", "type"),
        actor = o.str("vod_actor"),
        director = o.str("vod_director"),
        sources = parsePlaySources(o.str("vod_play_from"), o.str("vod_play_url")),
        siteKey = site.key,
        siteName = site.name,
    )
}

// ---------------- 苹果 CMS · XML 接口（type 0） ----------------

class CmsXmlSource(override val site: Site) : VodSource {

    private suspend fun get(params: Map<String, String>): Document {
        val text = Http.getText(buildUrl(site.api, params), site.header ?: emptyMap())
        return Jsoup.parse(text, "", Parser.xmlParser())
    }

    override suspend fun categories(): List<Category> {
        val doc = runCatching { get(mapOf("ac" to "class")) }.getOrNull()
            ?: runCatching { get(mapOf("ac" to "list")) }.getOrNull()
            ?: return emptyList()
        val nodes = doc.select("class > ty").ifEmpty { doc.select("ty") }
        return nodes.map { Category(it.attr("id"), it.text().trim()) }.filter { it.name.isNotBlank() }
    }

    override suspend fun list(categoryId: String, page: Int): VodPage {
        val params = mutableMapOf("ac" to "list", "pg" to page.toString())
        if (categoryId.isNotBlank()) params["t"] = categoryId
        return parsePage(get(params))
    }

    override suspend fun detail(vodId: String): VodItem? =
        parsePage(get(mapOf("ac" to "detail", "ids" to vodId))).list.firstOrNull()

    override suspend fun search(keyword: String, page: Int): VodPage =
        parsePage(get(mapOf("ac" to "list", "wd" to keyword, "pg" to page.toString())))

    private fun parsePage(doc: Document): VodPage {
        val list = doc.select("video").map { v ->
            VodItem(
                id = v.tag("id"),
                name = v.tag("name"),
                pic = v.tag("pic"),
                remarks = v.tag("last").ifBlank { v.tag("note") },
                content = v.tag("des").ifBlank { v.tag("content") },
                year = v.tag("year"),
                area = v.tag("area"),
                typeName = v.tag("type"),
                actor = v.tag("actor"),
                director = v.tag("director"),
                sources = v.select("dd").map { dd ->
                    PlaySource(dd.attr("flag").ifBlank { "线路" }, parseEpisodes(dd.text()))
                }.filter { it.episodes.isNotEmpty() },
                siteKey = site.key,
                siteName = site.name,
            )
        }.filter { it.name.isNotBlank() }
        return VodPage(
            list = list,
            page = doc.num("page").coerceAtLeast(1),
            pageCount = doc.num("pagecount").coerceAtLeast(1),
            total = doc.num("total"),
            limit = doc.num("limit"),
        )
    }

    private fun org.jsoup.nodes.Element.tag(name: String): String =
        selectFirst(name)?.text()?.trim().orEmpty()

    private fun Document.num(tag: String): Int = selectFirst(tag)?.text()?.trim()?.toIntOrNull() ?: 0
}
