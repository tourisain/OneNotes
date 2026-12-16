package com.tourisain.onenotes.ui.assets

import com.tourisain.onenotes.domain.model.PaintPaperType
import com.tourisain.onenotes.ui.paint.PaintPaperPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MaterialCatalogTest {

    @Test
    fun catalogHasTheExpectedNumberOfItemsPerCategory() {
        assertEquals(25, MaterialCatalog.paperTemplates.size)
        assertEquals(16, MaterialCatalog.colorPalettes.size)
        assertEquals(16, MaterialCatalog.handwritingFonts.size)
    }

    @Test
    fun catalogIdsAreUnique() {
        assertEquals(
            MaterialCatalog.paperTemplates.size,
            MaterialCatalog.paperTemplates.map { it.id }.toSet().size,
        )
        assertEquals(
            MaterialCatalog.colorPalettes.size,
            MaterialCatalog.colorPalettes.map { it.id }.toSet().size,
        )
        assertEquals(
            MaterialCatalog.handwritingFonts.size,
            MaterialCatalog.handwritingFonts.map { it.id }.toSet().size,
        )
    }

    @Test
    fun unknownIdsFallBackToDefaultItems() {
        assertEquals(MaterialCatalog.DEFAULT_TEMPLATE_ID, MaterialCatalog.templateOf("__nope__").id)
        assertEquals(MaterialCatalog.DEFAULT_PALETTE_ID, MaterialCatalog.paletteOf("__nope__").id)
        assertEquals(MaterialCatalog.DEFAULT_FONT_ID, MaterialCatalog.fontOf("__nope__").id)

        // 空 id 一样回退，不能抛异常。
        assertEquals(MaterialCatalog.DEFAULT_TEMPLATE_ID, MaterialCatalog.templateOf("").id)
        assertEquals(MaterialCatalog.DEFAULT_PALETTE_ID, MaterialCatalog.paletteOf("").id)
        assertEquals(MaterialCatalog.DEFAULT_FONT_ID, MaterialCatalog.fontOf("").id)
    }

    @Test
    fun templateMapsToPaperTypeAndBackgroundColor() {
        val blank = MaterialCatalog.templateOf("blank_white")
        assertEquals(PaintPaperType.Blank, blank.paperType)
        assertEquals(PaintPaperPolicy.PAPER_WHITE, blank.backgroundColor)

        val ruled = MaterialCatalog.templateOf("ruled_cream")
        assertEquals(PaintPaperType.Ruled, ruled.paperType)
        assertEquals(0xFFF6EEDC.toInt(), ruled.backgroundColor)

        val grid = MaterialCatalog.templateOf("grid_grey")
        assertEquals(PaintPaperType.Grid, grid.paperType)
        assertEquals(0xFFECEEEF.toInt(), grid.backgroundColor)

        val dots = MaterialCatalog.templateOf("dots_sky")
        assertEquals(PaintPaperType.Dots, dots.paperType)
        assertEquals(0xFFE3EDF7.toInt(), dots.backgroundColor)

        // 康奈尔纸型也在目录里（上一期才有这个纸型）。
        assertEquals(PaintPaperType.Cornell, MaterialCatalog.templateOf("cornell_white").paperType)

        // 纯函数入口与查表结果一致。
        assertEquals(PaintPaperType.Ruled, MaterialCatalog.templatePaperType("ruled_green"))
        assertEquals(0xFFE4EFE2.toInt(), MaterialCatalog.templateBackgroundColor("ruled_green"))
        // 未知 id 也要给得出值。
        assertEquals(PaintPaperType.Blank, MaterialCatalog.templatePaperType("__nope__"))
    }

    /**
     * 纸型 × 底色各一套，同一对只能有一个模板 —— 反查才靠得住。
     */
    @Test
    fun everyPaperTypeAndColorCombinationExistsExactlyOnce() {
        val pairs = MaterialCatalog.paperTemplates.map { it.paperType to it.backgroundColor }
        assertEquals(pairs.size, pairs.toSet().size)

        for (type in PaintPaperType.entries) {
            val colors = MaterialCatalog.paperTemplates
                .filter { it.paperType == type }
                .map { it.backgroundColor }
            assertEquals("$type 应该有 5 种底色", 5, colors.size)
        }
        // 反查：纸型 + 底色 → 模板 id。
        val template = MaterialCatalog.templateOf("cornell_sky")
        assertEquals(
            "cornell_sky",
            MaterialCatalog.templateIdOf(template.paperType, template.backgroundColor),
        )
    }

    @Test
    fun paletteColorsAreReasonableAndDistinct() {
        MaterialCatalog.colorPalettes.forEach { palette ->
            assertTrue(
                "${palette.id} 颜色数量应该在 4~6 之间，实际 ${palette.colors.size}",
                palette.colors.size in 4..6,
            )
            assertEquals(
                "${palette.id} 里有重复颜色",
                palette.colors.size,
                palette.colors.toSet().size,
            )
            palette.colors.forEach { color ->
                assertEquals("${palette.id} 里有非不透明色", 0xFF, (color ushr 24) and 0xFF)
            }
        }
        // 纯函数入口与查表结果一致。
        assertEquals(
            MaterialCatalog.colorPalettes.first().colors,
            MaterialCatalog.paletteColors(MaterialCatalog.colorPalettes.first().id),
        )
        assertEquals(4, MaterialCatalog.paletteColors(MaterialCatalog.DEFAULT_PALETTE_ID).size)
    }

    @Test
    fun fontAssetPathsPointAtBundledTtfFiles() {
        MaterialCatalog.handwritingFonts.forEach { font ->
            assertTrue("${font.id} 路径不对：${font.assetPath}", font.assetPath.startsWith("fonts/"))
            assertTrue("${font.id} 不是 ttf：${font.assetPath}", font.assetPath.endsWith(".ttf"))
            assertEquals(
                "${font.id} 与文件名对不上",
                font.id,
                font.assetPath.removePrefix("fonts/").removeSuffix(".ttf"),
            )
        }
        // 纯函数入口与查表结果一致。
        assertEquals(
            "fonts/${MaterialCatalog.DEFAULT_FONT_ID}.ttf",
            MaterialCatalog.fontAssetPath(MaterialCatalog.DEFAULT_FONT_ID),
        )
    }

    @Test
    fun everyItemCarriesStringsKeys() {
        MaterialCatalog.colorPalettes.forEach { palette ->
            assertTrue(palette.nameKey.isNotBlank())
            assertTrue(palette.descriptionKey.isNotBlank())
        }
        MaterialCatalog.handwritingFonts.forEach { font ->
            assertTrue(font.nameKey.isNotBlank())
            assertTrue(font.descriptionKey.isNotBlank())
        }
    }
}
