package com.tourisain.onenotes.ui.assets

import com.tourisain.onenotes.domain.model.PaintPaperType
import com.tourisain.onenotes.ui.paint.PaintPaperPolicy

/**
 * 纸张模板：纸型 + 背景色。
 *
 * 名字不在这里写死 —— 页面用「纸型标签 · 底色标签」拼出来，
 * 两个标签都是现成的 9 语言词条（纸型与底色见画布那边的同名选项表），
 * 所以加模板不用再往 Strings 里加词条。
 */
data class PaperTemplate(
    val id: String,
    val paperType: PaintPaperType,
    val backgroundColor: Int,
)

/** 色卡：一组笔刷颜色，应用后成为笔刷的颜色集合。 */
data class ColorPalette(
    val id: String,
    val nameKey: String,
    val descriptionKey: String,
    val colors: List<Int>,
)

/** 手写字体：打包在 assets/fonts 里的 TTF。 */
data class HandwritingFont(
    val id: String,
    val nameKey: String,
    val descriptionKey: String,
    val assetPath: String,
)

/**
 * 素材目录：纸张模板 / 色卡 / 手写字体。
 *
 * 纯数据 + 纯函数：不碰 Compose，也不碰 Android 资源，所以能直接单测。
 * 查不到的 id 一律回退到默认项，不抛异常 —— 偏好里的旧 id 不该让页面打不开。
 */
object MaterialCatalog {

    /** 默认模板：素纸 + 纸白。 */
    const val DEFAULT_TEMPLATE_ID: String = "blank_white"

    /** 默认色卡：石墨。 */
    const val DEFAULT_PALETTE_ID: String = "graphite"

    /** 默认字体：Patrick Hand。 */
    const val DEFAULT_FONT_ID: String = "PatrickHand-Regular"

    /** 手写字体在 assets 里的目录。 */
    const val FONT_ASSET_DIR: String = "fonts"

    /** 纸型：id 用在模板 id 里（`{纸型}_{底色}`）。 */
    private val paperTypes: List<Pair<String, PaintPaperType>> = listOf(
        "blank" to PaintPaperType.Blank,
        "ruled" to PaintPaperType.Ruled,
        "grid" to PaintPaperType.Grid,
        "dots" to PaintPaperType.Dots,
        "cornell" to PaintPaperType.Cornell,
    )

    /** 底色：与画布纸张面板的预设一致（含康奈尔纸型的底色）。 */
    private val paperColors: List<Pair<String, Int>> = listOf(
        "white" to PaintPaperPolicy.PAPER_WHITE,
        "cream" to 0xFFF6EEDC.toInt(),
        "grey" to 0xFFECEEEF.toInt(),
        "sky" to 0xFFE3EDF7.toInt(),
        "green" to 0xFFE4EFE2.toInt(),
    )

    private val defaultTemplate = PaperTemplate(
        id = DEFAULT_TEMPLATE_ID,
        paperType = PaintPaperType.Blank,
        backgroundColor = PaintPaperPolicy.PAPER_WHITE,
    )

    private val defaultPalette = ColorPalette(
        id = DEFAULT_PALETTE_ID,
        nameKey = "materialPaletteGraphite",
        descriptionKey = "materialPaletteGraphiteDesc",
        colors = listOf(0xFF1D1B18.toInt(), 0xFF4A4A4A.toInt(), 0xFF7A7A7A.toInt(), 0xFFB0B0B0.toInt()),
    )

    private val defaultFont = HandwritingFont(
        id = DEFAULT_FONT_ID,
        nameKey = "materialFontPatrickHand",
        descriptionKey = "materialFontPatrickHandDesc",
        assetPath = "$FONT_ASSET_DIR/$DEFAULT_FONT_ID.ttf",
    )

    /**
     * 纸张模板：素纸 / 横线 / 方格 / 点阵 / 康奈尔 × 纸白 / 米黄 / 浅灰 / 天蓝 / 淡绿，共 25 张。
     *
     * id = `{纸型}_{底色}`，跟旧模板的 id 规则一致 —— 偏好里存的老 id 仍然对得上。
     */
    val paperTemplates: List<PaperTemplate> = buildList {
        paperTypes.forEach { (typeId, type) ->
            paperColors.forEach { (colorId, color) ->
                add(PaperTemplate(id = "${typeId}_$colorId", paperType = type, backgroundColor = color))
            }
        }
    }

    /** 色卡：每张 4~5 个颜色。 */
    val colorPalettes: List<ColorPalette> = listOf(
        defaultPalette,
        ColorPalette(
            id = "crimson",
            nameKey = "materialPaletteCrimson",
            descriptionKey = "materialPaletteCrimsonDesc",
            colors = listOf(0xFFB4451F.toInt(), 0xFFD96A4A.toInt(), 0xFF8E2F14.toInt(), 0xFFF0A08A.toInt()),
        ),
        ColorPalette(
            id = "indigo",
            nameKey = "materialPaletteIndigo",
            descriptionKey = "materialPaletteIndigoDesc",
            colors = listOf(0xFF2C4A6B.toInt(), 0xFF4A7BA7.toInt(), 0xFF1B2E44.toInt(), 0xFF8FB8D9.toInt()),
        ),
        ColorPalette(
            id = "amber",
            nameKey = "materialPaletteAmber",
            descriptionKey = "materialPaletteAmberDesc",
            colors = listOf(0xFF8A6A3D.toInt(), 0xFFC9A063.toInt(), 0xFF5E4728.toInt(), 0xFFE8CFA0.toInt()),
        ),
        ColorPalette(
            id = "forest",
            nameKey = "materialPaletteForest",
            descriptionKey = "materialPaletteForestDesc",
            colors = listOf(0xFF2F5D3A.toInt(), 0xFF4E8C5B.toInt(), 0xFF1D3D26.toInt(), 0xFF9CC7A5.toInt()),
        ),
        ColorPalette(
            id = "violet",
            nameKey = "materialPaletteViolet",
            descriptionKey = "materialPaletteVioletDesc",
            colors = listOf(0xFF5B3A73.toInt(), 0xFF8465A3.toInt(), 0xFF3A2449.toInt(), 0xFFBFAAD6.toInt()),
        ),
        ColorPalette(
            id = "sakura",
            nameKey = "materialPaletteSakura",
            descriptionKey = "materialPaletteSakuraDesc",
            colors = listOf(0xFFD9738F.toInt(), 0xFFEFA9BC.toInt(), 0xFFA94D66.toInt(), 0xFFF8D3DC.toInt()),
        ),
        ColorPalette(
            id = "ocean",
            nameKey = "materialPaletteOcean",
            descriptionKey = "materialPaletteOceanDesc",
            colors = listOf(0xFF1E6B8C.toInt(), 0xFF3E9BC1.toInt(), 0xFF12455A.toInt(), 0xFF8CCADD.toInt()),
        ),
        ColorPalette(
            id = "autumn",
            nameKey = "materialPaletteAutumn",
            descriptionKey = "materialPaletteAutumnDesc",
            colors = listOf(0xFFA0522D.toInt(), 0xFFC97B4A.toInt(), 0xFF6E3318.toInt(), 0xFFE3B08A.toInt()),
        ),
        ColorPalette(
            id = "neon",
            nameKey = "materialPaletteNeon",
            descriptionKey = "materialPaletteNeonDesc",
            colors = listOf(
                0xFFE6007E.toInt(),
                0xFF00C2A8.toInt(),
                0xFFFF6B35.toInt(),
                0xFF7B2FF7.toInt(),
                0xFFFFF200.toInt(),
            ),
        ),
        ColorPalette(
            id = "monochrome",
            nameKey = "materialPaletteMonochrome",
            descriptionKey = "materialPaletteMonochromeDesc",
            colors = listOf(
                0xFF000000.toInt(),
                0xFF404040.toInt(),
                0xFF808080.toInt(),
                0xFFC0C0C0.toInt(),
                0xFFFFFFFF.toInt(),
            ),
        ),
        ColorPalette(
            id = "pastel",
            nameKey = "materialPalettePastel",
            descriptionKey = "materialPalettePastelDesc",
            colors = listOf(
                0xFFF7C6D0.toInt(),
                0xFFFFE3B0.toInt(),
                0xFFCDEAC0.toInt(),
                0xFFBFE3F5.toInt(),
                0xFFE0D2F5.toInt(),
            ),
        ),
        ColorPalette(
            id = "sunset",
            nameKey = "materialPaletteSunset",
            descriptionKey = "materialPaletteSunsetDesc",
            colors = listOf(
                0xFFFF7E5F.toInt(),
                0xFFFEB47B.toInt(),
                0xFFFFD452.toInt(),
                0xFFB5676A.toInt(),
                0xFF6C5B7B.toInt(),
            ),
        ),
        ColorPalette(
            id = "sepia",
            nameKey = "materialPaletteSepia",
            descriptionKey = "materialPaletteSepiaDesc",
            colors = listOf(
                0xFF4E3B2F.toInt(),
                0xFF7A5C43.toInt(),
                0xFFA98A66.toInt(),
                0xFFD6BC8A.toInt(),
            ),
        ),
        ColorPalette(
            id = "mint",
            nameKey = "materialPaletteMint",
            descriptionKey = "materialPaletteMintDesc",
            colors = listOf(
                0xFF3FA796.toInt(),
                0xFF76C7B7.toInt(),
                0xFFB7E4C7.toInt(),
                0xFF74B49E.toInt(),
                0xFF265F57.toInt(),
            ),
        ),
        ColorPalette(
            id = "slate",
            nameKey = "materialPaletteSlate",
            descriptionKey = "materialPaletteSlateDesc",
            colors = listOf(
                0xFF3C4858.toInt(),
                0xFF5A6779.toInt(),
                0xFF8795A8.toInt(),
                0xFFBFC7D2.toInt(),
            ),
        ),
    )

    /**
     * 手写字体：内置 TTF 里挑 16 个（拉丁文 4 款新增 + 韩日各 1 款 + 原来 10 款）。
     *
     * id = 文件名去扩展名，assetPath = assets 里的相对路径。
     */
    val handwritingFonts: List<HandwritingFont> = listOf(
        defaultFont,
        font("IndieFlower-Regular", "materialFontIndieFlower", "materialFontIndieFlowerDesc"),
        font(
            "ArchitectsDaughter-Regular",
            "materialFontArchitectsDaughter",
            "materialFontArchitectsDaughterDesc",
        ),
        font("Creepster-Regular", "materialFontCreepster", "materialFontCreepsterDesc"),
        font("PressStart2P-Regular", "materialFontPressStart2P", "materialFontPressStart2PDesc"),
        font("ShadowsIntoLight", "materialFontShadowsIntoLight", "materialFontShadowsIntoLightDesc"),
        font("CoveredByYourGrace", "materialFontCoveredByYourGrace", "materialFontCoveredByYourGraceDesc"),
        font("Allura-Regular", "materialFontAllura", "materialFontAlluraDesc"),
        font("Fondamento-Regular", "materialFontFondamento", "materialFontFondamentoDesc"),
        font("GloriaHallelujah", "materialFontGloriaHallelujah", "materialFontGloriaHallelujahDesc"),
        font("Kalam-Regular", "materialFontKalam", "materialFontKalamDesc"),
        font("GreatVibes-Regular", "materialFontGreatVibes", "materialFontGreatVibesDesc"),
        font("Pacifico-Regular", "materialFontPacifico", "materialFontPacificoDesc"),
        font("Yesteryear-Regular", "materialFontYesteryear", "materialFontYesteryearDesc"),
        font("NanumPenScript-Regular", "materialFontNanumPen", "materialFontNanumPenDesc"),
        font("YuseiMagic-Regular", "materialFontYuseiMagic", "materialFontYuseiMagicDesc"),
    )

    /** 模板 id → 模板；未知 id 回退默认模板。 */
    fun templateOf(id: String): PaperTemplate =
        paperTemplates.firstOrNull { it.id == id } ?: defaultTemplate

    /**
     * 画作当前的纸型 + 底色 → 对应的模板 id。
     *
     * 素材中心要标出「这一幅画现在用的是哪个模板」，得能从画作反查回来。
     * 对不上任何一个模板就返回空串（= 没套模板）。
     */
    fun templateIdOf(paperType: PaintPaperType, backgroundColor: Int): String =
        paperTemplates.firstOrNull {
            it.paperType == paperType && it.backgroundColor == backgroundColor
        }?.id.orEmpty()

    /** 色卡 id → 色卡；未知 id 回退默认色卡。 */
    fun paletteOf(id: String): ColorPalette =
        colorPalettes.firstOrNull { it.id == id } ?: defaultPalette

    /** 字体 id → 字体；未知 id 回退默认字体。 */
    fun fontOf(id: String): HandwritingFont =
        handwritingFonts.firstOrNull { it.id == id } ?: defaultFont

    /** 模板 id → 纸型。 */
    fun templatePaperType(id: String): PaintPaperType = templateOf(id).paperType

    /** 模板 id → 背景色。 */
    fun templateBackgroundColor(id: String): Int = templateOf(id).backgroundColor

    /** 色卡 id → 颜色列表。 */
    fun paletteColors(id: String): List<Int> = paletteOf(id).colors

    /** 字体 id → assets 里的 TTF 路径。 */
    fun fontAssetPath(id: String): String = fontOf(id).assetPath

    private fun font(id: String, nameKey: String, descriptionKey: String): HandwritingFont =
        HandwritingFont(
            id = id,
            nameKey = nameKey,
            descriptionKey = descriptionKey,
            assetPath = "$FONT_ASSET_DIR/$id.ttf",
        )
}
