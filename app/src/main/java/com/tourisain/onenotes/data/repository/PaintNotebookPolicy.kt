package com.tourisain.onenotes.data.repository

/**
 * 画作归属哪个笔记库 —— 纯判定，不碰 Android，可直接单测。
 *
 * 「笔记」现在指的就是画作；一个库页面里的画都归那个库。
 */
internal object PaintNotebookPolicy {
    /**
     * 库里新建一幅画时用的归属 id。
     *
     * 页面上拿到的库 id 是白的（路由参数缺失）时退回「未分类」——
     * 宁可画没归库，也不要把它挂到一个不存在的库上。
     */
    fun targetNotebookId(notebookId: String?): String = notebookId?.trim().orEmpty()
}
