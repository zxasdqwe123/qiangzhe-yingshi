package com.qiangzhe.yingshi.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.qiangzhe.yingshi.data.AppContainer
import com.qiangzhe.yingshi.model.Site
import com.qiangzhe.yingshi.model.VodItem
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope

class SearchViewModel(private val container: AppContainer) : ViewModel() {

    data class SiteResult(
        val site: Site,
        val items: List<VodItem> = emptyList(),
        val error: String? = null,
        val done: Boolean = false,
    )

    data class UiState(
        val keyword: String = "",
        val searching: Boolean = false,
        val results: List<SiteResult> = emptyList(),
        val history: List<String> = emptyList(),
    ) {
        val finishedCount: Int get() = results.count { it.done }
        val totalCount: Int get() = results.sumOf { it.items.size }
    }

    private val _state = MutableStateFlow(UiState(history = readHistory()))
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var job: Job? = null

    fun search(input: String) {
        val keyword = input.trim()
        if (keyword.isBlank()) return
        job?.cancel()
        writeHistory(keyword)
        val sites = container.configRepo.state.value.config?.sites.orEmpty()
            .filter { it.supported && it.searchable != 0 }
            .take(20)
        _state.value = UiState(
            keyword = keyword,
            searching = sites.isNotEmpty(),
            results = sites.map { SiteResult(it) },
            history = readHistory(),
        )
        if (sites.isEmpty()) return
        job = viewModelScope.launch {
            supervisorScope {
                sites.forEach { site ->
                    launch {
                        val source = container.sourceFor(site) ?: return@launch
                        runCatching { source.search(keyword, 1) }.fold(
                            onSuccess = { page -> update(site) { it.copy(items = page.list, done = true) } },
                            onFailure = { e -> update(site) { it.copy(error = e.message, done = true) } },
                        )
                    }
                }
            }
            _state.update { it.copy(searching = false) }
        }
    }

    fun clearHistory() {
        container.searchPrefs.edit().remove("history").apply()
        _state.update { it.copy(history = emptyList()) }
    }

    private fun update(site: Site, block: (SiteResult) -> SiteResult) {
        _state.update { s ->
            s.copy(
                results = s.results.map {
                    if (it.site.key == site.key && it.site.api == site.api) block(it) else it
                },
            )
        }
    }

    private fun readHistory(): List<String> {
        val raw = container.searchPrefs.getString("history", null) ?: return emptyList()
        return runCatching {
            Gson().fromJson<List<String>>(raw, object : TypeToken<List<String>>() {}.type)
        }.getOrNull().orEmpty()
    }

    private fun writeHistory(keyword: String) {
        val list = (listOf(keyword) + readHistory().filterNot { it == keyword }).take(20)
        container.searchPrefs.edit().putString("history", Gson().toJson(list)).apply()
    }
}
