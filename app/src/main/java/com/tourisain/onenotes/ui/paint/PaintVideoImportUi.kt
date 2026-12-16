package com.tourisain.onenotes.ui.paint

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.tourisain.onenotes.domain.model.PaintVideoStore
import java.io.File

/**
 * 「导入视频」的取片动作：返回一个 lambda，点它就去系统选片器挑一个视频。
 *
 * 只把选中的 Uri 交出去 —— 接下来怎么存，由调用方决定。
 */
@Composable
fun rememberPaintVideoUriPicker(onPicked: (Uri) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) onPicked(uri)
    }
    return remember { { launcher.launch("video/*") } }
}

/**
 * 把选中的视频复制进这一幅画的私有目录。
 *
 * 复制而不是引用：系统给的 Uri 随时可能失效（原文件被删、授权被回收），
 * 而且画和视频得绑在一起 —— 画删了视频也一起删。
 *
 * @return 复制后的文件；失败返回 null。
 */
fun importVideoIntoStore(context: Context, uri: Uri, paintingId: String): File? = runCatching {
    val dir = PaintVideoStore.paintingDir(context.filesDir, paintingId).apply { mkdirs() }
    val target = PaintVideoStore.uniqueFile(
        dir,
        PaintVideoStore.safeFileName(displayName(context, uri)),
    )
    val input = context.contentResolver.openInputStream(uri)
        ?: throw IllegalStateException("cannot open video uri")
    input.use { source ->
        target.outputStream().use { sink -> source.copyTo(sink) }
    }
    target
}.getOrNull()

/**
 * 视频本身的宽高（像素）；取不到返回 null。
 *
 * 用来算视频框该多大 —— 不然只能等播放器准备好才知道比例，位置会先跳一下。
 */
fun readVideoSize(file: File): Pair<Int, Int>? = runCatching {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(file.absolutePath)
        val width = retriever
            .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
            ?.toIntOrNull() ?: 0
        val height = retriever
            .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
            ?.toIntOrNull() ?: 0
        if (width > 0 && height > 0) width to height else null
    } finally {
        runCatching { retriever.release() }
    }
}.getOrNull()

/** 系统给的文件名（扩展名靠它）；拿不到就用 Uri 尾巴。 */
private fun displayName(context: Context, uri: Uri): String {
    val fromProvider = runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor ->
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
        }
    }.getOrNull()
    return fromProvider?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment ?: "video"
}
