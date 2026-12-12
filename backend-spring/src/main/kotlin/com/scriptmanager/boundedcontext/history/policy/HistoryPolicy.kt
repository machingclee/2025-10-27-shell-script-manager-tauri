package com.scriptmanager.boundedcontext.history.policy

import com.machingclee.domain.util.common.interfaces.CommandBus
import com.machingclee.domain.util.common.interfaces.Invariant
import com.machingclee.domain.util.common.interfaces.Policy
import com.scriptmanager.boundedcontext.history.command.PushHistoryStepCommand
import com.scriptmanager.boundedcontext.history.event.HistoryAppliedEvent
import com.scriptmanager.boundedcontext.history.event.HistoryUndoRedoReadyEvent
import com.scriptmanager.boundedcontext.history.service.SessionHistory
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

/**
 * After a change commits, dispatch the command that remembers its undo and
 * redo. Applying an undo or redo does not push a new step: the command that
 * was stored just moves to the other stack.
 *
 * The steps arrive from the script-management context. Pushing a step is
 * [com.scriptmanager.boundedcontext.history.commandhandler.PushHistoryStepCommandHandler].
 */
@Component
class HistoryPolicy(
    private val history: SessionHistory,
    private val commandBus: CommandBus
) : Policy {

    @EventListener
    @Invariant("A committed domain command records its opposite on the session stack")
    fun onHistoryUndoRedoReady(event: HistoryUndoRedoReadyEvent) {
        commandBus.send(
            PushHistoryStepCommand(
                label = event.label,
                undoCommand = event.undoCommand,
                redoCommand = event.redoCommand,
                undo = event.undo,
                redo = event.redo
            )
        )
    }

    @EventListener
    @Invariant("An applied undo or redo moves the step to the opposite stack")
    fun onHistoryApplied(event: HistoryAppliedEvent) {
        history.commitApply(event.direction)
    }
}
