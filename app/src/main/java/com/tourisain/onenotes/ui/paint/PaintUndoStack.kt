package com.tourisain.onenotes.ui.paint

/**
 * 撤销栈（笔画级 / 图层级都用它）。
 *
 * 每提交一版新内容，就把上一版压栈；撤销时退回上一版，重做时再前进一步。
 * 提交会清掉重做栈（跟别的编辑器一个规矩）。
 *
 * 纯状态机，不碰 Compose —— 可以在 JVM 单测里直接验。
 */
class PaintUndoStack<T> {
    private val undoStack = ArrayDeque<List<T>>()
    private val redoStack = ArrayDeque<List<T>>()

    /** 当前的内容。 */
    var current: List<T> = emptyList()
        private set

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    /** 提交一版新内容。内容没变就不记。 */
    fun commit(items: List<T>) {
        if (items == current) return
        undoStack.addLast(current)
        current = items
        redoStack.clear()
    }

    fun undo(): Boolean {
        val previous = undoStack.removeLastOrNull() ?: return false
        redoStack.addLast(current)
        current = previous
        return true
    }

    fun redo(): Boolean {
        val next = redoStack.removeLastOrNull() ?: return false
        undoStack.addLast(current)
        current = next
        return true
    }

    /** 载入已有内容：历史清空，从这一版开始。 */
    fun reset(items: List<T>) {
        undoStack.clear()
        redoStack.clear()
        current = items
    }
}
