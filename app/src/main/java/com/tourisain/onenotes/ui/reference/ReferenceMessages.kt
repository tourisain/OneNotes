package com.tourisain.onenotes.ui.reference

import com.tourisain.onenotes.ui.i18n.Strings

/**
 * 资料中心里的文案映射。
 *
 * 都是纯函数（只吃 [Strings] 和一个枚举），所以能在 JVM 单测里逐个分支验。
 */

/** 下载失败的原因 → 文案。 */
internal fun referenceFailureMessage(strings: Strings, failure: ReferenceDownloadFailure): String =
    when (failure) {
        ReferenceDownloadFailure.NetworkUnavailable -> strings.referenceFailureNetwork
        ReferenceDownloadFailure.ServerError -> strings.referenceFailureServer
        ReferenceDownloadFailure.NotFound -> strings.referenceFailureNotFound
        ReferenceDownloadFailure.InvalidFile -> strings.referenceFailureInvalid
        ReferenceDownloadFailure.TooLarge -> strings.referenceFailureTooLarge
        ReferenceDownloadFailure.WriteFailed -> strings.referenceFailureWrite
    }

/** 导入失败的原因 → 文案。 */
internal fun referenceImportFailureMessage(strings: Strings, failure: ReferenceImportFailure): String =
    when (failure) {
        ReferenceImportFailure.NoContent -> strings.referenceImportNoText
        ReferenceImportFailure.FileMissing -> strings.referenceImportFailed
        ReferenceImportFailure.SaveFailed -> strings.referenceImportFailed
    }

/** 级别 → 文案。 */
internal fun referenceLevelLabel(strings: Strings, level: ReferenceLevel): String = when (level) {
    ReferenceLevel.Cet4 -> strings.referenceLevelCet4
    ReferenceLevel.Cet6 -> strings.referenceLevelCet6
}

/**
 * 第几套 → 文案。
 *
 * 合并套（一份 PDF 里含第 2、3 套）显示成「第 2–3 套」。
 */
internal fun referenceSetLabel(strings: Strings, item: ReferenceExamItem): String =
    if (item.lastSetNo == item.setNo) {
        strings.referenceSetFormat.replace("%d", item.setNo.toString())
    } else {
        // 区间格式里有两个 "%d"：replace 会替掉全部，所以每次只替第一个。
        strings.referenceSetRangeFormat
            .replaceFirst("%d", item.setNo.toString())
            .replaceFirst("%d", item.lastSetNo.toString())
    }
