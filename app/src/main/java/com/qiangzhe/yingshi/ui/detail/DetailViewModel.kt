package com.qiangzhe.yingshi.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qiangzhe.yingshi.data.AppContainer
import com.qiangzhe.yingshi.model.History
import com.qiangzhe.yingshi.model.VodItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class DetailViewModel(private val container: AppContainer) : ViewModel() {

    data class UiState(
        val loading: Boolean = true,
        val error: String? = null,
        val item: VodItem? = null,
        val sourceIndex: Int = 0,
        val favorite: Boolean = false,
        val resume: History? = null,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var loaded = false

    fun load(siteKey: String, vodId: String, name: String, pic: String, remarks: String) {
        if (loaded) return
        loaded = true
        val site = container.siteByKey(siteKey)
        val source = site?.let { container.sourceFor(it) }
        if (source == null) {
            _state.value = UiState(
                loading = false,
                error = "这个站点当前不可用（可能已被移除或类型不支持）",
                item = VodItem(id = vodId, name = name, pic = pic, remarks = remarks, siteKey = siteKey, siteName = site?.name.orEmpty()),
            )
            return
        }
        _state.value = UiState(
            loading = true,
            item = VodItem(id = vodId, name = name, pic = pic, remarks = remarks, siteKey = siteKey, siteName = site.name),
            favorite = container.store.isFavorite(siteKey, vodId),
            resume = container.store.history.value.firstOrNull { it.siteKey == siteKey && it.vodId == vodId },
        )
        viewModelScope.launch {
            runCatching { source.detail(vodId) }.fold(
                onSuccess = { detail ->
                    if (detail == null || detail.sources.isEmpty()) {
                        _state.update { it.copy(loading = false, error = "没有拿到播放列表") }
                    } else {
                        _state.update { it.copy(loading = false, item = detail) }
                    }
                },
                onFailure = { e ->
                    _state.update { it.copy(loading = false, error = e.message ?: "加载失败") }
                },
            )
        }
    }

    fun selectSource(index: Int) {
        _state.update { it.copy(sourceIndex = index) }
    }

    fun toggleFavorite() {
        val item = _state.value.item ?: return
        val now = container.store.toggleFavorite(item)
        _state.update { it.copy(favorite = now) }
    }
}
