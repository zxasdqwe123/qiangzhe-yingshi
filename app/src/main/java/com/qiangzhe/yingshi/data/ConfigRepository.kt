package com.qiangzhe.yingshi.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.qiangzhe.yingshi.model.SavedConfig
import com.qiangzhe.yingshi.model.TvBoxConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class ConfigState(
    val loading: Boolean = false,
    val error: String? = null,
    val config: TvBoxConfig? = null,
    val label: String = "",
    val url: String = "",
    val raw: String = "",
    val saved: List<SavedConfig> = emptyList(),
)

/** 配置（接口）的加载、缓存、保存。App 不内置任何内容源，全部由用户导入。 */
class ConfigRepository(context: Context) {

    private val prefs = context.getSharedPreferences("qz_config", Context.MODE_PRIVATE)
    private val gson = Gson()

    private val _state = MutableStateFlow(ConfigState())
    val state: StateFlow<ConfigState> = _state.asStateFlow()

    init {
        val raw = prefs.getString("raw", "").orEmpty()
        val label = prefs.getString("label", "").orEmpty()
        val url = prefs.getString("url", "").orEmpty()
        val saved = readSaved()
        val config = if (raw.isBlank()) null else runCatching { ConfigParser.parse(raw) }.getOrNull()
        _state.value = ConfigState(config = config, label = label, url = url, raw = raw, saved = saved)
    }

    suspend fun refresh(url: String, remember: Boolean = true) {
        _state.update { it.copy(loading = true, error = null) }
        val result = runCatching {
            val text = Http.getText(url.trim())
            ConfigParser.parse(text) to text
        }
        result.fold(
            onSuccess = { (config, text) ->
                val name = config.savedLabelFrom(url)
                if (remember) addSaved(SavedConfig(name = name, url = url.trim()))
                persist(text, name, url.trim())
                _state.update {
                    it.copy(loading = false, error = null, config = config, label = name, url = url.trim(), raw = text)
                }
            },
            onFailure = { e ->
                _state.update {
                    it.copy(loading = false, error = "加载失败：${e.message ?: e.javaClass.simpleName}")
                }
            },
        )
    }

    fun importText(text: String, label: String = "本地导入") {
        _state.update { it.copy(loading = true, error = null) }
        runCatching { ConfigParser.parse(text) }.fold(
            onSuccess = { config ->
                persist(text, label, "")
                _state.update { it.copy(loading = false, error = null, config = config, label = label, url = "", raw = text) }
            },
            onFailure = { e ->
                _state.update { it.copy(loading = false, error = "导入失败：${e.message}") }
            },
        )
    }

    fun removeSaved(url: String) {
        val list = readSaved().filterNot { it.url == url }
        prefs.edit().putString("saved", gson.toJson(list)).apply()
        _state.update { it.copy(saved = list) }
    }

    private fun addSaved(item: SavedConfig) {
        val list = readSaved().filterNot { it.url == item.url }.toMutableList()
        list.add(0, item)
        val trimmed = list.take(20)
        prefs.edit().putString("saved", gson.toJson(trimmed)).apply()
        _state.update { it.copy(saved = trimmed) }
    }

    private fun persist(raw: String, label: String, url: String) {
        prefs.edit().putString("raw", raw).putString("label", label).putString("url", url).apply()
    }

    private fun readSaved(): List<SavedConfig> {
        val s = prefs.getString("saved", null) ?: return emptyList()
        return runCatching {
            gson.fromJson<List<SavedConfig>>(s, object : TypeToken<List<SavedConfig>>() {}.type)
        }.getOrNull() ?: emptyList()
    }

    private fun TvBoxConfig.savedLabelFrom(url: String): String {
        val host = runCatching {
            java.net.URI(url).host?.removePrefix("www.") ?: url
        }.getOrDefault(url)
        return host
    }
}
