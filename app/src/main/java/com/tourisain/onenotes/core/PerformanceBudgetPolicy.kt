package com.tourisain.onenotes.core

enum class PerformanceTier {
    Normal,
    Constrained,
    Critical,
}

data class PerformanceBudget(
    val tier: PerformanceTier,
    val pageWindowRadius: Int,
    val thumbnailMaxDimension: Int,
    val renderStrokeLimit: Int,
    val renderPointLimitPerStroke: Int,
    val tilePreloadRadius: Int,
    val maxVisibleTileCount: Int,
    val shouldUseTileCanvas: Boolean,
    val canRunHighQualityThumbnailImmediately: Boolean,
    val canRenderShareImageImmediately: Boolean,
    val shouldPreferIncrementalSave: Boolean,
    val shouldDeferRecognition: Boolean,
)

object PerformanceBudgetPolicy {
    fun resolve(
        strokeCount: Int,
        pointCount: Int,
        pageCount: Int,
        sourceImageBytes: Long,
        lowMemory: Boolean,
    ): PerformanceBudget {
        val score = complexityScore(
            strokeCount = strokeCount,
            pointCount = pointCount,
            pageCount = pageCount,
            sourceImageBytes = sourceImageBytes,
            lowMemory = lowMemory,
        )
        val tier = when {
            score >= CRITICAL_SCORE -> PerformanceTier.Critical
            score >= CONSTRAINED_SCORE -> PerformanceTier.Constrained
            else -> PerformanceTier.Normal
        }
        return when (tier) {
            PerformanceTier.Normal -> PerformanceBudget(
                tier = tier,
                pageWindowRadius = 1,
                thumbnailMaxDimension = 1024,
                renderStrokeLimit = 144,
                renderPointLimitPerStroke = 144,
                tilePreloadRadius = 1,
                maxVisibleTileCount = 64,
                shouldUseTileCanvas = false,
                canRunHighQualityThumbnailImmediately = true,
                canRenderShareImageImmediately = true,
                shouldPreferIncrementalSave = strokeCount >= INCREMENTAL_SAVE_STROKES,
                shouldDeferRecognition = false,
            )
            PerformanceTier.Constrained -> PerformanceBudget(
                tier = tier,
                pageWindowRadius = 0,
                thumbnailMaxDimension = 640,
                renderStrokeLimit = 96,
                renderPointLimitPerStroke = 112,
                tilePreloadRadius = 1,
                maxVisibleTileCount = 48,
                shouldUseTileCanvas = true,
                canRunHighQualityThumbnailImmediately = false,
                canRenderShareImageImmediately = true,
                shouldPreferIncrementalSave = true,
                shouldDeferRecognition = true,
            )
            PerformanceTier.Critical -> PerformanceBudget(
                tier = tier,
                pageWindowRadius = 0,
                thumbnailMaxDimension = 384,
                renderStrokeLimit = 48,
                renderPointLimitPerStroke = 72,
                tilePreloadRadius = 0,
                maxVisibleTileCount = 24,
                shouldUseTileCanvas = true,
                canRunHighQualityThumbnailImmediately = false,
                canRenderShareImageImmediately = false,
                shouldPreferIncrementalSave = true,
                shouldDeferRecognition = true,
            )
        }
    }

    private fun complexityScore(
        strokeCount: Int,
        pointCount: Int,
        pageCount: Int,
        sourceImageBytes: Long,
        lowMemory: Boolean,
    ): Int {
        var score = if (lowMemory) LOW_MEMORY_SCORE else 0
        score += strokeCount.coerceAtLeast(0) / STROKES_PER_SCORE
        score += pointCount.coerceAtLeast(0) / POINTS_PER_SCORE
        score += pageCount.coerceAtLeast(1) / PAGES_PER_SCORE
        score += (sourceImageBytes.coerceAtLeast(0L) / BYTES_PER_SCORE).toInt()
        return score
    }

    private const val LOW_MEMORY_SCORE = 6
    private const val STROKES_PER_SCORE = 1_000
    private const val POINTS_PER_SCORE = 120_000
    private const val PAGES_PER_SCORE = 24
    private const val BYTES_PER_SCORE = 24L * 1024L * 1024L
    private const val CONSTRAINED_SCORE = 4
    private const val CRITICAL_SCORE = 10
    private const val INCREMENTAL_SAVE_STROKES = 500
}
