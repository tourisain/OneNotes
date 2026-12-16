package com.tourisain.onenotes.ui.reference

import com.tourisain.onenotes.data.settings.AppLanguage
import com.tourisain.onenotes.ui.i18n.resolveStringsForLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ReferenceCatalogTest {
    @Test
    fun rawUrlEncodesTheChineseDirectories() {
        val url = ReferenceCatalog.rawUrl(
            level = ReferenceLevel.Cet4,
            session = "2025.06",
            folder = ReferenceFolder.Exam,
            fileName = "cet4_2025_06_1.pdf",
        )

        assertEquals(
            "https://raw.githubusercontent.com/0609x/CET46-Resources/main/" +
                "%E5%9B%9B%E7%BA%A7%E7%9C%9F%E9%A2%98/2025.06/%E7%9C%9F%E9%A2%98PDF/cet4_2025_06_1.pdf",
            url,
        )
    }

    @Test
    fun theAnswerFolderIsEncodedAsWell() {
        val url = ReferenceCatalog.rawUrl(
            level = ReferenceLevel.Cet6,
            session = "2025.12",
            folder = ReferenceFolder.Answer,
            fileName = "cet6_2025_12_1_ans.pdf",
        )

        assertTrue(
            url.contains("/%E5%85%AD%E7%BA%A7%E7%9C%9F%E9%A2%98/2025.12/%E7%AD%94%E6%A1%88%E8%A7%A3%E6%9E%90/"),
        )
        assertTrue(url.endsWith("/cet6_2025_12_1_ans.pdf"))
    }

    @Test
    fun asciiPathPartsAreLeftAlone() {
        assertEquals("2025.06", ReferenceCatalog.encodePathSegment("2025.06"))
        assertEquals("cet4_2025_06_1.pdf", ReferenceCatalog.encodePathSegment("cet4_2025_06_1.pdf"))
        assertEquals("%E7%9C%9F%E9%A2%98PDF", ReferenceCatalog.encodePathSegment("真题PDF"))
    }

    /**
     * 源仓库有 2013–2026 共 55 个考次，但只有带文字层的 `cet*` 文件能提取文字：
     * 四级 2020.07 起的 16 个考次 + 六级 2025.12 / 2026.06，共 50 份文件。
     */
    @Test
    fun theCatalogCoversEverySessionThatHasATextLayer() {
        assertEquals(50, ReferenceCatalog.items.size)
        // 去重：每个条目的 id 必须唯一。
        assertEquals(50, ReferenceCatalog.items.map { it.id }.distinct().size)
        assertEquals(
            listOf(
                "2020.07", "2020.09", "2020.12", "2021.06", "2021.12", "2022.06", "2022.09",
                "2022.12", "2023.03", "2023.06", "2023.12", "2024.06", "2024.12", "2025.06",
                "2025.12", "2026.06",
            ),
            ReferenceCatalog.items.filter { it.level == ReferenceLevel.Cet4 }.map { it.session }.distinct(),
        )
        assertEquals(
            listOf("2025.12", "2026.06"),
            ReferenceCatalog.items.filter { it.level == ReferenceLevel.Cet6 }.map { it.session }.distinct(),
        )
    }

    @Test
    fun everySessionButTheVeryFirstOneCoversAllThreeSets() {
        val setsBySession = ReferenceCatalog.items
            .filter { it.level == ReferenceLevel.Cet4 }
            .groupBy { it.session }
            .mapValues { (_, entries) ->
                entries.flatMap { entry -> (entry.setNo..entry.lastSetNo).toList() }.sorted()
            }

        // 2020.07 的仓库里只有第 1 套带文字层。
        assertEquals(listOf(1), setsBySession["2020.07"])
        // 其余考次三套齐全（合并套算两套）。
        for ((session, sets) in setsBySession) {
            if (session == "2020.07") continue
            assertEquals("session $session", listOf(1, 2, 3), sets)
        }
    }

    @Test
    fun everyEntryHasTextLayerFileNames() {
        for (item in ReferenceCatalog.items) {
            val answer = item.answerFileName
            assertTrue(item.setNo in 1..3)
            assertTrue(item.lastSetNo >= item.setNo)
            // 只有 cet* 命名的那批带文字层；中文名的扫描版不进目录。
            assertTrue(item.examFileName.all { it.code in 32..126 })
            assertTrue(item.examFileName.startsWith("${item.level.code}_"))
            assertTrue(item.examFileName.endsWith(".pdf"))
            assertTrue(answer == null || answer.endsWith("_ans.pdf"))
            assertEquals(ReferenceCatalog.REPO_URL, item.sourceUrl)
        }
    }

    @Test
    fun theSourcePathKeepsTheReadableChineseFolderNames() {
        val item = ReferenceCatalog.items.first()

        assertEquals(ReferenceLevel.Cet4, item.level)
        assertEquals("2020.07", item.session)
        assertEquals(1, item.setNo)
        assertEquals("四级真题/2020.07/真题PDF/cet4_2020_07_1.pdf", item.sourcePath)
    }

    @Test
    fun entriesWithoutAnAnswerHaveNoAnswerUrl() {
        val withoutAnswer = ReferenceCatalog.items.filter { it.answerFileName == null }

        // 四级 2020.09 第 3 套 + 四级 2026.06 三套：仓库里没有带文字层的答案。
        assertEquals(4, withoutAnswer.size)
        for (item in withoutAnswer) {
            // 缺答案文件时要能安全回退：答案地址没有，真题地址照旧。
            assertNull(ReferenceCatalog.answerUrl(item))
            assertTrue(ReferenceCatalog.examUrl(item).endsWith(".pdf"))
        }

        val withAnswer = ReferenceCatalog.items.first { it.answerFileName != null }
        assertTrue(
            ReferenceCatalog.answerUrl(withAnswer)!!.contains("/%E7%AD%94%E6%A1%88%E8%A7%A3%E6%9E%90/"),
        )
    }

    @Test
    fun mergedSetsCarryBothSetNumbers() {
        val merged = ReferenceCatalog.items.filter { it.lastSetNo != it.setNo }

        assertEquals(2, merged.size)
        val september = merged.first { it.session == "2022.09" }
        assertEquals(ReferenceLevel.Cet4, september.level)
        assertEquals(2, september.setNo)
        assertEquals(3, september.lastSetNo)
        assertEquals("cet4_2022_09_2-3.pdf", september.examFileName)
        assertEquals("cet4_2022_09_2-3_ans.pdf", september.answerFileName)
        // 合并套的 id 不能跟别的条目撞：文件名主干就是 id。
        assertEquals("cet4_2022_09_2-3", september.id)
        assertEquals(
            "https://raw.githubusercontent.com/0609x/CET46-Resources/main/" +
                "%E5%9B%9B%E7%BA%A7%E7%9C%9F%E9%A2%98/2022.09/%E7%9C%9F%E9%A2%98PDF/cet4_2022_09_2-3.pdf",
            ReferenceCatalog.examUrl(september),
        )
    }

    /** 下载候选：源站第一，然后是各个节点。 */
    @Test
    fun theCandidateUrlsStartWithTheSourceAndThenEveryNode() {
        val url = "https://raw.githubusercontent.com/owner/repo/main/a.md"

        val candidates = ReferenceCatalog.candidateUrls(url)

        assertEquals(url, candidates.first())
        assertEquals(
            1 + ReferenceCatalog.CDN_HOSTS.size + ReferenceCatalog.PROXY_PREFIXES.size,
            candidates.size,
        )
        // CDN 型：拼成 gh/owner/repo@branch/path。
        ReferenceCatalog.CDN_HOSTS.forEachIndexed { index, host ->
            assertEquals("$host/gh/owner/repo@main/a.md", candidates[1 + index])
        }
        // 代理型：前缀 + 源站地址。
        ReferenceCatalog.PROXY_PREFIXES.forEachIndexed { index, prefix ->
            assertEquals(
                prefix + url,
                candidates[1 + ReferenceCatalog.CDN_HOSTS.size + index],
            )
        }
        // 前缀必须以 / 结尾，否则拼出来的地址是坏的。
        for (prefix in ReferenceCatalog.PROXY_PREFIXES) {
            assertTrue(prefix.endsWith("/"))
            assertTrue(prefix.startsWith("https://"))
        }
    }

    /** CDN 路径：owner/repo/branch/path → owner/repo@branch/path。 */
    @Test
    fun theCdnPathUsesTheAtSignForTheBranch() {
        assertEquals(
            "owner/repo@main/a.md",
            ReferenceCatalog.cdnPath("https://raw.githubusercontent.com/owner/repo/main/a.md"),
        )
        // 中文目录名保持百分号编码（jsDelivr 认这种写法，实测取到的内容与源站一致）。
        assertEquals(
            "owner/repo@main/%E5%9B%9B%E7%BA%A7/a.pdf",
            ReferenceCatalog.cdnPath(
                "https://raw.githubusercontent.com/owner/repo/main/%E5%9B%9B%E7%BA%A7/a.pdf",
            ),
        )
        // 拼不出仓库结构时原样返回（那个节点直接失败即可）。
        assertEquals("owner", ReferenceCatalog.cdnPath("https://raw.githubusercontent.com/owner"))
    }

    @Test
    fun aMalformedRowIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            ReferenceCatalog.parseRows(listOf("四级真题|2020.07"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            ReferenceCatalog.parseRows(listOf("三级真题|2020.07|1|1|stem|cet3_2020_07_1.pdf|"))
        }
    }

    @Test
    fun theSetLabelShowsTheRangeForMergedSets() {
        val english = resolveStringsForLanguage(AppLanguage.English, "en")
        val chinese = resolveStringsForLanguage(AppLanguage.Chinese, "en")
        val merged = ReferenceCatalog.items.first { it.lastSetNo != it.setNo }
        val single = ReferenceCatalog.items.first { it.lastSetNo == it.setNo }

        assertEquals("Set 1", referenceSetLabel(english, single))
        assertEquals("Sets 2–3", referenceSetLabel(english, merged))
        assertEquals("第1套", referenceSetLabel(chinese, single))
        assertEquals("第2–3套", referenceSetLabel(chinese, merged))
    }
}
