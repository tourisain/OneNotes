package com.tourisain.onenotes.ui.paint

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

/**
 * 「导入照片」的取图动作：返回一个 lambda，点它就去选一张照片。
 *
 * 只把选中的 Uri 交出去 —— 照片接下来是当素描图还是当原图，由调用方决定。
 */
@Composable
fun rememberPaintPhotoUriPicker(onPicked: (Uri) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) onPicked(uri)
    }
    return remember { { launcher.launch("image/*") } }
}
