package com.scriptmanager.boundedcontext.scriptmanager.commandhandler.historyreplay

import com.machingclee.domain.util.common.interfaces.CommandHandler
import com.machingclee.domain.util.common.interfaces.EventQueue
import com.scriptmanager.boundedcontext.scriptmanager.command.historyreplay.RestoreTagCommand
import com.scriptmanager.boundedcontext.scriptmanager.snapshot.RestoreSqlSupport
import org.springframework.stereotype.Component

/** Undo of `DeleteTagCommand`, or redo of `CreateTagCommand`, under the original id. */
@Component
class RestoreTagCommandHandler(
    private val sql: RestoreSqlSupport
) : CommandHandler<RestoreTagCommand, Unit> {

    override fun handle(eventQueue: EventQueue, command: RestoreTagCommand) {
        val snapshot = command.snapshot
        sql.clearTagRow(snapshot.id)
        sql.insertTag(snapshot)
        sql.flushAndClear()
    }
}
