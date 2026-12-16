package com.tourisain.onenotes.ui.paint

import com.tourisain.onenotes.domain.model.PaintPoint
import com.tourisain.onenotes.domain.model.PaintStroke
import com.tourisain.onenotes.domain.model.PaintTool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaintUndoStackTest {
    private fun stroke(x: Float) = PaintStroke(
        points = listOf(PaintPoint(x = x, y = 0f, pressure = 1f, timeMs = 0L)),
        color = 0xFF1D1B18.toInt(),
        width = 6f,
        tool = PaintTool.Pen,
    )

    @Test
    fun freshStackHasNothingToUndoOrRedo() {
        val stack = PaintUndoStack<PaintStroke>()

        assertFalse(stack.canUndo)
        assertFalse(stack.canRedo)
        assertEquals(emptyList<PaintStroke>(), stack.current)
    }

    @Test
    fun commitBecomesUndoable() {
        val stack = PaintUndoStack<PaintStroke>()
        val first = listOf(stroke(1f))

        stack.commit(first)

        assertTrue(stack.canUndo)
        assertFalse(stack.canRedo)
        assertEquals(first, stack.current)
    }

    @Test
    fun undoGoesBackToThePreviousVersion() {
        val stack = PaintUndoStack<PaintStroke>()
        val first = listOf(stroke(1f))
        val second = first + stroke(2f)
        stack.commit(first)
        stack.commit(second)

        assertTrue(stack.undo())

        assertEquals(first, stack.current)
        assertTrue(stack.canRedo)
    }

    @Test
    fun redoMovesForwardAgain() {
        val stack = PaintUndoStack<PaintStroke>()
        val first = listOf(stroke(1f))
        val second = first + stroke(2f)
        stack.commit(first)
        stack.commit(second)
        stack.undo()

        assertTrue(stack.redo())

        assertEquals(second, stack.current)
        assertFalse(stack.canRedo)
    }

    @Test
    fun drawingAfterUndoDropsTheRedoHistory() {
        val stack = PaintUndoStack<PaintStroke>()
        val first = listOf(stroke(1f))
        stack.commit(first)
        stack.undo()
        assertTrue(stack.canRedo)

        stack.commit(listOf(stroke(9f)))

        assertFalse(stack.canRedo)
    }

    @Test
    fun undoAndRedoFailWhenThereIsNothingToMove() {
        val stack = PaintUndoStack<PaintStroke>()

        assertFalse(stack.undo())
        assertFalse(stack.redo())
    }

    @Test
    fun committingTheSameContentIsNotRecorded() {
        val stack = PaintUndoStack<PaintStroke>()
        val first = listOf(stroke(1f))
        stack.commit(first)

        stack.commit(first)

        // 同样的内容不该多记一次：撤一次回到空白，再撤就没了
        assertTrue(stack.undo())
        assertEquals(emptyList<PaintStroke>(), stack.current)
        assertFalse(stack.undo())
    }

    @Test
    fun resetDropsAllHistory() {
        val stack = PaintUndoStack<PaintStroke>()
        stack.commit(listOf(stroke(1f)))
        stack.commit(listOf(stroke(1f), stroke(2f)))
        assertTrue(stack.canUndo)

        stack.reset(listOf(stroke(5f)))

        assertFalse(stack.canUndo)
        assertFalse(stack.canRedo)
        assertEquals(listOf(stroke(5f)), stack.current)
    }
}
