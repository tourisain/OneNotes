package com.tourisain.onenotes.ui.paint

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

/**
 * 「导入文件成笔记」的取文件动作：返回一个 lambda，点它就去选文件。
 *
 * 什么都让选（PDF / 图片 / 文本都算），选完按文件类型分派给导入器。
 * 真正的读文件在后台做（可能要先下识别模型），所以这里只管把 Uri 交出去。
 */
@Composable
fun rememberFilePicker(onPicked: (Uri) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) onPicked(uri)
    }
    return remember { { launcher.launch("*/*") } }
}
