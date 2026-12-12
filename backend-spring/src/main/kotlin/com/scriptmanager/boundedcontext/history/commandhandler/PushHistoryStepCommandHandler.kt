package com.scriptmanager.boundedcontext.history.commandhandler

import com.machingclee.domain.util.common.interfaces.CommandHandler
import com.machingclee.domain.util.common.interfaces.EventQueue
import com.scriptmanager.boundedcontext.history.command.PushHistoryStepCommand
import com.scriptmanager.boundedcontext.history.service.HistoryStep
import com.scriptmanager.boundedcontext.history.service.SessionHistory
import org.springframework.stereotype.Component

/**
 * The only writer that adds a step to the undo stack. A replay does not push:
 * [SessionHistory.isApplying] is set for the whole undo or redo.
 */
@Component
class PushHistoryStepCommandHandler(
    private val history: SessionHistory
) : CommandHandler<PushHistoryStepCommand, Unit> {

    override fun handle(eventQueue: EventQueue, command: PushHistoryStepCommand) {
        if (history.isApplying()) return
        history.push(
            HistoryStep(
                label = command.label,
                undo = command.undo,
                redo = command.redo
            )
        )
    }
}
