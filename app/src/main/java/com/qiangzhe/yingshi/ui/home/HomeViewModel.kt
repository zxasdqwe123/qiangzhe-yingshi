package com.qiangzhe.yingshi.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qiangzhe.yingshi.data.AppContainer
import com.qiangzhe.yingshi.data.source.VodSource
import com.qiangzhe.yingshi.model.Category
import com.qiangzhe.yingshi.model.Site
import com.qiangzhe.yingshi.model.TvBoxConfig
import com.qiangzhe.yingshi.model.VodItem
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class HomeViewModel(private val container: AppContainer) : ViewModel() {

    data class UiState(
        val loading: Boolean = false,
        val error: String? = null,
        val sites: List<Site> = emptyList(),
        val site: Site? = null,
        val categories: List<Category> = emptyList(),
        val category: Category? = null,
        val items: List<VodItem> = emptyList(),
        val page: Int = 0,
        val hasMore: Boolean = false,
        val loadingMore: Boolean = false,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    val configState = container.configRepo.state

    private var source: VodSource? = null
    private var loadJob: Job? = null

    init {
        viewModelScope.launch {
            container.configRepo.state
                .map { it.config }
                .distinctUntilChanged()
                .collect(::onConfig)
        }
    }

    private fun onConfig(config: TvBoxConfig?) {
        val showAll = container.settings.state.value.showUnsupportedSites
        val sites = config?.sites.orEmpty().filter { showAll || it.supported }
        val first = sites.firstOrNull { it.supported } ?: sites.firstOrNull()
        _state.value = UiState(sites = sites)
        if (first != null) selectSite(first)
    }

    fun selectSite(site: Site) {
        val src = container.sourceFor(site)
        source = src
        loadJob?.cancel()
        _state.value = _state.value.copy(
            site = site,
            loading = src != null,
            error = if (src == null) "「${site.name}」是 ${site.typeLabel} 类型，轻量版暂不支持" else null,
            categories = emptyList(),
            category = null,
            items = emptyList(),
            page = 0,
            hasMore = false,
        )
        if (src == null) return
        loadJob = viewModelScope.launch {
            val categories = runCatching { src.categories() }.getOrElse { emptyList() }
            val first = categories.firstOrNull()
            _state.update { it.copy(categories = categories, category = first) }
            loadPage(first?.id.orEmpty(), 1)
        }
    }

    fun selectCategory(category: Category) {
        if (_state.value.category?.id == category.id) return
        loadJob?.cancel()
        _state.update {
            it.copy(category = category, items = emptyList(), page = 0, hasMore = false, error = null)
        }
        loadJob = viewModelScope.launch { loadPage(category.id, 1) }
    }

    fun loadMore() {
        val s = _state.value
        if (s.loadingMore || s.loading || !s.hasMore) return
        viewModelScope.launch { loadPage(s.category?.id.orEmpty(), s.page + 1) }
    }

    fun retry() {
        _state.value.site?.let(::selectSite)
    }

    private suspend fun loadPage(categoryId: String, page: Int) {
        val src = source ?: return
        _state.update { it.copy(loading = page == 1, loadingMore = page > 1, error = null) }
        runCatching { src.list(categoryId, page) }.fold(
            onSuccess = { result ->
                _state.update { s ->
                    s.copy(
                        loading = false,
                        loadingMore = false,
                        items = if (page == 1) result.list else s.items + result.list,
                        page = page,
                        hasMore = result.hasMore && result.list.isNotEmpty(),
                    )
                }
            },
            onFailure = { e ->
                _state.update {
                    it.copy(loading = false, loadingMore = false, error = e.message ?: "加载失败")
                }
            },
        )
    }
}
