package com.tourisain.onenotes.ui.paint

import com.tourisain.onenotes.domain.model.PaintPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 一笔的缓冲：点全收着，推给界面的节奏看输入设备。
 *
 * 触控笔 120~240Hz —— 一帧最多推一次（推得再勤也不会多画一帧），
 * 但**一个点都不能丢**：抬笔时推出去的那一份必须是全部的点。
 */
class PaintStrokeBufferTest {
    private fun point(index: Int, timeMs: Long) =
        PaintPoint(x = index.toFloat(), y = 0f, pressure = 1f, timeMs = timeMs)

    @Test
    fun aStylusIsNotPushedMoreThanOncePerFrame() {
        val buffer = PaintStrokeBuffer()
        buffer.begin(stylus = true)

        // 240Hz 的笔：4ms 一个点，一帧 16ms 推一次。
        var pushed = 0
        var time = 1_000L
        repeat(240) { index ->
            if (buffer.add(point(index, time), time)) pushed++
            time += 4L
        }

        // 一秒的输入 = 1000 帧 → 推的次数必须远少于收到的点数。
        assertTrue("pushed=$pushed", pushed in 1..70)
        // 但点一个都不能少。
        assertEquals(240, buffer.snapshot().size)
    }

    @Test
    fun aFingerIsPushedEveryTime() {
        val buffer = PaintStrokeBuffer()
        buffer.begin(stylus = false)

        var time = 1_000L
        repeat(10) { index ->
            assertTrue(buffer.add(point(index, time), time))
            time += 4L
        }

        assertEquals(10, buffer.snapshot().size)
    }

    @Test
    fun aNewStrokeStartsFromScratch() {
        val buffer = PaintStrokeBuffer()
        buffer.begin(stylus = true)
        buffer.add(point(1, 1_000L), 1_000L)

        buffer.begin(stylus = false)
        assertEquals(0, buffer.snapshot().size)
        assertFalse(buffer.stylus)
    }

    @Test
    fun theFirstPointOfAStylusStrokeIsPushedRightAway() {
        val buffer = PaintStrokeBuffer()
        buffer.begin(stylus = true)

        // 设备刚开机时的时刻也是很大的数：第一次就该推出去（不然这一笔起笔是空的）。
        assertTrue(buffer.add(point(0, 1_000L), 1_000L))
    }
}
