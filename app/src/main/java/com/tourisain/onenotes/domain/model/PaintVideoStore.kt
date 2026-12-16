package com.tourisain.onenotes.domain.model

import java.io.File

/**
 * 视频文件存在哪。
 *
 * 每一幅画一个目录：filesDir/paint-videos/<画作 id>/。
 *
 * 视频**不进数据库列**（一列塞不下大 blob，详见 [PaintImage] 那段同样的理由），
 * **也不进备份**（视频太大，备份会被撑爆）—— 备份恢复后这一幅画就没有视频了。
 */
object PaintVideoStore {
    /** 相对 filesDir 的目录名。 */
    const val DIR = "paint-videos"

    /** 某一幅画的视频目录。 */
    fun paintingDir(filesDir: File, paintingId: String): File =
        File(File(filesDir, DIR), paintingId)

    /** 这一幅画里的视频文件（按文件名排）。 */
    fun list(filesDir: File, paintingId: String): List<File> =
        paintingDir(filesDir, paintingId)
            .listFiles()
            ?.filter { it.isFile }
            ?.sortedBy { it.name }
            .orEmpty()

    /** 画被删了，视频也别留着占地方。 */
    fun deleteForPainting(filesDir: File, paintingId: String) {
        runCatching { paintingDir(filesDir, paintingId).deleteRecursively() }
    }

    /**
     * 把系统给的文件名洗成一个能落盘的名字（带扩展名）。
     *
     * 名字是外面来的，可能带路径分隔符或奇怪字符 —— 洗干净再用。
     */
    fun safeFileName(sourceName: String): String {
        val dot = sourceName.lastIndexOf('.')
        val stem = if (dot > 0) sourceName.substring(0, dot) else sourceName
        val ext = if (dot > 0) sourceName.substring(dot + 1) else ""
        val safeStem = safeName(stem)
        val safeExt = ext.filter { it.isLetterOrDigit() }.take(8)
        return if (safeExt.isBlank()) safeStem else "$safeStem.$safeExt"
    }

    /**
     * 把系统给的文件名洗成一个能落盘的名字（不含扩展名）。
     *
     * 名字是外面来的，可能带路径分隔符或奇怪字符 —— 洗干净再用。
     */
    fun safeName(sourceName: String): String {
        val stem = sourceName.substringBeforeLast('.', sourceName)
        val cleaned = buildString {
            for (ch in stem) {
                if (ch.isLetterOrDigit() || ch == '-' || ch == '_' || ch == ' ') {
                    append(ch)
                } else {
                    append('_')
                }
            }
        }.trim().trim('_', ' ').take(48)
        return cleaned.ifBlank { "video" }
    }

    /**
     * 在目录里占一个不会撞名的位置。
     *
     * 同名了就在后面加序号：video.mp4 -> video-1.mp4 -> video-2.mp4。
     */
    fun uniqueFile(dir: File, fileName: String): File {
        var candidate = File(dir, fileName)
        if (!candidate.exists()) return candidate
        val stem = fileName.substringBeforeLast('.', fileName)
        val ext = fileName.substringAfterLast('.', "")
        var index = 1
        while (candidate.exists()) {
            val next = if (ext.isBlank()) "$stem-$index" else "$stem-$index.$ext"
            candidate = File(dir, next)
            index++
        }
        return candidate
    }
}
