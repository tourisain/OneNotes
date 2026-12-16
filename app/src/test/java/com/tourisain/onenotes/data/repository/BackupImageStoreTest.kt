package com.tourisain.onenotes.data.repository

import com.tourisain.onenotes.domain.model.PaintImage
import com.tourisain.onenotes.domain.model.PaintLayer
import com.tourisain.onenotes.domain.model.PaintLayerKind
import com.tourisain.onenotes.domain.model.PaintPaperType
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 备份里图片的挑选（纯 JVM，只用 java.io）。
 *
 * 第 32 期起备份**没有大小上限**了 —— 图片不再有「预算」，也不再进内存，
 * 而是直接从文件流进备份。所以这里盯的是「哪些图能带走、哪些带不走」。
 */
class BackupImageStoreTest {
    private val root = File(System.getProperty("java.io.tmpdir"), "onenotes-backup-images-${System.nanoTime()}")
    private val imagesDir = File(root, "paint-images")

    @After
    fun cleanUp() {
        root.deleteRecursively()
    }

    private fun contentJson(vararg fileNames: String): String = PaintDocumentCodec.encodeContent(
        layers = fileNames.map {
            PaintLayer(
                id = "layer-$it",
                kind = PaintLayerKind.Image,
                image = PaintImage(fileName = it, x = 0f, y = 0f, width = 10f, height = 10f),
            )
        },
        paperType = PaintPaperType.Blank,
        backgroundColor = 0,
    )

    @Test
    fun imagesThatExistArePickedForTheBackup() {
        File(imagesDir, "p1/0.jpg").apply {
            parentFile?.mkdirs()
            writeBytes(byteArrayOf(1, 2, 3, 4))
        }

        val selection = BackupImageStore.selectImages(imagesDir, contentJson("p1/0.jpg"))

        assertEquals(listOf("p1/0.jpg"), selection.files.map { it.first })
        assertTrue(selection.files.single().second.isFile)
        assertEquals(0, selection.missing)
    }

    @Test
    fun aPaintingWithoutImagesBacksUpNothing() {
        val selection = BackupImageStore.selectImages(imagesDir, contentJson())

        assertTrue(selection.files.isEmpty())
        assertEquals(0, selection.missing)
    }

    @Test
    fun aMissingPictureIsCountedAsLeftOut() {
        // 画里引用的图片文件没了 —— 备份里当然也没有它。
        // 但必须**算进漏掉的张数**：否则界面上写「0 张没放进去」，用户以为图都带上了。
        val selection = BackupImageStore.selectImages(imagesDir, contentJson("p1/0.jpg", "p1/1.jpg"))

        assertTrue(selection.files.isEmpty())
        assertEquals(2, selection.missing)
    }

    @Test
    fun theSamePictureIsOnlyPickedOnce() {
        File(imagesDir, "p1/0.jpg").apply {
            parentFile?.mkdirs()
            writeBytes(byteArrayOf(9))
        }

        val selection = BackupImageStore.selectImages(imagesDir, contentJson("p1/0.jpg", "p1/0.jpg"))

        assertEquals(1, selection.files.size)
        assertEquals(0, selection.missing)
    }

    @Test
    fun aPathOutsideTheImageDirectoryIsRefused() {
        // 备份文件是用户自己给的 —— 路径必须被挡住。
        assertNull(BackupImageStore.safeImageFile(imagesDir, "../../evil.jpg"))
        assertNull(BackupImageStore.safeImageFile(imagesDir, "p1/../../evil.jpg"))
        assertNull(BackupImageStore.safeImageFile(imagesDir, "/etc/passwd"))
        assertNull(BackupImageStore.safeImageFile(imagesDir, "..\\evil.jpg"))
        assertNull(BackupImageStore.safeImageFile(imagesDir, ""))
    }

    @Test
    fun aRelativePathInsideTheImageDirectoryIsAccepted() {
        val file = BackupImageStore.safeImageFile(imagesDir, "p1/0.jpg")

        assertTrue(file != null && file.path.endsWith("0.jpg"))
    }
}
