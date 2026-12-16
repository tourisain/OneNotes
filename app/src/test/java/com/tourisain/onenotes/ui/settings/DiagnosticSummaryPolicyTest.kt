package com.tourisain.onenotes.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 稳定性摘要的判定逻辑（严重级别 / 24 小时内的崩溃）。
 */
class DiagnosticSummaryPolicyTest {
    private val now = 1_700_000_000_000L

    @Test
    fun noCrashIsOkOneOrTwoAreWarningThreeOrMoreIsAlert() {
        assertEquals(DiagnosticSeverity.Ok, DiagnosticSummaryPolicy.severity(0))
        assertEquals(DiagnosticSeverity.Warning, DiagnosticSummaryPolicy.severity(1))
        assertEquals(DiagnosticSeverity.Warning, DiagnosticSummaryPolicy.severity(2))
        assertEquals(DiagnosticSeverity.Alert, DiagnosticSummaryPolicy.severity(3))
        assertEquals(DiagnosticSeverity.Alert, DiagnosticSummaryPolicy.severity(17))
    }

    @Test
    fun aCrashInsideTheLast24HoursCountsAsRecent() {
        assertTrue(DiagnosticSummaryPolicy.hadRecentCrash(1, now - 60_000L, now))
        assertTrue(
            DiagnosticSummaryPolicy.hadRecentCrash(
                crashCount = 4,
                lastCrashAt = now - DiagnosticSummaryPolicy.RECENT_CRASH_WINDOW_MS,
                nowMs = now,
            ),
        )
    }

    @Test
    fun aCrashOlderThan24HoursIsNotRecent() {
        assertFalse(
            DiagnosticSummaryPolicy.hadRecentCrash(
                crashCount = 1,
                lastCrashAt = now - DiagnosticSummaryPolicy.RECENT_CRASH_WINDOW_MS - 1,
                nowMs = now,
            ),
        )
    }

    @Test
    fun withoutCrashRecordsOrTimestampNothingIsRecent() {
        assertFalse(DiagnosticSummaryPolicy.hadRecentCrash(0, now - 1_000L, now))
        assertFalse(DiagnosticSummaryPolicy.hadRecentCrash(3, 0L, now))
    }
}
