package com.qiangzhe.yingshi.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.qiangzhe.yingshi.model.Favorite
import com.qiangzhe.yingshi.model.History
import com.qiangzhe.yingshi.model.VodItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/** 收藏、观看记录、播放进度：量很小，直接存成 JSON 文件，不引入数据库。 */
class Store(context: Context) {

    private val dir = File(context.filesDir, "store").apply { mkdirs() }
    private val gson = Gson()

    private val favoritesFile = File(dir, "favorites.json")
    private val historyFile = File(dir, "history.json")
    private val progressFile = File(dir, "progress.json")

    private val _favorites = MutableStateFlow(readFavorites())
    val favorites: StateFlow<List<Favorite>> = _favorites.asStateFlow()

    private val _history = MutableStateFlow(readHistory())
    val history: StateFlow<List<History>> = _history.asStateFlow()

    private var progress: MutableMap<String, Long> = readProgress()

    fun isFavorite(siteKey: String, vodId: String): Boolean =
        _favorites.value.any { it.siteKey == siteKey && it.vodId == vodId }

    /** 返回操作后是否处于"已收藏"。 */
    fun toggleFavorite(vod: VodItem): Boolean {
        val list = _favorites.value.toMutableList()
        val index = list.indexOfFirst { it.siteKey == vod.siteKey && it.vodId == vod.id }
        if (index >= 0) {
            list.removeAt(index)
        } else {
            list.add(
                0,
                Favorite(
                    siteKey = vod.siteKey,
                    vodId = vod.id,
                    name = vod.name,
                    pic = vod.pic,
                    remarks = vod.remarks,
                    siteName = vod.siteName,
                ),
            )
        }
        _favorites.value = list
        write(favoritesFile, list)
        return index < 0
    }

    fun removeFavorite(siteKey: String, vodId: String) {
        val list = _favorites.value.filterNot { it.siteKey == siteKey && it.vodId == vodId }
        _favorites.value = list
        write(favoritesFile, list)
    }

    fun clearFavorites() {
        _favorites.value = emptyList()
        write(favoritesFile, emptyList<Favorite>())
    }

    fun addHistory(item: History) {
        val list = _history.value.filterNot { it.siteKey == item.siteKey && it.vodId == item.vodId }.toMutableList()
        list.add(0, item)
        val trimmed = list.take(200)
        _history.value = trimmed
        write(historyFile, trimmed)
    }

    fun clearHistory() {
        _history.value = emptyList()
        write(historyFile, emptyList<History>())
        progress.clear()
        write(progressFile, progress)
    }

    fun removeHistory(siteKey: String, vodId: String) {
        val list = _history.value.filterNot { it.siteKey == siteKey && it.vodId == vodId }
        _history.value = list
        write(historyFile, list)
    }

    /** 同一个剧集用"站点 + 剧集地址"当键，跨集不串。 */
    fun positionOf(siteKey: String, episodeUrl: String): Long = progress[key(siteKey, episodeUrl)] ?: 0L

    fun savePosition(siteKey: String, episodeUrl: String, positionMs: Long) {
        progress[key(siteKey, episodeUrl)] = positionMs
        if (progress.size > 600) {
            val keep = progress.entries.sortedByDescending { it.value }.take(400).associate { it.key to it.value }
            progress = keep.toMutableMap()
        }
        write(progressFile, progress)
    }

    private fun key(siteKey: String, episodeUrl: String) = "$siteKey|$episodeUrl"

    private fun readFavorites(): List<Favorite> = readOrNull(favoritesFile) ?: emptyList()

    private fun readHistory(): List<History> = readOrNull(historyFile) ?: emptyList()

    private fun readProgress(): MutableMap<String, Long> = readOrNull(progressFile) ?: mutableMapOf()

    private inline fun <reified T> readOrNull(file: File): T? {
        if (!file.exists()) return null
        return runCatching {
            gson.fromJson<T>(file.readText(), object : TypeToken<T>() {}.type)
        }.getOrNull()
    }

    private fun write(file: File, value: Any) {
        runCatching { file.writeText(gson.toJson(value)) }
    }
}
