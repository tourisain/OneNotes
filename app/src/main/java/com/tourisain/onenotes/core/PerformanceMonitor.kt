package com.tourisain.onenotes.core

import android.app.ActivityManager
import android.content.Context
import android.os.Debug
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicLong

private const val TAG = "OneNotesPerf"

data class DocumentLoadMetrics(
    val noteId: String,
    val strokeCount: Int,
    val pointCount: Int,
    val pageCount: Int,
    val jsonSizeBytes: Long,
    val loadDurationMs: Long,
    val peakMemoryKb: Long,
    val isLargeDocument: Boolean,
)

data class MemorySnapshot(
    val usedMemoryKb: Long,
    val maxMemoryKb: Long,
    val nativeHeapKb: Long,
    val timestampMs: Long,
)

data class SaveMetrics(
    val noteId: String,
    val strokeCount: Int,
    val jsonSizeBytes: Long,
    val saveDurationMs: Long,
    val success: Boolean,
    val retryCount: Int,
)

data class PerformanceReport(
    val lastLoadMetrics: DocumentLoadMetrics? = null,
    val lastSaveMetrics: SaveMetrics? = null,
    val memorySnapshots: List<MemorySnapshot> = emptyList(),
    val peakMemoryKb: Long = 0L,
    val largeDocumentLoadCount: Int = 0,
    val totalSaveCount: Int = 0,
    val failedSaveCount: Int = 0,
)

object PerformanceMonitor {
    private const val LARGE_DOCUMENT_STROKE_THRESHOLD = 500
    private const val LARGE_DOCUMENT_POINT_THRESHOLD = 30_000
    private const val MAX_MEMORY_SNAPSHOTS = 20
    private const val MAX_METRICS_HISTORY = 10

    private val _report = MutableStateFlow(PerformanceReport())
    val report: StateFlow<PerformanceReport> = _report.asStateFlow()

    private val memorySnapshots = mutableListOf<MemorySnapshot>()
    private val lastLoadMetricsList = mutableListOf<DocumentLoadMetrics>()
    private val lastSaveMetricsList = mutableListOf<SaveMetrics>()
    private val peakMemoryKb = AtomicLong(0L)
    private val largeDocumentLoadCount = AtomicLong(0L)
    private val totalSaveCount = AtomicLong(0L)
    private val failedSaveCount = AtomicLong(0L)

    fun trackDocumentLoadStart(): Long = System.currentTimeMillis()

    fun trackDocumentLoadEnd(
        context: Context,
        noteId: String,
        strokeCount: Int,
        pointCount: Int,
        pageCount: Int,
        jsonSizeBytes: Long,
        startTimeMs: Long,
    ): DocumentLoadMetrics {
        val durationMs = System.currentTimeMillis() - startTimeMs
        val snapshot = captureMemorySnapshot(context)
        val isLarge = strokeCount >= LARGE_DOCUMENT_STROKE_THRESHOLD ||
            pointCount >= LARGE_DOCUMENT_POINT_THRESHOLD

        val metrics = DocumentLoadMetrics(
            noteId = noteId,
            strokeCount = strokeCount,
            pointCount = pointCount,
            pageCount = pageCount,
            jsonSizeBytes = jsonSizeBytes,
            loadDurationMs = durationMs,
            peakMemoryKb = snapshot.usedMemoryKb,
            isLargeDocument = isLarge,
        )

        if (isLarge) {
            largeDocumentLoadCount.incrementAndGet()
            Log.i(TAG, "Large document loaded: strokes=$strokeCount " +
                "points=$pointCount duration=${durationMs}ms " +
                "memory=${snapshot.usedMemoryKb}KB")
        }

        synchronized(lastLoadMetricsList) {
            lastLoadMetricsList.add(metrics)
            if (lastLoadMetricsList.size > MAX_METRICS_HISTORY) {
                lastLoadMetricsList.removeAt(0)
            }
        }

        updateReport()
        return metrics
    }

    fun trackSaveStart(): Long = System.currentTimeMillis()

    fun trackSaveEnd(
        noteId: String,
        strokeCount: Int,
        jsonSizeBytes: Long,
        startTimeMs: Long,
        success: Boolean,
        retryCount: Int,
    ): SaveMetrics {
        val durationMs = System.currentTimeMillis() - startTimeMs
        totalSaveCount.incrementAndGet()
        if (!success) {
            failedSaveCount.incrementAndGet()
        }

        val metrics = SaveMetrics(
            noteId = noteId,
            strokeCount = strokeCount,
            jsonSizeBytes = jsonSizeBytes,
            saveDurationMs = durationMs,
            success = success,
            retryCount = retryCount,
        )

        if (jsonSizeBytes > 512_000L) {
            Log.i(TAG, "Large save: strokes=$strokeCount " +
                "jsonSize=${jsonSizeBytes}B duration=${durationMs}ms " +
                "success=$success retries=$retryCount")
        }

        synchronized(lastSaveMetricsList) {
            lastSaveMetricsList.add(metrics)
            if (lastSaveMetricsList.size > MAX_METRICS_HISTORY) {
                lastSaveMetricsList.removeAt(0)
            }
        }

        updateReport()
        return metrics
    }

    fun captureMemorySnapshot(context: Context): MemorySnapshot {
        val runtime = Runtime.getRuntime()
        val usedMemoryKb = (runtime.totalMemory() - runtime.freeMemory()) / 1024
        val maxMemoryKb = runtime.maxMemory() / 1024
        val nativeHeapKb = Debug.getNativeHeapAllocatedSize() / 1024
        val timestampMs = System.currentTimeMillis()

        val snapshot = MemorySnapshot(
            usedMemoryKb = usedMemoryKb,
            maxMemoryKb = maxMemoryKb,
            nativeHeapKb = nativeHeapKb,
            timestampMs = timestampMs,
        )

        peakMemoryKb.updateAndGet { current -> maxOf(current, usedMemoryKb) }

        synchronized(memorySnapshots) {
            memorySnapshots.add(snapshot)
            if (memorySnapshots.size > MAX_MEMORY_SNAPSHOTS) {
                memorySnapshots.removeAt(0)
            }
        }

        updateReport()
        return snapshot
    }

    fun recordMemoryPeak(context: Context) {
        captureMemorySnapshot(context)
    }

    fun getSystemMemoryInfo(context: Context): String {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            ?: return "unavailable"
        val info = ActivityManager.MemoryInfo()
        manager.getMemoryInfo(info)
        return buildString {
            appendLine("systemMemory:")
            appendLine("  available=${info.availMem / 1024}KB")
            appendLine("  total=${info.totalMem / 1024}KB")
            appendLine("  lowMemory=${info.lowMemory}")
            appendLine("  threshold=${info.threshold / 1024}KB")
        }
    }

    fun reset() {
        synchronized(memorySnapshots) { memorySnapshots.clear() }
        synchronized(lastLoadMetricsList) { lastLoadMetricsList.clear() }
        synchronized(lastSaveMetricsList) { lastSaveMetricsList.clear() }
        peakMemoryKb.set(0L)
        largeDocumentLoadCount.set(0L)
        totalSaveCount.set(0L)
        failedSaveCount.set(0L)
        _report.value = PerformanceReport()
    }

    private fun updateReport() {
        _report.value = PerformanceReport(
            lastLoadMetrics = synchronized(lastLoadMetricsList) {
                lastLoadMetricsList.lastOrNull()
            },
            lastSaveMetrics = synchronized(lastSaveMetricsList) {
                lastSaveMetricsList.lastOrNull()
            },
            memorySnapshots = synchronized(memorySnapshots) {
                memorySnapshots.toList()
            },
            peakMemoryKb = peakMemoryKb.get(),
            largeDocumentLoadCount = largeDocumentLoadCount.get().toInt(),
            totalSaveCount = totalSaveCount.get().toInt(),
            failedSaveCount = failedSaveCount.get().toInt(),
        )
    }
}