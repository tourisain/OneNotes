package com.tourisain.onenotes.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PerformanceMonitorTest {

    @Test
    fun reportInitialStateIsEmpty() {
        PerformanceMonitor.reset()
        val report = PerformanceMonitor.report.value
        assertEquals(null, report.lastLoadMetrics)
        assertEquals(null, report.lastSaveMetrics)
        assertEquals(0, report.memorySnapshots.size)
        assertEquals(0L, report.peakMemoryKb)
        assertEquals(0, report.largeDocumentLoadCount)
        assertEquals(0, report.totalSaveCount)
        assertEquals(0, report.failedSaveCount)
    }

    @Test
    fun trackSaveEndIncrementsCounters() {
        PerformanceMonitor.reset()
        val startMs = PerformanceMonitor.trackSaveStart()
        PerformanceMonitor.trackSaveEnd(
            noteId = "test-note",
            strokeCount = 100,
            jsonSizeBytes = 10_000L,
            startTimeMs = startMs,
            success = true,
            retryCount = 0,
        )
        val report = PerformanceMonitor.report.value
        assertEquals(1, report.totalSaveCount)
        assertEquals(0, report.failedSaveCount)
        assertNotNull(report.lastSaveMetrics)
        assertEquals("test-note", report.lastSaveMetrics!!.noteId)
        assertEquals(100, report.lastSaveMetrics!!.strokeCount)
        assertTrue(report.lastSaveMetrics!!.success)
    }

    @Test
    fun trackSaveEndCountsFailures() {
        PerformanceMonitor.reset()
        val startMs = PerformanceMonitor.trackSaveStart()
        PerformanceMonitor.trackSaveEnd(
            noteId = "failing-note",
            strokeCount = 50,
            jsonSizeBytes = 5_000L,
            startTimeMs = startMs,
            success = false,
            retryCount = 2,
        )
        val report = PerformanceMonitor.report.value
        assertEquals(1, report.totalSaveCount)
        assertEquals(1, report.failedSaveCount)
        assertFalse(report.lastSaveMetrics!!.success)
        assertEquals(2, report.lastSaveMetrics!!.retryCount)
    }

    @Test
    fun multipleSavesAccumulateCounters() {
        PerformanceMonitor.reset()
        for (i in 0 until 5) {
            val startMs = PerformanceMonitor.trackSaveStart()
            PerformanceMonitor.trackSaveEnd(
                noteId = "note-",
                strokeCount = 10,
                jsonSizeBytes = 1_000L,
                startTimeMs = startMs,
                success = i != 3,
                retryCount = 0,
            )
        }
        val report = PerformanceMonitor.report.value
        assertEquals(5, report.totalSaveCount)
        assertEquals(1, report.failedSaveCount)
    }

    @Test
    fun documentLoadMetricsIdentifiesLargeDocument() {
        val metrics = DocumentLoadMetrics(
            noteId = "large-note",
            strokeCount = 600,
            pointCount = 50_000,
            pageCount = 5,
            jsonSizeBytes = 500_000L,
            loadDurationMs = 1500L,
            peakMemoryKb = 80_000L,
            isLargeDocument = true,
        )
        assertEquals("large-note", metrics.noteId)
        assertEquals(600, metrics.strokeCount)
        assertEquals(50_000, metrics.pointCount)
        assertEquals(5, metrics.pageCount)
        assertEquals(500_000L, metrics.jsonSizeBytes)
        assertEquals(1500L, metrics.loadDurationMs)
        assertEquals(80_000L, metrics.peakMemoryKb)
        assertTrue(metrics.isLargeDocument)
    }

    @Test
    fun documentLoadMetricsIdentifiesSmallDocument() {
        val metrics = DocumentLoadMetrics(
            noteId = "small-note",
            strokeCount = 10,
            pointCount = 200,
            pageCount = 1,
            jsonSizeBytes = 5_000L,
            loadDurationMs = 50L,
            peakMemoryKb = 20_000L,
            isLargeDocument = false,
        )
        assertFalse(metrics.isLargeDocument)
    }

    @Test
    fun saveMetricsRecordsCorrectData() {
        val metrics = SaveMetrics(
            noteId = "test",
            strokeCount = 42,
            jsonSizeBytes = 8_192L,
            saveDurationMs = 120L,
            success = true,
            retryCount = 1,
        )
        assertEquals("test", metrics.noteId)
        assertEquals(42, metrics.strokeCount)
        assertEquals(8_192L, metrics.jsonSizeBytes)
        assertEquals(120L, metrics.saveDurationMs)
        assertTrue(metrics.success)
        assertEquals(1, metrics.retryCount)
    }

    @Test
    fun memorySnapshotRecordsCorrectData() {
        val snapshot = MemorySnapshot(
            usedMemoryKb = 50_000L,
            maxMemoryKb = 256_000L,
            nativeHeapKb = 10_000L,
            timestampMs = 1_000_000L,
        )
        assertEquals(50_000L, snapshot.usedMemoryKb)
        assertEquals(256_000L, snapshot.maxMemoryKb)
        assertEquals(10_000L, snapshot.nativeHeapKb)
        assertEquals(1_000_000L, snapshot.timestampMs)
    }

    @Test
    fun resetClearsAllState() {
        PerformanceMonitor.reset()
        val startMs = PerformanceMonitor.trackSaveStart()
        PerformanceMonitor.trackSaveEnd(
            noteId = "test",
            strokeCount = 10,
            jsonSizeBytes = 1_000L,
            startTimeMs = startMs,
            success = true,
            retryCount = 0,
        )
        PerformanceMonitor.reset()
        val report = PerformanceMonitor.report.value
        assertEquals(0, report.totalSaveCount)
        assertEquals(0, report.failedSaveCount)
        assertEquals(null, report.lastSaveMetrics)
        assertEquals(0L, report.peakMemoryKb)
    }

    @Test
    fun performanceReportHasCorrectDefaults() {
        val report = PerformanceReport()
        assertEquals(null, report.lastLoadMetrics)
        assertEquals(null, report.lastSaveMetrics)
        assertEquals(0, report.memorySnapshots.size)
        assertEquals(0L, report.peakMemoryKb)
        assertEquals(0, report.largeDocumentLoadCount)
        assertEquals(0, report.totalSaveCount)
        assertEquals(0, report.failedSaveCount)
    }
}
