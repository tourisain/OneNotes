package com.tourisain.onenotes.data.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AppSelfUpdaterTest {
    @Test
    fun sha256MatchesTheKnownValueOfHello() {
        val file = File.createTempFile("sha256", ".txt")
        try {
            file.writeText("hello")
            // 已知值：echo -n "hello" | sha256sum
            assertEquals(
                "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824",
                AppSelfUpdater.sha256Of(file),
            )
        } finally {
            file.delete()
        }
    }

    @Test
    fun sha256OfAnEmptyFileIsTheKnownDigest() {
        val file = File.createTempFile("sha256empty", ".txt")
        try {
            assertEquals(
                "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
                AppSelfUpdater.sha256Of(file),
            )
        } finally {
            file.delete()
        }
    }

    @Test
    fun differentContentProducesDifferentDigests() {
        val a = File.createTempFile("sha256a", ".txt")
        val b = File.createTempFile("sha256b", ".txt")
        try {
            a.writeText("OneNotes 1.0.338")
            b.writeText("OneNotes 1.0.337")
            assertTrue(AppSelfUpdater.sha256Of(a) != AppSelfUpdater.sha256Of(b))
        } finally {
            a.delete()
            b.delete()
        }
    }
}
