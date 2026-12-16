package com.tourisain.onenotes.ui.reference

import android.content.Context
import com.tourisain.onenotes.core.TimeProvider
import com.tourisain.onenotes.data.repository.PaintRepository
import com.tourisain.onenotes.data.settings.SettingsRepository
import com.tourisain.onenotes.domain.model.PaintImage
import com.tourisain.onenotes.domain.model.PaintImageStore
import com.tourisain.onenotes.domain.model.PaintLayer
import com.tourisain.onenotes.domain.model.PaintLayerKind
import com.tourisain.onenotes.domain.model.PaintText
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

/**
 * 把导入进来的东西变成一幅画（= 笔记）。
 *
 * 文字进文字层，图片进图片层 —— 排版规则只有一份。
 */
@Singleton
class ImportedPaintingFactory @Inject constructor(
    @ApplicationContext private val context: Context,
    private val paintRepository: PaintRepository,
    private val settingsRepository: SettingsRepository,
    private val timeProvider: TimeProvider,
) {
    /** 导入用的画布尺寸（像素）—— 决定字号与换行。 */
    private val canvasWidth = 1080f
    private val canvasHeight = 1440f

    /** 正文颜色：近黑的石墨色。 */
    private val textColor = 0xFF1D1B18L

    /**
     * 正文 → 新画作（文字层）。
     *
     * @return 新画作的 id；正文是空的话返回 null。
     */
    suspend fun createFromText(
        title: String,
        bodyText: String,
        notebookId: String = "",
    ): String? {
        // 字体用素材中心当前选的那个；没选就用默认手写体。
        val fontId = settingsRepository.preferences.first().currentFontId
            .takeIf { it.isNotBlank() }
            ?: DEFAULT_FONT_ID

        val blocks = buildReferenceTextBlocks(
            title = title,
            bodyText = bodyText,
            answerText = "",
            fontId = fontId,
            canvasWidth = canvasWidth,
            canvasHeight = canvasHeight,
            colorArgb = textColor,
        )
        if (blocks.isEmpty()) return null

        val document = paintRepository.createDocument(
            title = title,
            now = timeProvider.now(),
            notebookId = notebookId,
        )
        val layers = blocks.map { block ->
            PaintLayer(
                id = UUID.randomUUID().toString(),
                kind = PaintLayerKind.Text,
                text = PaintText(
                    content = block.text,
                    x = (block.relativeX - block.relativeWidth / 2f) * canvasWidth,
                    y = (block.relativeY + block.relativeHeight / 2f) * canvasHeight,
                    fontSize = block.fontSize,
                    color = block.colorArgb.toInt(),
                    fontId = block.fontId,
                ),
            )
        }
        paintRepository.saveDocument(document.copy(layers = layers))
        return document.id
    }

    /**
     * 图片 → 新画作（图片层）。
     *
     * 图从上往下排：PDF 逐页进来就是一篇从头到尾的文档。
     *
     * 图片**写成文件**（app 私有目录），画作里只记文件在哪 ——
     * 数据库那一列塞不下大 blob（Android 游标窗口 2 MB），塞进去整幅画就读不回来。
     *
     * @return 新画作的 id；没有图的话返回 null。
     */
    suspend fun createFromImages(
        title: String,
        images: List<ImportedImage>,
        notebookId: String = "",
    ): String? {
        if (images.isEmpty()) return null
        val document = paintRepository.createDocument(
            title = title,
            now = timeProvider.now(),
            notebookId = notebookId,
        )
        val dir = File(PaintImageStore.dir(context.filesDir), document.id).apply { mkdirs() }
        var y = 0f
        val layers = images.mapIndexed { index, image ->
            val name = "$index.jpg"
            // 写文件失败也不能崩：那一层画出来是空的，其余的照样能用。
            runCatching { File(dir, name).writeBytes(image.bytes) }
            val layer = PaintLayer(
                id = UUID.randomUUID().toString(),
                kind = PaintLayerKind.Image,
                image = PaintImage(
                    fileName = "${document.id}/$name",
                    x = 0f,
                    y = y,
                    width = image.width,
                    height = image.height,
                ),
            )
            y += image.height + PAGE_GAP
            layer
        }
        paintRepository.saveDocument(document.copy(layers = layers))
        return document.id
    }

    private companion object {
        /** 素材中心默认的手写字体。 */
        const val DEFAULT_FONT_ID = "PatrickHand-Regular"

        /** 两张图之间的空隙（画布像素）。 */
        const val PAGE_GAP = 24f
    }
}
