package com.tourisain.onenotes.ui.paint

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PaintBrushGroupsTest {
    @Test
    fun everyGroupHasThreeBrushes() {
        assertEquals(6, PaintBrushGroups.groups.size)
        PaintBrushGroups.groups.forEach { group ->
            assertEquals(3, group.brushes.size)
        }
    }

    @Test
    fun groupsUseDifferentKindsOfBrushes() {
        // 组与组之间不能是同一批笔换个名字：每一组都要有自己那一类笔。
        val allBrushIds = PaintBrushGroups.groups.flatMap { group -> group.brushes.map { it.id } }
        PaintBrushGroups.groups.forEach { group ->
            group.brushes.forEach { brush ->
                assertTrue(allBrushIds.count { it == brush.id } == 1)
            }
        }
        // 新加的两组（墨线 / 水彩）用的是新笔种，不是旧笔换皮。
        val ink = PaintBrushGroups.groupOf("group_ink")!!
        val water = PaintBrushGroups.groupOf("group_watercolor")!!
        assertTrue(ink.brushes.none { brush -> water.brushes.any { it.id == brush.id } })
    }

    @Test
    fun groupAndBrushIdsAreUnique() {
        val groupIds = PaintBrushGroups.groups.map { it.id }
        assertEquals(groupIds.size, groupIds.toSet().size)
        val brushIds = PaintBrushGroups.groups.flatMap { group -> group.brushes.map { it.id } }
        assertEquals(brushIds.size, brushIds.toSet().size)
    }

    @Test
    fun brushIdsAreNamespacedSoTheyNeverClashWithUserBrushes() {
        PaintBrushGroups.groups.forEach { group ->
            group.brushes.forEach { brush ->
                assertTrue(brush.id.startsWith("preset_"))
                assertTrue(brush.nameKey.isNotBlank())
            }
        }
    }

    @Test
    fun brushParametersStayInsideTheUsableRange() {
        PaintBrushGroups.groups.forEach { group ->
            group.brushes.forEach { brush ->
                assertTrue(brush.width > 0f)
                assertTrue(brush.stability in 0f..1f)
                assertTrue(brush.tipSharpness in 0f..1f)
                assertTrue(brush.pressureSensitivity in 0f..1f)
                assertTrue(brush.concentration in 0f..1f)
            }
        }
    }

    @Test
    fun unknownGroupIdResolvesToNothing() {
        assertNull(PaintBrushGroups.groupOf("nope"))
        assertNotNull(PaintBrushGroups.groupOf(PaintBrushGroups.groups.first().id))
    }

    @Test
    fun everyGroupAndBrushNameHasATranslationInEveryLanguage() {
        // 名字没词条 = 笔盒里出现一行空白 —— 直接查源码，别让那种事发生。
        val source = File("src/main/java/com/tourisain/onenotes/ui/i18n/Strings.kt").readText()
        val blocks = Regex("""^private val (\w+)Strings""", RegexOption.MULTILINE)
            .findAll(source)
            .map { it.range.first }
            .toList()
        assertEquals(9, blocks.size)
        val nameKeys = PaintBrushGroups.groups.flatMap { group ->
            listOf(group.nameKey) + group.brushes.map { it.nameKey }
        }
        nameKeys.forEach { nameKey ->
            blocks.forEach { start ->
                val end = blocks.firstOrNull { it > start } ?: source.length
                val key = "put(\"" + nameKey + "\""
                assertTrue(source.substring(start, end).contains(key))
            }
        }
    }

    @Test
    fun previewOutlineIsDrawableForEveryBrush() {
        // 预览画不出来 = 笔盒里的预览格是空白，所以这里盯住「轮廓非空」。
        PaintBrushGroups.groups.forEach { group ->
            group.brushes.forEach { brush ->
                val outline = PaintBrushGroups.previewOutline(brush)
                assertTrue(outline.isNotEmpty())
                assertTrue(outline.any { it.size >= 3 })
            }
        }
    }

    @Test
    fun previewOutlineStaysInsideThePreviewSpace() {
        // 轮廓跑出预览空间的话，缩放之后就会被裁掉（预览变空白）。
        PaintBrushGroups.groups.forEach { group ->
            group.brushes.forEach { brush ->
                PaintBrushGroups.previewOutline(brush).forEach { segment ->
                    segment.forEach { vertex ->
                        assertTrue(vertex.x >= -3f)
                        assertTrue(vertex.x <= PaintBrushGroups.PREVIEW_WIDTH + 3f)
                        assertTrue(vertex.y >= -3f)
                        assertTrue(vertex.y <= PaintBrushGroups.PREVIEW_HEIGHT + 3f)
                    }
                }
            }
        }
    }

    @Test
    fun mergingAGroupAddsItsThreeBrushesAndKeepsUserBrushes() {
        val group = PaintBrushGroups.groupOf("group_pen")!!
        val merged = PaintBrushGroups.mergeGroupInto(listOf(userBrush("graphite")), group)
        assertEquals(4, merged.size)
        assertTrue(merged.any { it.id == "graphite" })
        group.brushes.forEach { brush ->
            assertTrue(merged.any { it.id == brush.id })
        }
    }

    @Test
    fun mergingANewGroupReplacesTheBrushesOfTheOtherGroups() {
        val pen = PaintBrushGroups.groupOf("group_pen")!!
        val marker = PaintBrushGroups.groupOf("group_marker")!!
        val afterPen = PaintBrushGroups.mergeGroupInto(listOf(userBrush("graphite")), pen)
        val afterMarker = PaintBrushGroups.mergeGroupInto(afterPen, marker)
        // 列表里只剩新组的三支 + 用户自己那支（换组就重开画布也一样干净）。
        assertEquals(4, afterMarker.size)
        assertTrue(afterMarker.none { brush -> pen.brushes.any { it.id == brush.id } })
        marker.brushes.forEach { brush ->
            assertTrue(afterMarker.any { it.id == brush.id })
        }
    }

    @Test
    fun mergingKeepsTheValuesTheUserAlreadyTuned() {
        val group = PaintBrushGroups.groupOf("group_pen")!!
        val tuned = group.brushes.first().copy(width = 33f, color = 0xFF123456.toInt())
        val merged = PaintBrushGroups.mergeGroupInto(listOf(tuned, userBrush("graphite")), group)
        val kept = merged.first { it.id == tuned.id }
        assertEquals(33f, kept.width, 0.001f)
        assertEquals(0xFF123456.toInt(), kept.color)
    }

    /** 用户自己那支笔（不在任何笔组里）。 */
    private fun userBrush(id: String) = PaintBrush(
        id = id,
        nameKey = "colorGraphite",
        color = 0xFF1D1B18.toInt(),
        width = 8f,
        stability = 0.35f,
        tipSharpness = 1f,
        pressureSensitivity = 0.45f,
        concentration = 1f,
    )
}
