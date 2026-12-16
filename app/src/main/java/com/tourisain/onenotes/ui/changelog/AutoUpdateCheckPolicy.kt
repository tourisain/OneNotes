package com.tourisain.onenotes.ui.changelog

import java.time.LocalDate

/**
 * 「每日首次进入自动检查更新」的判定（纯函数，可单测）。
 *
 * 规则：**每天最多自动检查一次**。
 * - 从来没检查过 → 今天要检查；
 * - 上次检查是今天 → 今天不再检查（同一天反复进入不打扰）；
 * - 上次检查是别的日子 → 今天要检查。
 */
object AutoUpdateCheckPolicy {
    /**
     * 今天要不要自动检查。
     *
     * @param lastCheckedDate 上次自动检查的日期（null = 从来没检查过）
     * @param today 今天
     */
    fun shouldCheck(lastCheckedDate: LocalDate?, today: LocalDate): Boolean =
        lastCheckedDate != today

    /**
     * 检查完之后记下的日期。
     *
     * 无论检查成功还是失败都记 —— 否则每天第一次进入都会重试一次没网的检查。
     */
    fun dateToRecord(today: LocalDate): LocalDate = today
}
