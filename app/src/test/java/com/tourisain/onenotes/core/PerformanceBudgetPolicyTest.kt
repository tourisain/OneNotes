package com.tourisain.onenotes.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PerformanceBudgetPolicyTest {
    @Test
    fun normalProjectKeepsResponsiveHighQualityWork() {
        val budget = PerformanceBudgetPolicy.resolve(
            strokeCount = 80,
            pointCount = 4_000,
            pageCount = 1,
            sourceImageBytes = 1_000_000L,
            lowMemory = false,
        )

        assertEquals(PerformanceTier.Normal, budget.tier)
        assertEquals(1, budget.pageWindowRadius)
        assertEquals(1024, budget.thumbnailMaxDimension)
        assertEquals(144, budget.renderStrokeLimit)
        assertEquals(144, budget.renderPointLimitPerStroke)
        assertEquals(1, budget.tilePreloadRadius)
        assertEquals(64, budget.maxVisibleTileCount)
        assertFalse(budget.shouldUseTileCanvas)
        assertTrue(budget.canRunHighQualityThumbnailImmediately)
        assertTrue(budget.canRenderShareImageImmediately)
        assertFalse(budget.shouldDeferRecognition)
    }

    @Test
    fun largeNotebookUsesDeferredWorkAndSmallerPreviews() {
        val budget = PerformanceBudgetPolicy.resolve(
            strokeCount = 3_000,
            pointCount = 220_000,
            pageCount = 42,
            sourceImageBytes = 10_000_000L,
            lowMemory = false,
        )

        assertEquals(PerformanceTier.Constrained, budget.tier)
        assertEquals(0, budget.pageWindowRadius)
        assertEquals(640, budget.thumbnailMaxDimension)
        assertEquals(96, budget.renderStrokeLimit)
        assertEquals(112, budget.renderPointLimitPerStroke)
        assertEquals(1, budget.tilePreloadRadius)
        assertEquals(48, budget.maxVisibleTileCount)
        assertTrue(budget.shouldUseTileCanvas)
        assertFalse(budget.canRunHighQualityThumbnailImmediately)
        assertTrue(budget.canRenderShareImageImmediately)
        assertTrue(budget.shouldDeferRecognition)
    }

    @Test
    fun lowMemoryHeavyInputBecomesCritical() {
        val budget = PerformanceBudgetPolicy.resolve(
            strokeCount = 8_000,
            pointCount = 720_000,
            pageCount = 120,
            sourceImageBytes = 80_000_000L,
            lowMemory = true,
        )

        assertEquals(PerformanceTier.Critical, budget.tier)
        assertEquals(384, budget.thumbnailMaxDimension)
        assertEquals(48, budget.renderStrokeLimit)
        assertEquals(72, budget.renderPointLimitPerStroke)
        assertEquals(0, budget.tilePreloadRadius)
        assertEquals(24, budget.maxVisibleTileCount)
        assertTrue(budget.shouldUseTileCanvas)
        assertFalse(budget.canRunHighQualityThumbnailImmediately)
        assertFalse(budget.canRenderShareImageImmediately)
        assertTrue(budget.shouldPreferIncrementalSave)
        assertTrue(budget.shouldDeferRecognition)
    }

    @Test
    fun largeImportedImageDefersHighQualityThumbnailWork() {
        val budget = PerformanceBudgetPolicy.resolve(
            strokeCount = 80,
            pointCount = 4_000,
            pageCount = 1,
            sourceImageBytes = 96L * 1024L * 1024L,
            lowMemory = false,
        )

        assertEquals(PerformanceTier.Constrained, budget.tier)
        assertFalse(budget.canRunHighQualityThumbnailImmediately)
        assertTrue(budget.canRenderShareImageImmediately)
        assertTrue(budget.shouldPreferIncrementalSave)
    }
}
