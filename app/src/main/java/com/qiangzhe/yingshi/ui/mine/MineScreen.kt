package com.qiangzhe.yingshi.ui.mine

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qiangzhe.yingshi.BuildConfig
import com.qiangzhe.yingshi.model.Favorite
import com.qiangzhe.yingshi.model.History
import com.qiangzhe.yingshi.model.VodItem
import com.qiangzhe.yingshi.ui.components.EmptyBox
import com.qiangzhe.yingshi.ui.components.PosterImage
import com.qiangzhe.yingshi.ui.components.VodCard
import com.qiangzhe.yingshi.ui.detail.formatDuration
import com.qiangzhe.yingshi.ui.qzViewModel
import com.qiangzhe.yingshi.ui.theme.BrandGradient

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MineScreen(
    onOpenDetail: (siteKey: String, vodId: String, name: String, pic: String, remarks: String) -> Unit,
    onResume: (History) -> Unit,
    onOpenConfig: () -> Unit,
    onOpenDownload: () -> Unit,
) {
    val vm: MineViewModel = qzViewModel { MineViewModel(it) }
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val config by vm.configState.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var tab by remember { mutableIntStateOf(0) }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp)) {
            Text(
                text = "强者影视",
                style = MaterialTheme.typography.headlineSmall.copy(brush = BrandGradient),
            )
            Text(
                text = config.label.ifBlank { "未导入配置" } +
                    (config.config?.let { " · ${it.supportedSites.size} 个站点" } ?: ""),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }

        TabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.background) {
            listOf("收藏", "记录", "设置").forEachIndexed { index, title ->
                Tab(
                    selected = tab == index,
                    onClick = { tab = index },
                    text = { Text(title) },
                )
            }
        }

        when (tab) {
            0 -> FavoritesTab(favorites, onOpenDetail, vm::removeFavorite, vm::clearFavorites)
            1 -> HistoryTab(history, onResume, vm::removeHistory, vm::clearHistory)
            else -> SettingsTab(
                settings = settings,
                onUpdate = vm::updateSettings,
                onOpenConfig = onOpenConfig,
                onOpenDownload = onOpenDownload,
            )
        }
    }
}

@Composable
private fun FavoritesTab(
    favorites: List<Favorite>,
    onOpenDetail: (String, String, String, String, String) -> Unit,
    onRemove: (String, String) -> Unit,
    onClear: () -> Unit,
) {
    if (favorites.isEmpty()) {
        EmptyBox("还没有收藏，在详情页点右上角的心形即可收藏")
        return
    }
    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${favorites.size} 部",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "清空",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onClear)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 108.dp),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(favorites, key = { "${it.siteKey}_${it.vodId}" }) { fav ->
                Box {
                    VodCard(
                        vod = VodItem(
                            id = fav.vodId,
                            name = fav.name,
                            pic = fav.pic,
                            remarks = fav.remarks,
                            siteKey = fav.siteKey,
                            siteName = fav.siteName,
                        ),
                        onClick = { onOpenDetail(fav.siteKey, fav.vodId, fav.name, fav.pic, fav.remarks) },
                    )
                    IconButton(
                        onClick = { onRemove(fav.siteKey, fav.vodId) },
                        modifier = Modifier.align(Alignment.TopStart).size(30.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "移除",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryTab(
    history: List<History>,
    onResume: (History) -> Unit,
    onRemove: (String, String) -> Unit,
    onClear: () -> Unit,
) {
    if (history.isEmpty()) {
        EmptyBox("还没有观看记录")
        return
    }
    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${history.size} 条",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "清空",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onClear)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
        LazyColumn(
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(history, key = { "${it.siteKey}_${it.vodId}" }) { item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .clickable { onResume(item) }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PosterImage(
                        url = item.pic,
                        modifier = Modifier
                            .width(56.dp)
                            .height(78.dp)
                            .clip(RoundedCornerShape(10.dp)),
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 12.dp),
                    ) {
                        Text(
                            text = item.name,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${item.siteName} · ${item.episodeName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                        Spacer(Modifier.height(8.dp))
                        val fraction = if (item.durationMs > 0) {
                            (item.positionMs.toFloat() / item.durationMs).coerceIn(0f, 1f)
                        } else 0f
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(MaterialTheme.colorScheme.outline),
                        ) {
                            Box(
                                Modifier
                                    .fillMaxWidth(fraction)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(MaterialTheme.colorScheme.primary),
                            )
                        }
                        Text(
                            text = "看到 ${formatDuration(item.positionMs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    IconButton(onClick = { onRemove(item.siteKey, item.vodId) }) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "删除",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsTab(
    settings: com.qiangzhe.yingshi.data.SettingsState,
    onUpdate: ((com.qiangzhe.yingshi.data.SettingsState) -> com.qiangzhe.yingshi.data.SettingsState) -> Unit,
    onOpenConfig: () -> Unit,
    onOpenDownload: () -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            Surface(
                onClick = onOpenConfig,
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text("配置管理", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "导入或切换接口、直播源",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null)
                }
            }
        }
        item {
            Surface(
                onClick = onOpenDownload,
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text("多连接下载", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "分片并发下载直链，可看逐连接速度",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null)
                }
            }
        }
        item {
            SettingGroup("默认倍速") {
                val speeds = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    speeds.forEach { value ->
                        ChoicePill(
                            text = "${value}x",
                            selected = settings.defaultSpeed == value,
                            onClick = { onUpdate { it.copy(defaultSpeed = value) } },
                        )
                    }
                }
            }
        }
        item {
            SettingGroup("默认画面") {
                val names = listOf("适应", "裁切", "拉伸")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    names.forEachIndexed { index, name ->
                        ChoicePill(
                            text = name,
                            selected = settings.aspect == index,
                            onClick = { onUpdate { it.copy(aspect = index) } },
                        )
                    }
                }
            }
        }
        item {
            SettingSwitch("自动播放下一集", settings.autoNext) { v -> onUpdate { it.copy(autoNext = v) } }
        }
        item {
            SettingSwitch("手势控制（滑动调亮度/音量/进度）", settings.gesture) { v ->
                onUpdate { it.copy(gesture = v) }
            }
        }
        item {
            SettingSwitch("记住播放进度", settings.rememberProgress) { v ->
                onUpdate { it.copy(rememberProgress = v) }
            }
        }
        item {
            SettingSwitch("显示暂不支持的站点", settings.showUnsupportedSites) { v ->
                onUpdate { it.copy(showUnsupportedSites = v) }
            }
        }
        item {
            Column(Modifier.padding(top = 8.dp, bottom = 24.dp)) {
                Text(
                    text = "强者影视 ${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "App 不提供任何影视内容，内容来自你自己导入的配置。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun SettingGroup(title: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Box(Modifier.padding(top = 10.dp)) { content() }
    }
}

@Composable
private fun SettingSwitch(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(start = 16.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun ChoicePill(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(
                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    )
}
