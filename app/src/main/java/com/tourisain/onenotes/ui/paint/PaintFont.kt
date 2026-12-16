package com.tourisain.onenotes.ui.paint

import android.content.Context
import android.graphics.Typeface
import androidx.compose.ui.text.font.FontFamily
import java.util.concurrent.ConcurrentHashMap

/**
 * 从 assets 加载手写字体（内置在安装包里，离线可用）。
 *
 * 字体 id = assets 里的文件名去掉扩展名（如 `PatrickHand-Regular`）。
 *
 * 加载不到就**回退系统默认字体**，绝不能崩 —— 字体只是锦上添花，
 * 画布画不出字就太严重了。
 */
internal object PaintFont {
    /** assets 里的字体目录。 */
    private const val FONT_ASSET_DIR = "fonts"

    /** 已加载的 Typeface（按 id 缓存，别每次都读文件）。 */
    private val typefaces = ConcurrentHashMap<String, Typeface>()

    /** Compose 字体族缓存。 */
    private val families = ConcurrentHashMap<String, FontFamily>()

    /**
     * 取字体族，供 Compose 的 Text / TextStyle 用。
     *
     * 加载不到就返回 null —— 调用方决定用系统默认还是跳过。
     */
    fun fontFamily(context: Context, fontId: String): FontFamily? {
        if (fontId.isBlank()) return null
        return families.getOrPut(fontId) {
            typeface(context, fontId)?.let { FontFamily(it) } ?: FontFamily.Default
        }
    }

    /** 取 Typeface（导出 PNG 时用 android.graphics 画）。 */
    fun typeface(context: Context, fontId: String): Typeface? {
        if (fontId.isBlank()) return null
        return typefaces.getOrPut(fontId) {
            runCatching {
                Typeface.createFromAsset(context.assets, "$FONT_ASSET_DIR/$fontId.ttf")
            }.getOrNull() ?: Typeface.DEFAULT
        }
    }
}
