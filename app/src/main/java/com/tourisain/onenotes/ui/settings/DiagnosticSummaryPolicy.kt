package com.tourisain.onenotes.ui.settings

/** 稳定性摘要的严重级别。 */
internal enum class DiagnosticSeverity {
    Ok,
    Warning,
    Alert,
}

/**
 * 稳定性摘要的判定逻辑：纯函数，不碰 Android，JVM 单测直接调用。
 */
internal object DiagnosticSummaryPolicy {
    /** 「最近崩溃」的判定窗口：24 小时。 */
    const val RECENT_CRASH_WINDOW_MS = 24L * 60L * 60L * 1000L

    /** 0 次 = 正常，1~2 次 = 警告，3 次及以上 = 严重。 */
    fun severity(crashCount: Int): DiagnosticSeverity = when {
        crashCount <= 0 -> DiagnosticSeverity.Ok
        crashCount <= 2 -> DiagnosticSeverity.Warning
        else -> DiagnosticSeverity.Alert
    }

    /** 24 小时内崩过（有崩溃记录、有时间戳、且时间戳落在窗口内）。 */
    fun hadRecentCrash(crashCount: Int, lastCrashAt: Long, nowMs: Long): Boolean {
        if (crashCount <= 0) return false
        if (lastCrashAt <= 0L) return false
        val age = nowMs - lastCrashAt
        return age in 0..RECENT_CRASH_WINDOW_MS
    }
}
