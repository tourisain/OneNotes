package com.tourisain.onenotes.ui.paint

import com.tourisain.onenotes.domain.model.PaintTool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PaintStylusPolicyTest {
    @Test
    fun theStylusWinsOverAFingerOnTheScreen() {
        // 手掌落在屏上、笔同时在手 —— 这一笔跟笔，不跟手掌。
        assertEquals(
            PaintPointerKind.STYLUS,
            PaintStylusPolicy.pickTracked(listOf(PaintPointerKind.FINGER, PaintPointerKind.STYLUS)),
        )
        assertEquals(
            PaintPointerKind.ERASER,
            PaintStylusPolicy.pickTracked(listOf(PaintPointerKind.FINGER, PaintPointerKind.ERASER)),
        )
        // 手上没有笔时才跟手指。
        assertEquals(
            PaintPointerKind.FINGER,
            PaintStylusPolicy.pickTracked(listOf(PaintPointerKind.FINGER)),
        )
        assertNull(PaintStylusPolicy.pickTracked(emptyList()))
    }

    @Test
    fun tiltIsClampedIntoZeroToOne() {
        assertEquals(0f, PaintStylusPolicy.tiltFactor(0f), 0.001f)
        assertEquals(0.5f, PaintStylusPolicy.tiltFactor(45f), 0.001f)
        assertEquals(1f, PaintStylusPolicy.tiltFactor(90f), 0.001f)
        // 超过 90 度（有的驱动会乱报）也不能让它跑飞。
        assertEquals(1f, PaintStylusPolicy.tiltFactor(180f), 0.001f)
        assertEquals(0f, PaintStylusPolicy.tiltFactor(-30f), 0.001f)
    }

    @Test
    fun aTiltedPenDrawsWider() {
        // 侧倒把接触面摊大，同样的力压出更宽的线。
        assertEquals(
            PaintStylusPolicy.TILT_PRESSURE_GAIN,
            PaintStylusPolicy.effectivePressure(0.2f, 90f),
            0.001f,
        )
        // 笔自己压得重时，压感说了算（侧倒顶不过它）。
        assertEquals(0.9f, PaintStylusPolicy.effectivePressure(0.9f, 90f), 0.001f)
        // 垂直握笔：就是原来的压感。
        assertEquals(0.2f, PaintStylusPolicy.effectivePressure(0.2f, 0f), 0.001f)
    }

    @Test
    fun devicesWithoutPressureStillDrawNormally() {
        // 手指与模拟器报不出压感（0）：按满压，笔画才有正常粗细。
        assertEquals(1f, PaintStylusPolicy.effectivePressure(0f, 0f), 0.001f)
    }

    @Test
    fun theStylusModeCanBeTurnedOff() {
        // 开着：笔就是笔（防误触、橡皮头、侧倒全都生效）。
        assertEquals(
            PaintPointerKind.STYLUS,
            PaintStylusPolicy.kindOf(PaintPointerKind.STYLUS, true),
        )
        assertEquals(
            PaintPointerKind.ERASER,
            PaintStylusPolicy.kindOf(PaintPointerKind.ERASER, true),
        )
        // 关着：笔跟手指一模一样 —— 防误触、橡皮头、侧倒全部失效。
        assertEquals(
            PaintPointerKind.FINGER,
            PaintStylusPolicy.kindOf(PaintPointerKind.STYLUS, false),
        )
        assertEquals(
            PaintPointerKind.FINGER,
            PaintStylusPolicy.kindOf(PaintPointerKind.ERASER, false),
        )
        assertEquals(
            PaintPointerKind.FINGER,
            PaintStylusPolicy.kindOf(PaintPointerKind.FINGER, false),
        )
    }

    @Test
    fun aStylusIsPushedToTheScreenAtMostOncePerFrame() {
        // 触控笔 120~240Hz：一帧推一次就够，推得再勤也不会多画一帧。
        assertTrue(PaintStylusPolicy.shouldPublish(nowMs = 16L, lastPublishedMs = 0L))
        assertTrue(PaintStylusPolicy.shouldPublish(nowMs = 32L, lastPublishedMs = 16L))
        // 同一帧里的后一个点：不推（界面还在画上一帧）。
        assertFalse(PaintStylusPolicy.shouldPublish(nowMs = 8L, lastPublishedMs = 0L))
        assertFalse(PaintStylusPolicy.shouldPublish(nowMs = 15L, lastPublishedMs = 0L))
    }

    @Test
    fun theEraserEndOfTheStylusErases() {
        assertEquals(
            PaintTool.Eraser,
            PaintStylusPolicy.toolFor(PaintPointerKind.ERASER, PaintTool.Pen),
        )
        // 笔尖与手指都用当前工具。
        assertEquals(
            PaintTool.Pen,
            PaintStylusPolicy.toolFor(PaintPointerKind.STYLUS, PaintTool.Pen),
        )
        assertEquals(
            PaintTool.Shape,
            PaintStylusPolicy.toolFor(PaintPointerKind.FINGER, PaintTool.Shape),
        )
    }
}
