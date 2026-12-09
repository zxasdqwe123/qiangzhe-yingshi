package com.qiangzhe.yingshi.ui.live

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qiangzhe.yingshi.data.AppContainer
import com.qiangzhe.yingshi.data.LiveGroup
import com.qiangzhe.yingshi.player.PlayerArgs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class LiveViewModel(private val container: AppContainer) : ViewModel() {

    data class UiState(
        val loading: Boolean = false,
        val error: String? = null,
        val groups: List<LiveGroup> = emptyList(),
        val groupIndex: Int = 0,
        val channelIndex: Int = -1,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    val configState = container.configRepo.state

    init {
        viewModelScope.launch {
            container.configRepo.state
                .map { it.config }
                .distinctUntilChanged()
                .collect { config ->
                    if (config == null) {
                        _state.value = UiState()
                    } else {
                        load()
                    }
                }
        }
    }

    fun load() {
        val config = container.configRepo.state.value.config ?: return
        _state.value = UiState(loading = true)
        viewModelScope.launch {
            runCatching { container.liveRepo.load(config) }.fold(
                onSuccess = { groups ->
                    _state.value = UiState(groups = groups, groupIndex = 0)
                },
                onFailure = { e ->
                    _state.value = UiState(error = e.message ?: "直播源加载失败")
                },
            )
        }
    }

    fun selectGroup(index: Int) {
        _state.update { it.copy(groupIndex = index) }
    }

    fun markPlayed(groupIndex: Int, channelIndex: Int) {
        _state.update { it.copy(groupIndex = groupIndex, channelIndex = channelIndex) }
    }

    /** 把频道的多个地址当成"线路"，播放器里可以切换。 */
    fun playerArgs(groupIndex: Int, channelIndex: Int): PlayerArgs? {
        val group = _state.value.groups.getOrNull(groupIndex) ?: return null
        val channel = group.channels.getOrNull(channelIndex) ?: return null
        if (channel.urls.isEmpty()) return null
        return PlayerArgs(
            siteKey = "",
            vodId = "",
            title = channel.name,
            pic = "",
            remarks = group.name,
            siteName = group.name,
            flag = "直播",
            episodeIndex = 0,
            episodeNames = channel.urls.mapIndexed { i, _ -> "线路 ${i + 1}" },
            episodeUrls = channel.urls,
        )
    }
}
