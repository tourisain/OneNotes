package com.tourisain.onenotes.data.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckPolicyTest {
    @Test
    fun aJsonResponseIsAvailable() {
        assertEquals(
            UpdateCheckPolicy.Outcome.Available,
            UpdateCheckPolicy.classify(statusCode = 200, contentType = "application/json"),
        )
    }

    @Test
    fun jsonWithCharsetIsStillJson() {
        assertEquals(
            UpdateCheckPolicy.Outcome.Available,
            UpdateCheckPolicy.classify(statusCode = 200, contentType = "application/json; charset=utf-8"),
        )
    }

    @Test
    fun htmlInsteadOfJsonIsAServerContractProblem() {
        assertEquals(
            UpdateCheckPolicy.Outcome.NotFound,
            UpdateCheckPolicy.classify(statusCode = 404, contentType = "text/html"),
        )
        assertEquals(
            UpdateCheckPolicy.Outcome.ServerContractBroken,
            UpdateCheckPolicy.classify(statusCode = 200, contentType = "text/html"),
        )
    }

    @Test
    fun noResponseAtAllIsANetworkProblem() {
        assertEquals(
            UpdateCheckPolicy.Outcome.NetworkUnreachable,
            UpdateCheckPolicy.classify(statusCode = 0, contentType = ""),
        )
        assertEquals(
            UpdateCheckPolicy.Outcome.NetworkUnreachable,
            UpdateCheckPolicy.classify(statusCode = 500, contentType = "text/html"),
        )
    }

    @Test
    fun jsonDetectionIgnoresParametersAndCase() {
        assertTrue(UpdateCheckPolicy.isJson("application/json"))
        assertTrue(UpdateCheckPolicy.isJson("APPLICATION/JSON"))
        assertTrue(UpdateCheckPolicy.isJson("application/json;charset=utf-8"))
        assertFalse(UpdateCheckPolicy.isJson("text/html"))
        assertFalse(UpdateCheckPolicy.isJson(""))
    }

    // ---- 官网发布清单解析 ----

    /** 官网 /releases.json 里 OneNotes 的真实条目形状（含 Play 条目和 APK 条目）。 */
    private val realManifest = """
        {
          "generatedAt": "2026-11-07T09:04:14.1209669+08:00",
          "site": "https://tourisain.cn",
          "products": [
            {
              "id": "oneNotes",
              "name": "OneNotes",
              "version": "Google Play",
              "source": "Google Play",
              "downloadUrl": "https://play.google.com/store/apps/details?id=com.tourisain.onenotes",
              "fileName": "",
              "sha256": ""
            },
            {
              "id": "oneNotesApk",
              "name": "OneNotes APK",
              "version": "1.0.337",
              "source": "Tourisain CDN",
              "downloadUrl": "https://tourisain.cn/downloads/OneNotes-1.0.337-337-release.apk",
              "fileSize": 14690392,
              "sha256": "ef77fe167373178e8db52e1c7b4e5d26d7bfd4fb34452db52447b6bd8244cd4d"
            },
            {
              "id": "weijian",
              "name": "微简",
              "version": "2.0.578",
              "downloadUrl": "https://tourisain.cn/downloads/weijian-2.0.578-release.apk"
            }
          ]
        }
    """.trimIndent()

    @Test
    fun theApkEntryIsPickedNotThePlayEntry() {
        val info = UpdateCheckPolicy.parseReleaseManifest(realManifest)

        assertEquals(337, info?.versionCode)
        assertEquals("1.0.337", info?.versionName)
        assertEquals(
            "https://tourisain.cn/downloads/OneNotes-1.0.337-337-release.apk",
            info?.downloadUrl,
        )
        assertEquals(
            "ef77fe167373178e8db52e1c7b4e5d26d7bfd4fb34452db52447b6bd8244cd4d",
            info?.sha256,
        )
    }

    @Test
    fun thePlayEntryIsNeverUsedBecauseItsVersionIsNotAVersionNumber() {
        // 清单里 oneNotes 条目的 version 是 "Google Play"，不是版本号 —— 选它就永远比不出新旧。
        assertNull(UpdateCheckPolicy.versionCodeOf("Google Play"))
    }

    @Test
    fun aRenamedApkEntryStillWorks() {
        // 官网以后把 oneNotesApk 改名，客户端不能就此失效。
        val renamed = """
            {"products":[
              {"id":"oneNotes","version":"Google Play","downloadUrl":"https://play.google.com/..."},
              {"id":"oneNotesDirect","version":"1.0.340","downloadUrl":"https://tourisain.cn/downloads/x.apk"}
            ]}
        """.trimIndent()

        val info = UpdateCheckPolicy.parseReleaseManifest(renamed)

        assertEquals(340, info?.versionCode)
        assertEquals("https://tourisain.cn/downloads/x.apk", info?.downloadUrl)
    }

    @Test
    fun aManifestWithoutTheApkEntryYieldsNothing() {
        val onlyPlay = """{"products":[{"id":"oneNotes","version":"Google Play","downloadUrl":"x"}]}"""
        assertNull(UpdateCheckPolicy.parseReleaseManifest(onlyPlay))
    }

    @Test
    fun brokenManifestsYieldNothingInsteadOfThrowing() {
        assertNull(UpdateCheckPolicy.parseReleaseManifest("not json at all"))
        assertNull(UpdateCheckPolicy.parseReleaseManifest("{}"))
        assertNull(UpdateCheckPolicy.parseReleaseManifest("""{"products":"not an array"}"""))
        assertNull(UpdateCheckPolicy.parseReleaseManifest("""{"products":[{"id":"other","version":"1.2.3"}]}"""))
    }

    @Test
    fun versionCodeComesFromTheLastNumericSegment() {
        assertEquals(337, UpdateCheckPolicy.versionCodeOf("1.0.337"))
        assertEquals(100, UpdateCheckPolicy.versionCodeOf("2.1.100"))
        assertNull(UpdateCheckPolicy.versionCodeOf("1.0.337-beta"))
        assertNull(UpdateCheckPolicy.versionCodeOf(""))
    }
}
