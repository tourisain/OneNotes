package com.tourisain.onenotes.ui.paint

import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.tourisain.onenotes.ui.components.OneNotesAlertDialog as AlertDialog
import com.tourisain.onenotes.ui.i18n.LocalStrings
import java.io.File
import kotlinx.coroutines.delay

/**
 * 视频浮窗：叠在画布上的一小块播放器。
 *
 * 视频**不是画布里画出来的东西** —— 它是一块真的播放器（TextureView），
 * 所以位置与大小由外面摆好（画布页按 [com.tourisain.onenotes.domain.model.PaintVideo] 算），
 * 这里只管画和收手势：
 * - 标题那块是**拖动把手**（拖的时候先动 [dragDelta]，松手才写回画作）；
 * - 画面右下角是**缩放把手**（只改宽度，高度按比例跟着）；
 * - 标题右边三个按钮：纸面/悬浮切换、固定、关闭。
 */
@Composable
internal fun PaintVideoPanel(
    file: File,
    /** 视频画面在屏幕上的宽度（像素）。 */
    boxWidth: Float,
    /** 视频画面的原始高度（像素）；缩放时按它算比例。 */
    boxHeight: Float,
    /** 悬浮在屏幕上（不随画布缩放平移）。 */
    floating: Boolean,
    /** 固定：锁住位置和大小，不能再拖。 */
    locked: Boolean,
    /** 拖动中的临时位移（屏幕像素）；拖的时候先动这个，松手才写回画作。 */
    dragDelta: Offset,
    onDrag: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    /** 缩放中的临时宽度（屏幕像素）；null = 没在缩放。 */
    resizeWidth: Float?,
    onResize: (Float) -> Unit,
    onResizeEnd: () -> Unit,
    onToggleLock: () -> Unit,
    onToggleFloating: () -> Unit,
    onClose: () -> Unit,
    onError: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    val playerState = remember { VideoPlayerState() }
    // 手势的回调会随着摆放变化 —— 用 rememberUpdatedState 保证拖的时候拿到的是最新的。
    val onDragLatest by rememberUpdatedState(onDrag)
    val onDragEndLatest by rememberUpdatedState(onDragEnd)
    val onResizeLatest by rememberUpdatedState(onResize)
    val onResizeEndLatest by rememberUpdatedState(onResizeEnd)
    val width = (resizeWidth ?: boxWidth).coerceAtLeast(1f)
    val ratio = if (boxWidth > 0f) boxHeight / boxWidth else 16f / 9f
    val height = (width * ratio).coerceAtLeast(1f)
    // 画面大小给的是**屏幕像素**，排版要用 dp —— 密度换算别搞错。
    val density = LocalDensity.current
    val widthDp = with(density) { width.toDp() }
    val heightDp = with(density) { height.toDp() }
    // 面板宽度跟着画面走（再加一点余量给内边距），但不能窄到按钮装不下。
    val panelWidth = maxOf(widthDp + 24.dp, 200.dp)

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        tonalElevation = 6.dp,
        shadowElevation = 6.dp,
        modifier = modifier.width(panelWidth),
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 拖动把手：按住标题这块拖。
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .pointerInput(locked) {
                            if (locked) return@pointerInput
                            detectDragGestures(
                                onDrag = { change, amount ->
                                    change.consume()
                                    onDragLatest(amount)
                                },
                                onDragEnd = { onDragEndLatest() },
                                onDragCancel = { onDragEndLatest() },
                            )
                        }
                        .semantics { contentDescription = strings.paintVideoMove },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Movie,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = file.name,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
                IconButton(onClick = onToggleFloating, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.PushPin,
                        contentDescription = if (floating) strings.paintVideoPaper else strings.paintVideoFloat,
                        tint = if (floating) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(16.dp),
                    )
                }
                IconButton(onClick = onToggleLock, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = if (locked) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                        contentDescription = if (locked) strings.unlock else strings.lock,
                        tint = if (locked) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(16.dp),
                    )
                }
                IconButton(onClick = onClose, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = strings.close,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .width(widthDp)
                    .height(heightDp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black),
            ) {
                PaintVideoPlayer(
                    file = file,
                    state = playerState,
                    modifier = Modifier.fillMaxSize(),
                    onError = onError,
                )
                if (!locked) {
                    // 缩放把手：右下角，只改宽度。
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(28.dp)
                            .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDrag = { change, amount ->
                                        change.consume()
                                        onResizeLatest(amount.x)
                                    },
                                    onDragEnd = { onResizeEndLatest() },
                                    onDragCancel = { onResizeEndLatest() },
                                )
                            }
                            .semantics { contentDescription = strings.paintVideoResize },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.OpenInFull,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
            PaintVideoControls(state = playerState, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** 播放器的状态：画面与控制条共用一份。 */
@Stable
internal class VideoPlayerState {
    var prepared by mutableStateOf(false)
    var playing by mutableStateOf(false)
    var position by mutableStateOf(0)
    var duration by mutableStateOf(0)

    /** 真正的播放器；由 [PaintVideoPlayer] 管。 */
    var player: MediaPlayer? = null

    /** 播放 / 暂停。 */
    fun toggle() {
        val mp = player ?: return
        if (!prepared) return
        val isPlaying = runCatching { mp.isPlaying }.getOrDefault(false)
        if (isPlaying) {
            runCatching { mp.pause() }
            playing = false
        } else {
            runCatching { mp.start() }
            playing = true
        }
    }

    /** 跳到某个位置（毫秒）。 */
    fun seekTo(milliseconds: Int) {
        position = milliseconds
        player?.let { mp -> runCatching { mp.seekTo(milliseconds) } }
    }
}

/**
 * 播放器：[TextureView] 出画面 + [MediaPlayer] 出声音。
 *
 * 用框架自带的 MediaPlayer，不引第三方播放器库 —— 那类库要拖一大串依赖，值不上。
 * 用 TextureView 而不是 SurfaceView：SurfaceView 单独一层，会盖在 Compose 内容上面，
 * 浮窗里会挡住画布。
 */
@Composable
internal fun PaintVideoPlayer(
    file: File,
    state: VideoPlayerState,
    modifier: Modifier = Modifier,
    onError: () -> Unit = {},
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val player = remember { mutableStateOf<MediaPlayer?>(null) }
    val surface = remember { mutableStateOf<Surface?>(null) }

    /** 把画面接到播放器上（换文件时接的是新播放器）。 */
    fun attachSurface(texture: SurfaceTexture) {
        val mp = player.value ?: return
        val next = Surface(texture)
        runCatching { mp.setSurface(next) }
        surface.value?.let { old -> runCatching { old.release() } }
        surface.value = next
    }

    val textureView = remember {
        TextureView(context).apply {
            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
                    attachSurface(texture)
                }

                override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = Unit

                override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
                    player.value?.let { mp -> runCatching { mp.setSurface(null) } }
                    surface.value?.let { old -> runCatching { old.release() } }
                    surface.value = null
                    return true
                }

                override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
            }
        }
    }

    // 准备播放：换文件就重开一个播放器。
    LaunchedEffect(file) {
        player.value?.let { mp -> runCatching { mp.release() } }
        player.value = null
        surface.value?.let { old -> runCatching { old.release() } }
        surface.value = null
        state.prepared = false
        state.playing = false
        state.position = 0
        state.duration = 0

        val mp = runCatching { MediaPlayer() }.getOrNull()
        if (mp == null) {
            onError()
            return@LaunchedEffect
        }
        player.value = mp
        state.player = mp
        mp.setOnPreparedListener {
            state.duration = it.duration
            state.prepared = true
            it.start()
            state.playing = true
        }
        mp.setOnCompletionListener { state.playing = false }
        mp.setOnErrorListener { _, _, _ ->
            onError()
            true
        }
        // 画面已经就绪就直接接上；还没就绪的话等 onSurfaceTextureAvailable。
        textureView.surfaceTexture?.let { attachSurface(it) }
        val opened = runCatching {
            mp.setDataSource(file.absolutePath)
            mp.prepareAsync()
        }.isSuccess
        if (!opened) onError()
    }

    // 离开页面 / 退到后台：把播放器放掉，别让声音在后台继续响。
    DisposableEffect(Unit) {
        onDispose {
            player.value?.let { mp -> runCatching { mp.release() } }
            player.value = null
            state.player = null
            surface.value?.let { old -> runCatching { old.release() } }
            surface.value = null
        }
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                player.value?.let { mp -> runCatching { if (mp.isPlaying) mp.pause() } }
                state.playing = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // 进度：每 250ms 读一次当前播放位置。
    LaunchedEffect(file, state.playing) {
        while (state.playing) {
            delay(250)
            val mp = player.value ?: continue
            state.position = runCatching { mp.currentPosition }.getOrDefault(state.position)
        }
    }

    AndroidView(factory = { textureView }, modifier = modifier)
}

/** 播放控制条：播放/暂停 + 进度 + 时间。 */
@Composable
private fun PaintVideoControls(state: VideoPlayerState, modifier: Modifier = Modifier) {
    val strings = LocalStrings.current
    var dragging by remember { mutableStateOf<Float?>(null) }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = { state.toggle() },
            enabled = state.prepared,
            modifier = Modifier.size(28.dp),
        ) {
            Icon(
                imageVector = if (state.playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                contentDescription = if (state.playing) strings.pause else strings.play,
                modifier = Modifier.size(18.dp),
            )
        }
        Slider(
            value = (dragging ?: state.position.toFloat())
                .coerceIn(0f, maxOf(1, state.duration).toFloat()),
            onValueChange = { dragging = it },
            onValueChangeFinished = {
                val target = dragging
                dragging = null
                if (target != null) state.seekTo(target.toInt())
            },
            valueRange = 0f..maxOf(1, state.duration).toFloat(),
            modifier = Modifier.weight(1f),
        )
        Text(
            text = formatVideoTime(state.position),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * 视频菜单：这一幅画里已有的视频 + 「导入视频」。
 */
@Composable
internal fun PaintVideoDialog(
    videos: List<File>,
    onPick: (File) -> Unit,
    onImport: () -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.paintVideo) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                TextButton(onClick = onImport) {
                    Text(strings.paintVideoImport)
                }
                videos.forEach { file ->
                    TextButton(onClick = { onPick(file) }) {
                        Text(
                            text = file.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.close)
            }
        },
    )
}
