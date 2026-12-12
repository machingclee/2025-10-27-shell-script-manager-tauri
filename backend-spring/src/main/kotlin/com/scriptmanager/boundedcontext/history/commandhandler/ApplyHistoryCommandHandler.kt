package com.scriptmanager.boundedcontext.history.commandhandler

import com.machingclee.domain.util.common.interfaces.Command
import com.machingclee.domain.util.common.interfaces.CommandBus
import com.machingclee.domain.util.common.interfaces.CommandHandler
import com.machingclee.domain.util.common.interfaces.EventQueue
import com.scriptmanager.boundedcontext.history.command.ApplyHistoryCommand
import com.scriptmanager.boundedcontext.history.event.HistoryAppliedEvent
import com.scriptmanager.boundedcontext.history.service.HistoryDirection
import com.scriptmanager.boundedcontext.history.service.HistoryStatus
import com.scriptmanager.boundedcontext.history.service.SessionHistory
import com.scriptmanager.common.exception.HistoryEmptyException
import org.springframework.stereotype.Component

/**
 * Apply the latest undo or redo step by sending the command that was stored for
 * it.
 *
 * The nested `commandBus.send(...)` joins the transaction this command opened
 * (the bus treats it as nested because a request id is in the MDC and a
 * transaction is active), so the replay and the stack move commit together. The
 * replay handlers never call `recordHistory`, so applying a step cannot push a
 * new opposite; the step simply changes stacks once the transaction commits.
 */
@Component
class ApplyHistoryCommandHandler(
    private val history: SessionHistory,
    private val commandBus: CommandBus
) : CommandHandler<ApplyHistoryCommand, HistoryStatus> {

    override fun handle(eventQueue: EventQueue, command: ApplyHistoryCommand): HistoryStatus {
        val step = history.peek(command.direction) ?: throw HistoryEmptyException(
            when (command.direction) {
                HistoryDirection.UNDO -> "Nothing to undo"
                HistoryDirection.REDO -> "Nothing to redo"
            }
        )

        val status = history.statusAfter(command.direction)
        history.beginApply()
        try {
            // Star projection on HistoryStep.undo/redo: the concrete result type is
            // irrelevant here, only the side effect matters.
            @Suppress("UNCHECKED_CAST")
            commandBus.send(
                (if (command.direction == HistoryDirection.UNDO) step.undo else step.redo) as Command<Any?>
            )
            eventQueue.addTransactional(HistoryAppliedEvent(command.direction))
        } finally {
            history.endApply()
        }
        return status
    }
}
