package com.qiangzhe.yingshi.player

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.media.AudioManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.qiangzhe.yingshi.data.AppContainer
import com.qiangzhe.yingshi.model.History
import com.qiangzhe.yingshi.ui.detail.formatDuration
import kotlinx.coroutines.delay
import kotlin.math.abs

private enum class Panel { EPISODES, SPEED, ASPECT, TRACKS }

private const val ASPECT_FIT = 0
private const val ASPECT_ZOOM = 1
private const val ASPECT_FILL = 2

private val SPEEDS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f)
private val ASPECT_NAMES = listOf("适应屏幕", "裁切铺满", "拉伸铺满")

@Composable
fun PlayerScreen(
    initialArgs: PlayerArgs,
    container: AppContainer,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val settings by container.settings.state.collectAsStateWithLifecycle()

    var args by remember { mutableStateOf(initialArgs) }
    val currentArgs by rememberUpdatedState(args)
    var controller by remember { mutableStateOf<MediaController?>(null) }
    var playerView by remember { mutableStateOf<PlayerView?>(null) }

    var resolving by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var retryKey by remember { mutableIntStateOf(0) }
    var isPlaying by remember { mutableStateOf(false) }
    var buffering by remember { mutableStateOf(false) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var seeking by remember { mutableStateOf(false) }

    var controlsVisible by remember { mutableStateOf(true) }
    var locked by remember { mutableStateOf(false) }
    var panel by remember { mutableStateOf<Panel?>(null) }
    var hud by remember { mutableStateOf<String?>(null) }
    var speed by remember { mutableFloatStateOf(settings.defaultSpeed) }
    var aspect by remember { mutableIntStateOf(settings.aspect) }
    var trackGroups by remember { mutableStateOf<List<Tracks.Group>>(emptyList()) }

    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVolume = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }

    fun saveProgress() {
        val c = controller ?: return
        if (!settings.rememberProgress || args.vodId.isBlank()) return
        val pos = c.currentPosition.coerceAtLeast(0)
        if (pos < 3000) return
        container.store.savePosition(args.siteKey, args.episodeUrl, pos)
        container.store.addHistory(
            History(
                siteKey = args.siteKey,
                vodId = args.vodId,
                name = args.title,
                pic = args.pic,
                remarks = args.remarks,
                siteName = args.siteName,
                flag = args.flag,
                episodeName = args.episodeName,
                episodeIndex = args.episodeIndex,
                episodeUrl = args.episodeUrl,
                positionMs = pos,
                durationMs = c.duration.coerceAtLeast(0),
            ),
        )
    }

    // ---- 连接播放服务 ----
    val future = remember {
        MediaController.Builder(
            context,
            SessionToken(context, ComponentName(context, PlaybackService::class.java)),
        ).buildAsync()
    }
    DisposableEffect(Unit) {
        future.addListener(
            { controller = runCatching { future.get() }.getOrNull() },
            ContextCompat.getMainExecutor(context),
        )
        onDispose {
            saveProgress()
            playerView?.player = null
            MediaController.releaseFuture(future)
        }
    }

    // ---- 监听播放状态 ----
    DisposableEffect(controller) {
        val c = controller ?: return@DisposableEffect onDispose {}
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) duration = c.duration.coerceAtLeast(0)
                if (state == Player.STATE_ENDED && settings.autoNext) {
                    val next = currentArgs.episodeIndex + 1
                    if (next < currentArgs.episodeUrls.size) {
                        saveProgress()
                        args = currentArgs.withEpisode(next)
                    }
                }
            }

            override fun onPlayerError(e: PlaybackException) {
                error = "播放失败（${e.errorCodeName}）"
            }

            override fun onTracksChanged(tracks: Tracks) {
                trackGroups = tracks.groups.filter {
                    it.length > 0 && (it.type == C.TRACK_TYPE_AUDIO ||
                        it.type == C.TRACK_TYPE_TEXT ||
                        it.type == C.TRACK_TYPE_VIDEO)
                }
            }
        }
        c.addListener(listener)
        onDispose { c.removeListener(listener) }
    }

    // ---- 解析地址并起播 ----
    LaunchedEffect(controller, args, retryKey) {
        val c = controller ?: return@LaunchedEffect
        resolving = true
        error = null
        val raw = args.episodeUrl
        if (raw.isBlank()) {
            error = "这一集没有播放地址"
            resolving = false
            return@LaunchedEffect
        }
        val real = runCatching { container.parseResolver.resolve(raw) }.getOrDefault(raw)
        val item = MediaItem.Builder()
            .setUri(real)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(args.title.ifBlank { args.episodeName })
                    .setArtist(args.episodeName.takeIf { it != args.title }.orEmpty())
                    .build(),
            )
            .build()
        c.setMediaItem(item, args.startPositionMs)
        c.setPlaybackSpeed(speed)
        c.prepare()
        c.play()
        resolving = false
    }

    // ---- 进度轮询 ----
    LaunchedEffect(controller) {
        val c = controller ?: return@LaunchedEffect
        while (true) {
            if (!seeking) position = c.currentPosition.coerceAtLeast(0)
            if (c.duration > 0) duration = c.duration
            delay(500)
        }
    }

    // ---- 退到后台时记进度 ----
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) saveProgress()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // ---- 控件自动隐藏 ----
    LaunchedEffect(controlsVisible, isPlaying, panel, locked) {
        if (controlsVisible && isPlaying && panel == null && !locked) {
            delay(3500)
            controlsVisible = false
        }
    }

    BackHandler {
        when {
            panel != null -> panel = null
            locked -> {
                locked = false
                controlsVisible = true
            }
            else -> {
                saveProgress()
                controller?.stop()
                onBack()
            }
        }
    }

    val resizeMode = when (aspect) {
        ASPECT_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        ASPECT_FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(locked) {
                detectTapGestures(
                    onTap = { controlsVisible = !controlsVisible },
                    onDoubleTap = { if (!locked) controller?.let { if (it.isPlaying) it.pause() else it.play() } },
                )
            }
            .pointerInput(locked, settings.gesture) {
                if (locked || !settings.gesture) return@pointerInput
                var mode = 0
                var totalX = 0f
                var totalY = 0f
                var startX = 0f
                var startValue = 0f
                var seekTarget = 0L
                detectDragGestures(
                    onDragStart = { offset ->
                        mode = 0
                        totalX = 0f
                        totalY = 0f
                        startX = offset.x
                        seekTarget = position
                    },
                    onDrag = { change, drag ->
                        change.consume()
                        totalX += drag.x
                        totalY += drag.y
                        if (mode == 0 && (abs(totalX) > 14f || abs(totalY) > 14f)) {
                            mode = if (abs(totalX) > abs(totalY)) 1
                            else if (startX < size.width / 2f) 2 else 3
                            startValue = when (mode) {
                                1 -> position.toFloat()
                                2 -> activity?.window?.attributes?.screenBrightness?.takeIf { it >= 0f } ?: 0.5f
                                else -> audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
                            }
                        }
                        when (mode) {
                            1 -> {
                                val span = (duration - 5000).coerceAtLeast(10_000)
                                seekTarget = (startValue + totalX / size.width * span).toLong()
                                    .coerceIn(0L, duration.coerceAtLeast(0))
                                hud = "${if (totalX > 0) "快进" else "快退"} ${formatDuration(seekTarget)}"
                            }
                            2 -> {
                                val value = (startValue - totalY / size.height * 1.2f).coerceIn(0.02f, 1f)
                                activity?.window?.let { w ->
                                    w.attributes = w.attributes.apply { screenBrightness = value }
                                }
                                hud = "亮度 ${(value * 100).toInt()}%"
                            }
                            3 -> {
                                val value = (startValue - totalY / size.height * maxVolume * 1.3f)
                                    .coerceIn(0f, maxVolume.toFloat())
                                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, value.toInt(), 0)
                                hud = "音量 ${(value / maxVolume * 100).toInt()}%"
                            }
                        }
                    },
                    onDragEnd = {
                        if (mode == 1) {
                            controller?.seekTo(seekTarget)
                            position = seekTarget
                        }
                        mode = 0
                        hud = null
                    },
                    onDragCancel = {
                        mode = 0
                        hud = null
                    },
                )
            },
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).also { pv ->
                    pv.useController = false
                    pv.setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    pv.resizeMode = resizeMode
                    pv.player = controller
                    playerView = pv
                }
            },
            update = { pv ->
                pv.player = controller
                pv.resizeMode = resizeMode
            },
            modifier = Modifier.fillMaxSize(),
        )

        if (resolving || buffering) {
            CircularProgressIndicator(
                color = Color.White,
                strokeWidth = 3.dp,
                modifier = Modifier.align(Alignment.Center).size(42.dp),
            )
        }

        error?.let { message ->
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(message, color = Color.White, style = MaterialTheme.typography.titleMedium)
                Row(Modifier.padding(top = 14.dp)) {
                    IconButton(onClick = { retryKey++ }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "重试", tint = Color.White)
                    }
                }
            }
        }

        hud?.let { text ->
            Text(
                text = text,
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 72.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0x99000000))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }

        AnimatedVisibility(
            visible = controlsVisible && !locked && error == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Controls(
                title = args.title,
                subtitle = args.episodeName,
                isPlaying = isPlaying,
                position = position,
                duration = duration,
                speed = speed,
                aspect = aspect,
                hasEpisodes = args.episodeUrls.size > 1,
                onBack = {
                    saveProgress()
                    controller?.stop()
                    onBack()
                },
                onLock = {
                    locked = true
                    controlsVisible = true
                },
                onPlayPause = { controller?.let { if (it.isPlaying) it.pause() else it.play() } },
                onPrev = {
                    if (args.episodeIndex > 0) {
                        saveProgress()
                        args = args.withEpisode(args.episodeIndex - 1)
                    }
                },
                onNext = {
                    if (args.episodeIndex < args.episodeUrls.size - 1) {
                        saveProgress()
                        args = args.withEpisode(args.episodeIndex + 1)
                    }
                },
                onSeek = { value ->
                    seeking = true
                    position = value.toLong()
                },
                onSeekFinished = { value ->
                    controller?.seekTo(value.toLong())
                    seeking = false
                },
                onPanel = { panel = it },
            )
        }

        if (locked) {
            IconButton(
                onClick = {
                    locked = false
                    controlsVisible = true
                },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(12.dp),
            ) {
                Icon(
                    Icons.Rounded.LockOpen,
                    contentDescription = "解锁",
                    tint = Color.White.copy(alpha = if (controlsVisible) 1f else 0.35f),
                )
            }
        }

        panel?.let { current ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x66000000))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { panel = null },
            ) {
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .width(300.dp)
                        .background(Color(0xF210141C))
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { /* 吞掉点击，避免关闭 */ }
                        .padding(16.dp),
                ) {
                    when (current) {
                        Panel.EPISODES -> EpisodesPanel(args, onPick = { index ->
                            saveProgress()
                            args = args.withEpisode(index)
                            panel = null
                        })
                        Panel.SPEED -> OptionsPanel(
                            title = "播放速度",
                            options = SPEEDS.map { "${it}x" },
                            selected = SPEEDS.indexOf(speed).coerceAtLeast(0),
                            onPick = { index ->
                                speed = SPEEDS[index]
                                controller?.setPlaybackSpeed(speed)
                                panel = null
                            },
                        )
                        Panel.ASPECT -> OptionsPanel(
                            title = "画面比例",
                            options = ASPECT_NAMES,
                            selected = aspect,
                            onPick = { index ->
                                aspect = index
                                container.settings.update { it.copy(aspect = index) }
                                panel = null
                            },
                        )
                        Panel.TRACKS -> TracksPanel(
                            groups = trackGroups,
                            onPick = { group, index ->
                                val c = controller ?: return@TracksPanel
                                c.trackSelectionParameters = c.trackSelectionParameters.buildUpon()
                                    .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, index))
                                    .build()
                                panel = null
                            },
                            onDefault = { type ->
                                val c = controller ?: return@TracksPanel
                                c.trackSelectionParameters = c.trackSelectionParameters.buildUpon()
                                    .clearOverridesOfType(type)
                                    .build()
                                panel = null
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Controls(
    title: String,
    subtitle: String,
    isPlaying: Boolean,
    position: Long,
    duration: Long,
    speed: Float,
    aspect: Int,
    hasEpisodes: Boolean,
    onBack: () -> Unit,
    onLock: () -> Unit,
    onPlayPause: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Float) -> Unit,
    onSeekFinished: (Float) -> Unit,
    onPanel: (Panel) -> Unit,
) {
    var sliderValue by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(position) { if (!dragging) sliderValue = position.toFloat() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x55000000)),
    ) {
        // 顶栏
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "返回", tint = Color.White)
            }
            Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                Text(
                    text = title,
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle.isNotBlank() && subtitle != title) {
                    Text(
                        text = subtitle,
                        color = Color.White.copy(alpha = 0.75f),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(onClick = onLock) {
                Icon(Icons.Rounded.Lock, contentDescription = "锁定屏幕", tint = Color.White)
            }
        }

        // 中间控制
        Row(
            modifier = Modifier.align(Alignment.Center),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            if (hasEpisodes) {
                IconButton(onClick = onPrev) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "上一集", tint = Color.White, modifier = Modifier.size(34.dp))
                }
            }
            IconButton(onClick = onPlayPause, modifier = Modifier.size(72.dp)) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "暂停" else "播放",
                    tint = Color.White,
                    modifier = Modifier.size(52.dp),
                )
            }
            if (hasEpisodes) {
                IconButton(onClick = onNext) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "下一集", tint = Color.White, modifier = Modifier.size(34.dp))
                }
            }
        }

        // 底栏
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 16.dp, vertical = 6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = formatDuration(position),
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                )
                Slider(
                    value = sliderValue.coerceIn(0f, duration.coerceAtLeast(1).toFloat()),
                    onValueChange = {
                        dragging = true
                        sliderValue = it
                        onSeek(it)
                    },
                    onValueChangeFinished = {
                        dragging = false
                        onSeekFinished(sliderValue)
                    },
                    valueRange = 0f..duration.coerceAtLeast(1).toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = Color.White.copy(alpha = 0.3f),
                    ),
                    modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                )
                Text(
                    text = formatDuration(duration),
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ControlChip(Icons.Rounded.Speed, "${speed}x") { onPanel(Panel.SPEED) }
                Spacer(Modifier.width(6.dp))
                ControlChip(Icons.Rounded.AspectRatio, ASPECT_NAMES[aspect.coerceIn(0, 2)]) { onPanel(Panel.ASPECT) }
                Spacer(Modifier.width(6.dp))
                ControlChip(Icons.Rounded.Subtitles, "音轨") { onPanel(Panel.TRACKS) }
                if (hasEpisodes) {
                    Spacer(Modifier.width(6.dp))
                    ControlChip(Icons.Rounded.ViewList, "选集") { onPanel(Panel.EPISODES) }
                }
            }
        }
    }
}

@Composable
private fun ControlChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color(0x66000000))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(18.dp))
        Text(
            text = label,
            color = Color.White,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(start = 5.dp),
        )
    }
}

@Composable
private fun EpisodesPanel(args: PlayerArgs, onPick: (Int) -> Unit) {
    Text("选集", color = Color.White, style = MaterialTheme.typography.titleLarge)
    LazyColumn(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        itemsIndexed(args.episodeNames) { index, name ->
            val selected = index == args.episodeIndex
            Text(
                text = name,
                color = if (selected) MaterialTheme.colorScheme.primary else Color.White,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (selected) Color(0x22FFB547) else Color.Transparent)
                    .clickable { onPick(index) }
                    .padding(horizontal = 12.dp, vertical = 12.dp),
            )
        }
    }
}

@Composable
private fun OptionsPanel(
    title: String,
    options: List<String>,
    selected: Int,
    onPick: (Int) -> Unit,
) {
    Text(title, color = Color.White, style = MaterialTheme.typography.titleLarge)
    LazyColumn(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        itemsIndexed(options) { index, name ->
            val isSelected = index == selected
            Text(
                text = name,
                color = if (isSelected) MaterialTheme.colorScheme.primary else Color.White,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isSelected) Color(0x22FFB547) else Color.Transparent)
                    .clickable { onPick(index) }
                    .padding(horizontal = 12.dp, vertical = 12.dp),
            )
        }
    }
}

@Composable
private fun TracksPanel(
    groups: List<Tracks.Group>,
    onPick: (Tracks.Group, Int) -> Unit,
    onDefault: (Int) -> Unit,
) {
    Text("音轨与字幕", color = Color.White, style = MaterialTheme.typography.titleLarge)
    if (groups.isEmpty()) {
        Text(
            text = "当前视频没有可选的音轨或字幕",
            color = Color.White.copy(alpha = 0.7f),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 14.dp),
        )
        return
    }
    LazyColumn(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        groups.forEach { group ->
            item(key = "h_${group.type}") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = when (group.type) {
                            C.TRACK_TYPE_AUDIO -> "音轨"
                            C.TRACK_TYPE_TEXT -> "字幕"
                            else -> "画面"
                        },
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = "默认",
                        color = Color.White.copy(alpha = 0.7f),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { onDefault(group.type) }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
            itemsIndexed(List(group.length) { it }) { index, _ ->
                val format = group.getTrackFormat(index)
                val selected = group.isTrackSelected(index)
                val label = buildString {
                    append(format.language?.uppercase()?.takeIf { it.isNotBlank() } ?: "轨道 ${index + 1}")
                    format.label?.takeIf { it.isNotBlank() }?.let { append(" · ").append(it) }
                }
                Text(
                    text = label,
                    color = if (selected) MaterialTheme.colorScheme.primary else Color.White,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) Color(0x22FFB547) else Color.Transparent)
                        .clickable(enabled = group.isTrackSupported(index)) { onPick(group, index) }
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                )
            }
        }
    }
}
