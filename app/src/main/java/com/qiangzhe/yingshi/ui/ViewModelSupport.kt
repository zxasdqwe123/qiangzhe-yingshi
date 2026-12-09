package com.qiangzhe.yingshi.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.qiangzhe.yingshi.App
import com.qiangzhe.yingshi.data.AppContainer

/** ViewModel 统一从 AppContainer 拿依赖，省掉一堆手写 Factory。 */
@Composable
inline fun <reified VM : ViewModel> qzViewModel(
    crossinline create: (AppContainer) -> VM,
): VM {
    val app = LocalContext.current.applicationContext as App
    return viewModel(
        factory = viewModelFactory {
            initializer { create(app.container) }
        },
    )
}

object Routes {
    const val HOME = "home"
    const val LIVE = "live"
    const val SEARCH = "search"
    const val MINE = "mine"
    const val CONFIG = "config"
    const val DOWNLOAD = "download"
    const val DETAIL = "detail/{siteKey}/{vodId}?name={name}&pic={pic}&remarks={remarks}"

    fun detail(siteKey: String, vodId: String, name: String, pic: String, remarks: String): String {
        fun e(s: String) = android.net.Uri.encode(s.ifBlank { "-" })
        return "detail/${e(siteKey)}/${e(vodId)}?name=${e(name)}&pic=${e(pic)}&remarks=${e(remarks)}"
    }
}
