package com.tourisain.onenotes.ui.i18n

import com.tourisain.onenotes.data.settings.AppLanguage
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StringsCompletenessTest {
    @Test
    fun everySupportedLanguageContainsAllEnglishKeys() {
        val englishKeys = resolveStringsForLanguage(AppLanguage.English, "en").values.keys
        val supportedLanguages = listOf(
            AppLanguage.Chinese,
            AppLanguage.French,
            AppLanguage.German,
            AppLanguage.Spanish,
            AppLanguage.Hindi,
            AppLanguage.Arabic,
            AppLanguage.Portuguese,
            AppLanguage.Japanese,
        )

        val failures = supportedLanguages.mapNotNull { language ->
            val strings = resolveStringsForLanguage(language, "en")
            val missingKeys = englishKeys.filter { key -> key !in strings.values.keys }
            val orphanKeys = strings.values.keys.filter { key -> key !in englishKeys }
            val blankKeys = strings.values
                .filterKeys { key -> key in englishKeys }
                .filterValues { value -> value.isBlank() }
                .keys

            when {
                missingKeys.isNotEmpty() -> "$language is missing keys: ${missingKeys.joinToString()}"
                orphanKeys.isNotEmpty() -> "$language has keys absent from English: ${orphanKeys.joinToString()}"
                blankKeys.isNotEmpty() -> "$language has blank strings: ${blankKeys.joinToString()}"
                else -> null
            }
        }

        assertTrue(failures.joinToString(separator = "\n"), failures.isEmpty())
    }

    @Test
    fun everySupportedLanguageResolvesEveryKeyToNonBlankText() {
        val english = resolveStringsForLanguage(AppLanguage.English, "en")
        val englishKeys = english.values.keys
        val supportedLanguages = listOf(
            AppLanguage.Chinese,
            AppLanguage.French,
            AppLanguage.German,
            AppLanguage.Spanish,
            AppLanguage.Hindi,
            AppLanguage.Arabic,
            AppLanguage.Portuguese,
            AppLanguage.Japanese,
        )

        val failures = supportedLanguages.flatMap { language ->
            val strings = resolveStringsForLanguage(language, "en")
            englishKeys.filter { key -> strings.lookup(key).isBlank() }
                .map { key -> "$language cannot resolve '$key'" }
        }

        assertTrue(failures.joinToString(separator = "\n"), failures.isEmpty())
    }

    @Test
    fun everyLanguageNowProvidesItsOwnTranslationForLinkToNote() {
        val english = resolveStringsForLanguage(AppLanguage.English, "en")
        val german = resolveStringsForLanguage(AppLanguage.German, "en")

        // Previously German had no translation for this key and silently fell back to English.
        // All 9 locales now carry a translation, so each language must resolve its own text.
        assertEquals("Link to note", english.lookup("linkToNote"))
        assertEquals("Mit Notiz verknüpfen", german.lookup("linkToNote"))
    }

    @Test
    fun overrideInSelectedLanguageWinsOverEnglishFallback() {
        val german = resolveStringsForLanguage(AppLanguage.German, "en")

        assertEquals("Abbrechen", german.lookup("cancel"))
    }

    // values 是「英文基底 + 覆盖」的结果，缺 key 时静默回落英文，所以上一条用例的
    // 「缺失 key」检查结构性恒真；这里直接读源码逐块比对 put 出来的 key 集合。
    @Test
    fun everyLanguageBlockDeclaresExactlyTheSameKeys() {
        val source = File("src/main/java/com/tourisain/onenotes/ui/i18n/Strings.kt").readText()
        val blockStarts = Regex("""^private val (\w+)Strings""", RegexOption.MULTILINE)
            .findAll(source)
            .map { it.groupValues[1] to it.range.first }
            .toList()

        // 解析失败（正则失效、块名改写）必须报错，不能让空集合恒真通过。
        assertEquals(
            AppLanguage.values().count { it != AppLanguage.System },
            blockStarts.size,
        )

        val keyPattern = Regex("""put\("([^"]+)"""")
        val blocks = blockStarts.mapIndexed { index, (name, start) ->
            val end = blockStarts.getOrNull(index + 1)?.second ?: source.length
            val keys = keyPattern.findAll(source.substring(start, end))
                .map { it.groupValues[1] }
                .toList()
            name to keys
        }

        val reference = blocks.first().second.toSet()
        val failures = blocks.mapNotNull { (name, keys) ->
            val keySet = keys.toSet()
            val missing = reference - keySet
            val extra = keySet - reference
            // 同一块里 put 两次同一个 key：后写的会覆盖先写的（2026-11-05 的 I-1 就是这么
            // 让 7 种语言显示英文的），所以集合相等还不够，同一块内也不能有重复 key。
            val duplicated = keys.groupingBy { it }.eachCount().filterValues { count -> count > 1 }.keys
            if (missing.isEmpty() && extra.isEmpty() && duplicated.isEmpty()) {
                null
            } else {
                "$name: missing=${missing.joinToString()}, " +
                    "extra=${extra.joinToString()}, duplicated=${duplicated.joinToString()}"
            }
        }

        assertTrue(failures.joinToString(separator = "\n"), failures.isEmpty())
    }
}
