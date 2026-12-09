package com.qiangzhe.yingshi.ui.download

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qiangzhe.yingshi.ui.qzViewModel
import kotlin.math.roundToInt

@Composable
fun DownloadScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val vm: DownloadViewModel = qzViewModel { c -> DownloadViewModel(c, context) }
    val state by vm.state.collectAsStateWithLifecycle()
    var showHeaders by remember { mutableStateOf(false) }
    val p = state.progress

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "返回")
            }
            Text("多连接下载", style = MaterialTheme.typography.headlineSmall)
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                Card {
                    Text("下载地址", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = state.url,
                        onValueChange = vm::setUrl,
                        placeholder = { Text("粘贴直链（m3u8 / mp4 / 网盘直链）") },
                        minLines = 2,
                        maxLines = 4,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    )
                    Row(
                        modifier = Modifier.padding(top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedButton(
                            onClick = { showHeaders = !showHeaders },
                            shape = RoundedCornerShape(50),
                        ) {
                            Text(if (showHeaders) "收起请求头" else "请求头（Referer / Cookie / UA）")
                        }
                    }
                    if (showHeaders) {
                        OutlinedTextField(
                            value = state.headerText,
                            onValueChange = vm::setHeaders,
                            placeholder = { Text("每行一条：\nReferer: https://pan.quark.cn/\nCookie: xxx\nUser-Agent: xxx") },
                            minLines = 4,
                            maxLines = 10,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        )
                    }
                }
            }

            item {
                Card {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("并发连接", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.weight(1f))
                        Text(
                            "${state.connections}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Slider(
                        value = state.connections.toFloat(),
                        onValueChange = { vm.setConnections(it.roundToInt()) },
                        valueRange = 1f..256f,
                        steps = 254,
                        enabled = !state.running,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("自适应加连接", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "单连接还有余量时自动加 8 路，上限 ${(state.connections * 2).coerceAtMost(256)} 路",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = state.adaptive,
                            onCheckedChange = vm::setAdaptive,
                            enabled = !state.running,
                        )
                    }
                }
            }

            item {
                Card {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = formatSpeed(p.speedBps),
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = " /s",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 6.dp, start = 2.dp),
                        )
                        Spacer(Modifier.weight(1f))
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "${p.activeWorkers}/${p.connections} 路",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "${formatBytes(p.downloaded)} / ${if (p.total > 0) formatBytes(p.total) else "?"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (p.total > 0) {
                        LinearProgressIndicator(
                            progress = { p.percent },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp)
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                        )
                        Text(
                            text = "${(p.percent * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    if (p.perWorkerBps.isNotEmpty()) {
                        Text(
                            text = "逐连接速度",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
                        )
                        val maxBps = (p.perWorkerBps.maxOrNull() ?: 1L).coerceAtLeast(1L)
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            p.perWorkerBps.take(16).forEachIndexed { index, bps ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "${index + 1}".padStart(2),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.width(20.dp),
                                    )
                                    Box(
                                        Modifier
                                            .weight(1f)
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                    ) {
                                        Box(
                                            Modifier
                                                .fillMaxWidth((bps.toFloat() / maxBps).coerceIn(0f, 1f))
                                                .height(6.dp)
                                                .clip(RoundedCornerShape(3.dp))
                                                .background(
                                                    if (bps < 12 * 1024) MaterialTheme.colorScheme.error
                                                    else MaterialTheme.colorScheme.primary
                                                ),
                                        )
                                    }
                                    Text(
                                        text = formatSpeed(bps),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.width(64.dp).padding(start = 6.dp),
                                    )
                                }
                            }
                            if (p.perWorkerBps.size > 16) {
                                Text(
                                    text = "…共 ${p.perWorkerBps.size} 路",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (state.running) {
                        Button(
                            onClick = vm::stop,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                            ),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Stop, null, Modifier.size(18.dp))
                            Text("停止", Modifier.padding(start = 6.dp))
                        }
                    } else {
                        Button(
                            onClick = vm::start,
                            enabled = state.url.isNotBlank(),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Download, null, Modifier.size(18.dp))
                            Text("开始下载", Modifier.padding(start = 6.dp))
                        }
                    }
                }
            }

            if (state.error != null) {
                item {
                    Text(
                        text = state.error!!,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            if (state.savedPath.isNotBlank()) {
                item {
                    Card {
                        Text("已保存", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = state.savedPath,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }

            state.log.forEach { line ->
                item {
                    Text(
                        text = line,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                Text(
                    text = "说明：并发越高不一定越快。超过 64 路后手机的文件句柄和内核 socket 缓冲会先成为瓶颈，而且单账号高并发容易被风控。逐连接速度里红色的说明那条被限速，会自动断开换线。建议从 16 开始，每档跑 10 秒记下总速，找到拐点。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(16.dp),
    ) { content() }
}

private fun formatSpeed(bps: Long): String = when {
    bps >= 1048576 -> String.format("%.2f MB", bps / 1048576.0)
    bps >= 1024 -> String.format("%.0f KB", bps / 1024.0)
    else -> "$bps B"
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1073741824 -> String.format("%.2f GB", bytes / 1073741824.0)
    bytes >= 1048576 -> String.format("%.1f MB", bytes / 1048576.0)
    bytes >= 1024 -> String.format("%.0f KB", bytes / 1024.0)
    else -> "$bytes B"
}
