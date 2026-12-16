package com.tourisain.onenotes.data.repository

import java.io.File

/**
 * 备份里的图片：找到它们、写回去。
 *
 * 图片是文件（`filesDir/paint-images/`），不进数据库列 ——
 * 所以备份必须**另外**把它们带走，否则换机恢复后画还在、页面图全没了。
 *
 * 纯 JVM（只用 java.io），单测直接跑。
 */
internal object BackupImageStore {
    /**
     * 这幅画要带哪些图片。
     *
     * 只给**能读到的文件** —— 备份正文是流着写的，图片直接从文件搬进备份，
     * 不在内存里待着。
     *
     * @param plainContent 画作内容（明文 JSON）。
     * @param imagesDir 图片目录（[com.tourisain.onenotes.domain.model.PaintImageStore.DIR]）。
     */
    fun selectImages(imagesDir: File, plainContent: String): ImageSelection {
        val fileNames = PaintDocumentCodec.decodeContent(plainContent).layers
            .mapNotNull { it.image?.fileName }
            .filter { it.isNotBlank() }
            .distinct()
        if (fileNames.isEmpty()) return ImageSelection(emptyList(), 0)
        val files = mutableListOf<Pair<String, File>>()
        var missing = 0
        for (fileName in fileNames) {
            // 读不到 / 不在图片目录里 / 文件没了 —— 都算「没带进去」。
            // 静默跳过会让界面上那个张数少报，用户以为图都带上了。
            val file = safeImageFile(imagesDir, fileName)
            if (file == null || !file.isFile || !file.canRead()) {
                missing++
                continue
            }
            files.add(fileName to file)
        }
        return ImageSelection(files = files, missing = missing)
    }

    /**
     * 备份里的图片文件名**不可信** —— 只接受图片目录下的相对路径。
     *
     * 备份文件是用户自己挑的，里面的路径完全可能写着 `../../..`。
     * 写文件前必须确认它落在图片目录里。
     */
    fun safeImageFile(imagesDir: File, fileName: String): File? {
        if (fileName.isBlank() || fileName.startsWith("/") || fileName.contains('\\')) return null
        val segments = fileName.split('/')
        if (segments.any { it.isBlank() || it == "." || it == ".." }) return null
        val root = runCatching { imagesDir.canonicalFile }.getOrNull() ?: return null
        val target = runCatching { File(imagesDir, fileName).canonicalFile }.getOrNull() ?: return null
        return if (target.path.startsWith(root.path + File.separator)) target else null
    }
}

/**
 * 一幅画能带走的图片。
 *
 * @param files 相对图片目录的路径 → 图片文件（能读到的）。
 * @param missing 读不到的张数（文件没了 / 路径不安全）—— 界面上要报出来。
 */
internal data class ImageSelection(
    val files: List<Pair<String, File>>,
    val missing: Int,
)
