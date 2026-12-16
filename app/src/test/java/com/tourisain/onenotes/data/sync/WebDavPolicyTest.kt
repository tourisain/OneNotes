package com.tourisain.onenotes.data.sync

import com.tourisain.onenotes.data.settings.AppLanguage
import com.tourisain.onenotes.ui.i18n.resolveStringsForLanguage
import com.tourisain.onenotes.ui.settings.webDavFailureMessage
import com.tourisain.onenotes.ui.settings.webDavProbeMessage
import com.tourisain.onenotes.ui.settings.webDavProviderLabel
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WebDavPolicyTest {
    // ---------- 服务商预设 ----------

    @Test
    fun nutstoreSuggestionIsTheFixedDavAddress() {
        assertEquals(
            "https://dav.jianguoyun.com/dav/",
            suggestedUrl(WebDavProvider.Nutstore, "", ""),
        )
    }

    @Test
    fun customProviderSuggestsNothing() {
        assertEquals("", suggestedUrl(WebDavProvider.Custom, "cloud.example.com", "alice"))
    }

    @Test
    fun nextcloudSuggestionBuildsTheFilesPath() {
        assertEquals(
            "https://cloud.example.com/remote.php/dav/files/alice/",
            suggestedUrl(WebDavProvider.Nextcloud, "cloud.example.com", "alice"),
        )
    }

    @Test
    fun nextcloudWithoutHostYieldsNoAddress() {
        // 域名空着就不能拼 —— 宁可不预填，也不要给用户一个错的地址。
        assertEquals("", nextcloudUrl("", "alice"))
        assertEquals("", nextcloudUrl("   ", "alice"))
    }

    @Test
    fun nextcloudWithoutUserStopsAtTheFilesFolder() {
        assertEquals(
            "https://cloud.example.com/remote.php/dav/files/",
            nextcloudUrl("cloud.example.com", ""),
        )
    }

    @Test
    fun nextcloudKeepsAnExplicitSchemeAndDropsTrailingSlash() {
        assertEquals(
            "https://cloud.example.com/remote.php/dav/files/alice/",
            nextcloudUrl("https://cloud.example.com/", "alice"),
        )
    }

    @Test
    fun nextcloudEscapesSpacesInTheUserName() {
        // 用户名要进 URL 路径段；不转义就会拼出坏地址。
        assertEquals(
            "https://cloud.example.com/remote.php/dav/files/a%20b/",
            nextcloudUrl("cloud.example.com", "a b"),
        )
    }

    @Test
    fun providerIsRecoveredFromTheSavedAddress() {
        assertEquals(
            WebDavProvider.Nutstore,
            providerForUrl("https://dav.jianguoyun.com/dav/"),
        )
        assertEquals(
            WebDavProvider.Nextcloud,
            providerForUrl("https://cloud.example.com/remote.php/dav/files/alice/"),
        )
        assertEquals(
            WebDavProvider.Custom,
            providerForUrl("https://example.com/dav/"),
        )
    }

    // ---------- 探测结果分类 ----------

    @Test
    fun probeTreatsAnyHttpErrorAsUnreachable() {
        // 异常 message 可能带地址（地址里可能带密码），所以只看「有没有异常」。
        assertEquals(
            WebDavProbeResult.Unreachable,
            classifyWebDavProbe(null, IOException("https://user:secret@example.com")),
        )
    }

    @Test
    fun probeTreatsMissingStatusAndErrorAsUnknown() {
        assertEquals(WebDavProbeResult.Unknown, classifyWebDavProbe(null, null))
    }

    @Test
    fun probeAcceptsMultiStatusAsTheNormalWebDavAnswer() {
        // PROPFIND 正常返回 207 Multi-Status，不是 200。
        assertEquals(WebDavProbeResult.Ok, classifyWebDavProbe(207, null))
        assertEquals(WebDavProbeResult.Ok, classifyWebDavProbe(200, null))
    }

    @Test
    fun probeMapsTheFourClientAndServerFailures() {
        assertEquals(WebDavProbeResult.Unauthorized, classifyWebDavProbe(401, null))
        assertEquals(WebDavProbeResult.Forbidden, classifyWebDavProbe(403, null))
        assertEquals(WebDavProbeResult.NotFound, classifyWebDavProbe(404, null))
        assertEquals(WebDavProbeResult.ServerError, classifyWebDavProbe(502, null))
    }

    @Test
    fun probeDoesNotAcceptUnclassifiedStatusCodes() {
        // 3xx 由 OkHttp 自己跟随，不会走到判定；其余状态码不许当成「成功」。
        assertEquals(WebDavProbeResult.Unknown, classifyWebDavProbe(302, null))
        assertEquals(WebDavProbeResult.Unknown, classifyWebDavProbe(418, null))
    }

    // ---------- 同步失败分类 ----------

    @Test
    fun syncFailureReusesTheProbeClassification() {
        assertEquals(WebDavSyncFailure.Unauthorized, webDavStatusFailure(401))
        assertEquals(WebDavSyncFailure.Forbidden, webDavStatusFailure(403))
        assertEquals(WebDavSyncFailure.NotFound, webDavStatusFailure(404))
        assertEquals(WebDavSyncFailure.ServerError, webDavStatusFailure(500))
    }

    @Test
    fun aSuccessfulStatusIsNotASyncFailure() {
        assertEquals(WebDavSyncFailure.Unknown, webDavStatusFailure(204))
    }

    @Test
    fun syncFailureKeepsTheTypedReasonWhenThereIsOne() {
        val typed = WebDavSyncException(WebDavSyncFailure.WeakPassword, "WebDAV URL must use HTTPS.")
        assertEquals(WebDavSyncFailure.WeakPassword, classifyWebDavFailure(typed))
    }

    @Test
    fun syncFailureMapsIoErrorsToUnreachableAndTheRestToUnknown() {
        assertEquals(
            WebDavSyncFailure.Unreachable,
            classifyWebDavFailure(IOException("boom")),
        )
        assertEquals(
            WebDavSyncFailure.Unknown,
            classifyWebDavFailure(RuntimeException("boom")),
        )
    }

    // ---------- 文案映射 ----------

    @Test
    fun everyProbeOutcomeHasItsOwnMessage() {
        val strings = resolveStringsForLanguage(AppLanguage.English, "en")

        val messages = WebDavProbeResult.entries.map { webDavProbeMessage(strings, it) }
        assertTrue(messages.none { it.isBlank() })
        assertEquals(messages.size, messages.toSet().size)
    }

    @Test
    fun everySyncFailureHasItsOwnMessage() {
        val strings = resolveStringsForLanguage(AppLanguage.English, "en")

        val messages = WebDavSyncFailure.entries.map { webDavFailureMessage(strings, it) }
        assertTrue(messages.none { it.isBlank() })
        assertEquals(messages.size, messages.toSet().size)
    }

    @Test
    fun insecureAndWeakPasswordReadDifferentlyFromTheNetworkFailures() {
        val strings = resolveStringsForLanguage(AppLanguage.English, "en")

        assertNotEquals(
            webDavFailureMessage(strings, WebDavSyncFailure.InsecureEndpoint),
            webDavFailureMessage(strings, WebDavSyncFailure.WeakPassword),
        )
        assertNotEquals(
            webDavFailureMessage(strings, WebDavSyncFailure.InsecureEndpoint),
            webDavFailureMessage(strings, WebDavSyncFailure.Unreachable),
        )
    }

    @Test
    fun everyProviderHasItsOwnLabel() {
        val strings = resolveStringsForLanguage(AppLanguage.English, "en")

        val labels = WebDavProvider.entries.map { webDavProviderLabel(strings, it) }
        assertTrue(labels.none { it.isBlank() })
        assertEquals(labels.size, labels.toSet().size)
    }
}
