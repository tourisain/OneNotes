package com.tourisain.onenotes.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class SourceTextQualityTest {
    @Test
    fun userFacingHomeAndOnboardingSourceDoesNotContainMojibake() {
        val files = listOf(
            File("src/main/java/com/tourisain/onenotes/MainActivity.kt"),
            File("src/main/java/com/tourisain/onenotes/ui/paint/PaintWorkspaceScreen.kt"),
            File("src/main/java/com/tourisain/onenotes/ui/shell/AppDrawer.kt"),
        )
        val mojibakeMarkers = listOf("绗", "璇", "鎵", "鐢", "閫", "鏍", "涓", "鍚", "瀛", "宸")
        val failures = files.flatMap { file ->
            file.readLines().mapIndexedNotNull { index, line ->
                val matched = mojibakeMarkers.firstOrNull { marker -> marker in line }
                if (matched == null) {
                    null
                } else {
                    "${file.path}:${index + 1} contains mojibake marker $matched"
                }
            }
        }

        assertTrue(failures.joinToString(separator = "\n"), failures.isEmpty())
    }

    @Test
    fun homeScreenVisibleTextUsesLocalizedStrings() {
        val files = listOf(
            File("src/main/java/com/tourisain/onenotes/ui/paint/PaintWorkspaceScreen.kt"),
            File("src/main/java/com/tourisain/onenotes/ui/shell/AppDrawer.kt"),
        )
        val hardcodedTextPattern = Regex("""Text\(".*[\u4e00-\u9fff].*"\)""")
        val failures = files.flatMap { file ->
            file.readLines().mapIndexedNotNull { index, line ->
                if (hardcodedTextPattern.containsMatchIn(line)) {
                    "${file.path}:${index + 1} contains hardcoded visible Chinese text"
                } else {
                    null
                }
            }
        }

        assertTrue(failures.joinToString(separator = "\n"), failures.isEmpty())
    }

    // isReturnDefaultValues = true 是模块级全局开关（AGP 不支持按测试类限定）：
    // 误调 Android API 的用例会静默返回默认值而不是响亮失败。
    // 白名单之外的测试文件一律不许碰 android.*。
    @Test
    fun onlyWhitelistedTestsUseAndroidFrameworkClasses() {
        val whitelist = setOf(
            // 续传测试要用 ContextWrapper 把下载目录指到临时目录（只覆写 getCacheDir，
            // 不依赖任何 Android 行为），所以它必须能构造一个 Context。
            "AppSelfUpdaterResumeTest.kt",
            // 缓存判定测试同理：只覆写 getFilesDir，把「下载缓存」指到临时目录。
            "ReferenceDownloaderCacheTest.kt",
        )
        val testRoot = File("src/test/java")
        assertTrue("test source root not found: ${testRoot.absolutePath}", testRoot.isDirectory)
        val importPattern = Regex("""^\s*import\s+android\.""")
        val usagePattern = Regex("""android\.(graphics|text)\.""")
        val failures = testRoot.walkTopDown()
            .filter { file -> file.isFile && file.extension == "kt" }
            .filter { file ->
                file.readLines().any { line ->
                    importPattern.containsMatchIn(line) ||
                        (usagePattern.containsMatchIn(line) && !line.isSourceComment())
                }
            }
            .filterNot { file -> file.name in whitelist }
            .map { file -> "${file.path} uses Android framework classes but is not whitelisted" }
            .toList()

        assertTrue(failures.joinToString(separator = "\n"), failures.isEmpty())
    }

    private fun String.isSourceComment(): Boolean {
        val trimmed = trimStart()
        return trimmed.startsWith("//") || trimmed.startsWith("*") || trimmed.startsWith("/*")
    }
}
