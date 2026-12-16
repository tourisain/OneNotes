package com.tourisain.onenotes.ui.assets

import android.content.Context
import android.graphics.Typeface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import java.util.concurrent.ConcurrentHashMap

/**
 * 从 assets 按字体 id 拿到能渲染的字体。
 *
 * 加载失败回退系统默认字体，绝不崩 —— 字体只是素材，缺一个不该让画作打不开。
 *
 * 与画作侧的字体加载工具（ui/paint/PaintFont.kt）各管各的：这里只服务素材中心，
 * 两边将来由上层合并。
 */
object AssetFonts {

    private val cache = ConcurrentHashMap<String, FontFamily>()

    /** 字体 id → 字体族；assets 里没有这个字体时回退系统字体。 */
    fun fontFamily(context: Context, fontId: String): FontFamily =
        cache.getOrPut(fontId) {
            val typeface = runCatching {
                Typeface.createFromAsset(context.assets, MaterialCatalog.fontAssetPath(fontId))
            }.getOrNull()
            if (typeface == null) FontFamily.Default else FontFamily(typeface)
        }
}

/** 记住字体 id 对应的字体族；id 变了才重新取。 */
@Composable
fun rememberAssetFontFamily(fontId: String): FontFamily {
    val context = LocalContext.current
    return remember(fontId, context) { AssetFonts.fontFamily(context, fontId) }
}
