package com.qiangzhe.yingshi.model

import com.google.gson.annotations.SerializedName

// ---------- TVBox 配置文件（接口）结构 ----------
// 只声明轻量版用得到的字段，其余字段靠 Gson 忽略。

data class TvBoxConfig(
    val sites: List<Site> = emptyList(),
    val lives: List<LiveSource> = emptyList(),
    val parses: List<Parse> = emptyList(),
    val flags: List<String> = emptyList(),
    val spider: String? = null,
    val wallpaper: String? = null,
    val warningText: String? = null,
) {
    val supportedSites: List<Site> get() = sites.filter { it.supported }
}

data class Site(
    val key: String = "",
    val name: String = "",
    val type: Int = 0,
    val api: String = "",
    val searchable: Int = 1,
    val quickSearch: Int = 1,
    val filterable: Int = 1,
    val ext: String? = null,
    val jar: String? = null,
    val playerType: Int? = null,
    val categories: List<String>? = null,
    val header: Map<String, String>? = null,
) {
    /** 轻量版只实现苹果 CMS 的 XML(0) 与 JSON(1) 两种直连接口。 */
    val supported: Boolean get() = (type == 0 || type == 1) && api.startsWith("http")
    val typeLabel: String
        get() = when (type) {
            0 -> "XML"
            1 -> "JSON"
            3 -> "JAR"
            4 -> "DRPY"
            else -> "类型$type"
        }
}

data class LiveSource(
    val name: String = "",
    val type: Int = 0,
    val url: String = "",
    val group: String? = null,
    val playerType: Int? = null,
    val channels: List<LiveChannel>? = null,
)

data class LiveChannel(
    val name: String = "",
    val urls: List<String> = emptyList(),
)

data class Parse(
    val name: String = "",
    val type: Int = 0,
    val url: String = "",
    val ext: Map<String, String>? = null,
    val header: Map<String, String>? = null,
)

// ---------- 运行时用的数据模型 ----------

data class Category(val id: String, val name: String)

data class Episode(val name: String, val url: String)

data class PlaySource(val flag: String, val episodes: List<Episode>)

data class VodItem(
    val id: String,
    val name: String,
    val pic: String = "",
    val remarks: String = "",
    val content: String = "",
    val year: String = "",
    val area: String = "",
    val typeName: String = "",
    val actor: String = "",
    val director: String = "",
    val sources: List<PlaySource> = emptyList(),
    val siteKey: String = "",
    val siteName: String = "",
) {
    val hasDetail: Boolean get() = sources.isNotEmpty()
}

data class VodPage(
    val list: List<VodItem> = emptyList(),
    val page: Int = 1,
    val pageCount: Int = 1,
    val total: Int = 0,
    val limit: Int = 0,
) {
    val hasMore: Boolean get() = page < pageCount
}

// ---------- 本地记录 ----------

data class Favorite(
    val siteKey: String,
    val vodId: String,
    val name: String,
    val pic: String,
    val remarks: String,
    val siteName: String,
    val savedAt: Long = System.currentTimeMillis(),
)

data class History(
    val siteKey: String,
    val vodId: String,
    val name: String,
    val pic: String,
    val remarks: String,
    val siteName: String,
    val flag: String,
    val episodeName: String,
    val episodeIndex: Int,
    val episodeUrl: String,
    val positionMs: Long,
    val durationMs: Long,
    val watchedAt: Long = System.currentTimeMillis(),
)

data class SavedConfig(
    val name: String,
    val url: String,
    val updatedAt: Long = System.currentTimeMillis(),
)
