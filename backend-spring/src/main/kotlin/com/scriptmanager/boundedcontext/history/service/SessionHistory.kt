package com.scriptmanager.boundedcontext.history.service

import com.machingclee.domain.util.common.interfaces.Command
import com.machingclee.domain.util.common.interfaces.EventQueue
import com.scriptmanager.boundedcontext.history.event.HistoryUndoRedoReadyEvent
import org.springframework.stereotype.Service
import java.util.ArrayDeque
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/** How many undo steps a session keeps. The oldest step falls off and becomes permanent. */
const val HISTORY_LIMIT = 100

enum class HistoryDirection {
    UNDO,
    REDO
}

/** One committed library change, and the commands that put it back or replay it. */
data class HistoryStep(
    val label: String,
    val undo: Command<*>,
    val redo: Command<*>
)

data class HistoryStatus(
    val label: String,
    val canUndo: Boolean,
    val canRedo: Boolean
)

/**
 * The session's undo and redo stacks.
 *
 * One instance for the process: the main window and every markdown subwindow
 * share the library, so they share the stack. It dies when the process quits —
 * nothing here is written to the database.
 *
 * Domain handlers write here through [recordHistory]; the stack itself belongs
 * to the history context, which is why this file lives here and not beside the
 * scripts it remembers.
 *
 * All mutations are guarded by [stackLock]; applying a step is serialised by
 * [applyLock] so two rapid Cmd+Z presses (or two windows) never interleave.
 * Both are [ReentrantLock] rather than `synchronized` because
 * `spring.threads.virtual.enabled` is on: holding a monitor across DB I/O would
 * pin the virtual thread to its carrier.
 */
@Service
class SessionHistory {

    private val undoStack = ArrayDeque<HistoryStep>()
    private val redoStack = ArrayDeque<HistoryStep>()
    private val stackLock = ReentrantLock()
    private val applyLock = ReentrantLock()
    private val applying = AtomicInteger(0)

    /** True while an undo or redo command is being applied, so it does not record itself. */
    fun isApplying(): Boolean = applying.get() > 0

    /**
     * Queue a step's undo and redo commands. The session stack receives them only
     * after this command's transaction commits (`HistoryPolicy`).
     *
     * This is the seam the domain handlers use. A command applied by undo or redo
     * records nothing — [isApplying] is true for the whole replay, so the step it
     * came from just changes stacks.
     */
    fun recordHistory(eventQueue: EventQueue, step: HistoryStep) {
        if (isApplying()) return
        eventQueue.addTransactional(
            HistoryUndoRedoReadyEvent(
                label = step.label,
                undoCommand = step.undo::class.simpleName ?: "Unknown",
                redoCommand = step.redo::class.simpleName ?: "Unknown",
                undo = step.undo,
                redo = step.redo
            )
        )
    }

    fun beginApply() {
        applying.incrementAndGet()
    }

    fun endApply() {
        applying.updateAndGet { current -> if (current > 0) current - 1 else 0 }
    }

    /** The step Cmd+Z or Cmd+Y would apply, without removing it. */
    fun peek(direction: HistoryDirection): HistoryStep? = stackLock.withLock {
        when (direction) {
            HistoryDirection.UNDO -> undoStack.peekLast()
            HistoryDirection.REDO -> redoStack.peekLast()
        }
    }

    fun currentStatus(): HistoryStatus = stackLock.withLock {
        HistoryStatus(
            label = undoStack.peekLast()?.label ?: "",
            canUndo = undoStack.isNotEmpty(),
            canRedo = redoStack.isNotEmpty()
        )
    }

    /**
     * What the stacks will hold once [direction] has moved its step across.
     * Computed before the post-commit listener actually moves it.
     */
    fun statusAfter(direction: HistoryDirection): HistoryStatus = stackLock.withLock {
        val step = when (direction) {
            HistoryDirection.UNDO -> undoStack.peekLast()
            HistoryDirection.REDO -> redoStack.peekLast()
        }
        if (step == null) {
            return@withLock HistoryStatus(
                label = "",
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        when (direction) {
            HistoryDirection.UNDO -> HistoryStatus(
                label = step.label,
                canUndo = undoStack.size > 1,
                canRedo = true
            )

            HistoryDirection.REDO -> HistoryStatus(
                label = step.label,
                canUndo = true,
                canRedo = redoStack.size > 1
            )
        }
    }

    /** Remember a committed change. A new change drops the redo stack. */
    fun push(step: HistoryStep) = stackLock.withLock {
        redoStack.clear()
        undoStack.addLast(step)
        while (undoStack.size > HISTORY_LIMIT) {
            undoStack.removeFirst()
        }
    }

    /** The post-commit half of undo/redo: the step changes stacks. */
    fun commitApply(direction: HistoryDirection) = stackLock.withLock {
        val from = if (direction == HistoryDirection.UNDO) undoStack else redoStack
        val to = if (direction == HistoryDirection.UNDO) redoStack else undoStack
        from.pollLast()?.let(to::addLast)
    }

    /**
     * Run [block] only after the previous undo or redo has finished, including
     * the listener that moves the step.
     */
    fun <T> runExclusive(block: () -> T): T = applyLock.withLock(block)

    /** Test aid: the process-wide stacks start empty for each case. */
    fun clear() = stackLock.withLock {
        undoStack.clear()
        redoStack.clear()
        applying.set(0)
    }
}
