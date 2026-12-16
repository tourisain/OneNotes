package com.tourisain.onenotes.domain.model

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaintVideoStoreTest {
    private fun tempDir(): File = Files.createTempDirectory("paint-video").toFile()

    @Test
    fun safeNameDropsPathSeparatorsAndWeirdCharacters() {
        assertEquals("etc_passwd", PaintVideoStore.safeName("../../etc/passwd.mp4"))
        assertEquals("video", PaintVideoStore.safeName("???"))
    }

    @Test
    fun safeNameKeepsTheNameShort() {
        assertEquals(48, PaintVideoStore.safeName("a".repeat(80)).length)
    }

    @Test
    fun safeFileNameKeepsACleanExtension() {
        assertEquals("My Clip.mp4", PaintVideoStore.safeFileName("My Clip.mp4"))
        assertEquals("clip.mp4", PaintVideoStore.safeFileName("clip.m p4"))
        assertEquals("clip", PaintVideoStore.safeFileName("clip"))
    }

    @Test
    fun uniqueFileNeverOverwritesAnExistingVideo() {
        val dir = tempDir()
        File(dir, "video.mp4").writeText("first")
        val second = PaintVideoStore.uniqueFile(dir, "video.mp4")
        assertEquals("video-1.mp4", second.name)
        second.writeText("second")
        assertEquals("video-2.mp4", PaintVideoStore.uniqueFile(dir, "video.mp4").name)
    }

    @Test
    fun listReturnsOnlyFilesSortedByName() {
        val files = tempDir()
        val dir = PaintVideoStore.paintingDir(files, "doc-1")
        dir.mkdirs()
        File(dir, "b.mp4").writeText("b")
        File(dir, "a.mp4").writeText("a")
        File(dir, "nested").mkdirs()
        val listed = PaintVideoStore.list(files, "doc-1")
        assertEquals(listOf("a.mp4", "b.mp4"), listed.map { it.name })
    }

    @Test
    fun deletingAPaintingTakesItsVideosWithIt() {
        val files = tempDir()
        val dir = PaintVideoStore.paintingDir(files, "doc-1")
        dir.mkdirs()
        File(dir, "a.mp4").writeText("a")
        PaintVideoStore.deleteForPainting(files, "doc-1")
        assertFalse(dir.exists())
        assertTrue(PaintVideoStore.list(files, "doc-1").isEmpty())
    }
}
