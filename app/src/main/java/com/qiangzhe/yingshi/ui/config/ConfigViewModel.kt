package com.qiangzhe.yingshi.ui.config

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qiangzhe.yingshi.data.AppContainer
import com.qiangzhe.yingshi.data.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ConfigViewModel(private val container: AppContainer) : ViewModel() {

    val state = container.configRepo.state

    fun loadUrl(url: String) {
        if (url.isBlank()) return
        viewModelScope.launch { container.configRepo.refresh(url) }
    }

    fun importText(text: String) {
        if (text.isBlank()) return
        container.configRepo.importText(text, label = "手动导入")
    }

    fun importFile(context: Context, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val bytes = runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }.getOrNull() ?: return@launch
            val name = uri.lastPathSegment?.substringAfterLast('/') ?: "文件导入"
            container.configRepo.importText(Http.decode(bytes, null), label = name)
        }
    }

    fun remove(url: String) = container.configRepo.removeSaved(url)
}
