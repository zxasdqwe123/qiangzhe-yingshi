package com.qiangzhe.yingshi.ui.download

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qiangzhe.yingshi.data.AppContainer
import com.qiangzhe.yingshi.data.download.MultiConnDownloader
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

class DownloadViewModel(
    private val container: AppContainer,
    private val context: Context,
) : ViewModel() {

    data class UiState(
        val url: String = "",
        val headerText: String = "",
        val connections: Int = 32,
        val adaptive: Boolean = true,
        val running: Boolean = false,
        val progress: MultiConnDownloader.Progress = MultiConnDownloader.Progress(),
        val savedPath: String = "",
        val error: String? = null,
        val log: List<String> = emptyList(),
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var job: Job? = null
    private val downloader = MultiConnDownloader(container.httpClient)

    fun setUrl(v: String) = _state.update { it.copy(url = v) }
    fun setHeaders(v: String) = _state.update { it.copy(headerText = v) }
    fun setConnections(v: Int) = _state.update { it.copy(connections = v) }
    fun setAdaptive(v: Boolean) = _state.update { it.copy(adaptive = v) }

    fun start() {
        val s = _state.value
        if (s.url.isBlank() || s.running) return
        val headers = parseHeaders(s.headerText)
        val dir = File(context.getExternalFilesDir("downloads"), "").apply { mkdirs() }
        val name = guessName(s.url)
        val dest = File(dir, name)

        _state.update {
            it.copy(
                running = true,
                error = null,
                savedPath = "",
                log = emptyList(),
                progress = MultiConnDownloader.Progress(),
            )
        }
        job = viewModelScope.launch {
            runCatching {
                downloader.download(
                    url = s.url.trim(),
                    headers = headers,
                    dest = dest,
                    options = MultiConnDownloader.Options(
                        connections = s.connections,
                        maxConnections = (s.connections * 2).coerceAtMost(128),
                        adaptive = s.adaptive,
                    ),
                ) { p ->
                    _state.update { it.copy(progress = p) }
                }
            }.fold(
                onSuccess = { r ->
                    _state.update {
                        it.copy(
                            running = false,
                            savedPath = r.file.absolutePath,
                            log = it.log + "完成：${r.bytes / 1048576} MB，平均 ${r.avgBps / 1048576} MB/s，耗时 ${r.elapsedMs / 1000}s",
                        )
                    }
                },
                onFailure = { e ->
                    _state.update {
                        it.copy(running = false, error = e.message ?: e.javaClass.simpleName)
                    }
                },
            )
        }
    }

    fun stop() {
        downloader.stop()
        job?.cancel()
        _state.update { it.copy(running = false) }
    }

    override fun onCleared() {
        downloader.stop()
        super.onCleared()
    }

    /** 支持 "Key: Value" 每行一条，兼容 夸克 需要的 Referer / Cookie / User-Agent。 */
    private fun parseHeaders(text: String): Map<String, String> = text.lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() && it.contains(':') }
        .mapNotNull {
            val i = it.indexOf(':')
            val k = it.substring(0, i).trim()
            val v = it.substring(i + 1).trim()
            if (k.isEmpty() || v.isEmpty()) null else k to v
        }
        .toMap()

    private fun guessName(url: String): String {
        val path = runCatching { java.net.URI(url).path }.getOrNull().orEmpty()
        val base = path.substringAfterLast('/').substringBefore('?')
        val clean = base.ifBlank { "video_${System.currentTimeMillis()}" }
        return if (clean.contains('.')) clean else "$clean.mp4"
    }
}
