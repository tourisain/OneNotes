package com.tourisain.onenotes.ui.changelog

import java.time.LocalDate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「每日首次进入自动检查更新」的判定。
 *
 * 关键契约：**每天最多自动检查一次** —— 同一天反复进入不重复查（不打扰）。
 */
class AutoUpdateCheckPolicyTest {
    private val today = LocalDate.of(2026, 11, 9)

    @Test
    fun neverCheckedBeforeMeansCheckToday() {
        assertTrue(AutoUpdateCheckPolicy.shouldCheck(null, today))
    }

    @Test
    fun alreadyCheckedTodayMeansNoSecondCheck() {
        assertFalse(AutoUpdateCheckPolicy.shouldCheck(today, today))
    }

    @Test
    fun checkedYesterdayMeansCheckAgainToday() {
        assertTrue(AutoUpdateCheckPolicy.shouldCheck(today.minusDays(1), today))
    }

    @Test
    fun crossingMonthBoundaryStillChecks() {
        val lastMonth = LocalDate.of(2026, 10, 31)

        assertTrue(AutoUpdateCheckPolicy.shouldCheck(lastMonth, today))
    }

    @Test
    fun crossingYearBoundaryStillChecks() {
        val lastYear = LocalDate.of(2025, 12, 31)

        assertTrue(AutoUpdateCheckPolicy.shouldCheck(lastYear, today))
    }

    @Test
    fun theRecordedDateIsToday() {
        assertTrue(AutoUpdateCheckPolicy.dateToRecord(today) == today)
    }
}
