package com.qiangzhe.yingshi.ui.mine

import androidx.lifecycle.ViewModel
import com.qiangzhe.yingshi.data.AppContainer
import com.qiangzhe.yingshi.data.SettingsState

class MineViewModel(private val container: AppContainer) : ViewModel() {

    val favorites = container.store.favorites
    val history = container.store.history
    val configState = container.configRepo.state
    val settings = container.settings.state

    fun removeFavorite(siteKey: String, vodId: String) = container.store.removeFavorite(siteKey, vodId)

    fun clearFavorites() = container.store.clearFavorites()

    fun removeHistory(siteKey: String, vodId: String) = container.store.removeHistory(siteKey, vodId)

    fun clearHistory() = container.store.clearHistory()

    fun updateSettings(block: (SettingsState) -> SettingsState) = container.settings.update(block)
}
