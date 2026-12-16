package com.tourisain.onenotes.ui

/**
 * 新外壳路由（绘画世界），加上仍然独立存在的设置 / 更新日志两个界面。
 *
 * 旧手写笔记世界退场后，**「笔记」指的就是画作**：首页是绘画世界（画作列表 + 笔记库）。
 */
object Routes {
    /** 绘画世界的首页：画作列表 + 笔记库入口。 */
    const val Paint = "paint"

    /** 画布页，带画作 id。 */
    const val PaintCanvas = "paint/canvas/{paintId}"

    /** 笔记库内页：某个库自己的画作列表。 */
    const val PaintNotebook = "paint/notebook/{notebookId}"

    /** 未归类的画作（还没进任何笔记本的）。 */
    const val PaintUnfiled = "paint/unfiled"

    /** 收藏中心：收藏的画作。 */
    const val PaintFavorites = "paint/favorites"

    fun paintCanvas(paintId: String): String = "paint/canvas/$paintId"

    fun paintNotebook(notebookId: String): String = "paint/notebook/$notebookId"

    const val Settings = "settings"
    const val UpdateHistory = "updateHistory"

    /** 素材中心：纸张模板 / 色卡 / 手写字体。 */
    const val MaterialCenter = "assets/material"

    /** 资料中心：四六级真题与答案的下载与导入。 */
    const val ReferenceCenter = "assets/reference"
}
