package com.qiangzhe.yingshi.data

import android.content.Context
import android.content.SharedPreferences
import com.qiangzhe.yingshi.data.source.SourceFactory
import com.qiangzhe.yingshi.data.source.VodSource
import com.qiangzhe.yingshi.model.LiveChannel
import com.qiangzhe.yingshi.model.LiveSource
import com.qiangzhe.yingshi.model.Site
import com.qiangzhe.yingshi.model.TvBoxConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SettingsState(
    val defaultSpeed: Float = 1f,
    val aspect: Int = 0,            // 0 适应 1 裁切 2 拉伸
    val autoNext: Boolean = true,
    val gesture: Boolean = true,
    val rememberProgress: Boolean = true,
    val showUnsupportedSites: Boolean = false,
)

/** 播放器与界面相关设置。 */
class Settings(private val prefs: SharedPreferences) {

    private val _state = MutableStateFlow(read())
    val state: StateFlow<SettingsState> = _state.asStateFlow()

    fun update(block: (SettingsState) -> SettingsState) {
        val new = block(_state.value)
        prefs.edit()
            .putFloat("defaultSpeed", new.defaultSpeed)
            .putInt("aspect", new.aspect)
            .putBoolean("autoNext", new.autoNext)
            .putBoolean("gesture", new.gesture)
            .putBoolean("rememberProgress", new.rememberProgress)
            .putBoolean("showUnsupportedSites", new.showUnsupportedSites)
            .apply()
        _state.value = new
    }

    private fun read() = SettingsState(
        defaultSpeed = prefs.getFloat("defaultSpeed", 1f),
        aspect = prefs.getInt("aspect", 0),
        autoNext = prefs.getBoolean("autoNext", true),
        gesture = prefs.getBoolean("gesture", true),
        rememberProgress = prefs.getBoolean("rememberProgress", true),
        showUnsupportedSites = prefs.getBoolean("showUnsupportedSites", false),
    )
}

/** 直播源展开后的分组。 */
data class LiveGroup(val name: String, val channels: List<LiveChannel>)

class LiveRepository {

    suspend fun load(config: TvBoxConfig): List<LiveGroup> {
        val result = mutableListOf<LiveGroup>()
        val multiSource = config.lives.size > 1
        config.lives.forEach { source ->
            val inline = source.channels
            when {
                !inline.isNullOrEmpty() -> {
                    result.add(LiveGroup(source.group ?: source.name, inline))
                }
                source.url.startsWith("http") -> {
                    val parsed = runCatching { M3uParser.parse(Http.getText(source.url)) }.getOrNull()
                    val groups = parsed?.map { LiveGroup(it.group ?: it.name, it.channels.orEmpty()) }
                    if (groups.isNullOrEmpty()) {
                        result.add(LiveGroup(source.name, listOf(LiveChannel(source.name, listOf(source.url)))))
                    } else if (multiSource) {
                        // 多个直播源时保留"源名"这一层，同名分组不混在一起
                        groups.forEach { g -> result.add(g.copy(name = "${source.name} · ${g.name}")) }
                    } else {
                        result.addAll(groups)
                    }
                }
            }
        }
        return result
    }
}

/** 手工依赖容器：项目小，没必要上 DI 框架。 */
class AppContainer(context: Context) {
    val configRepo = ConfigRepository(context)
    val store = Store(context)
    val settings = Settings(context.getSharedPreferences("qz_settings", Context.MODE_PRIVATE))
    val searchPrefs: SharedPreferences = context.getSharedPreferences("qz_search", Context.MODE_PRIVATE)
    val httpClient: okhttp3.OkHttpClient get() = Http.client
    val liveRepo = LiveRepository()
    val parseResolver = ParseResolver { configRepo.state.value.config }

    fun sourceFor(site: Site): VodSource? = SourceFactory.create(site)

    fun siteByKey(key: String): Site? = configRepo.state.value.config?.sites?.firstOrNull { it.key == key }
}
