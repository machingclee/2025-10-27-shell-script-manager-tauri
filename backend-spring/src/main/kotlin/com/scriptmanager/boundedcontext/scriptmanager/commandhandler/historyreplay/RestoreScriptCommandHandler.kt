package com.scriptmanager.boundedcontext.scriptmanager.commandhandler.historyreplay

import com.machingclee.domain.util.common.interfaces.CommandHandler
import com.machingclee.domain.util.common.interfaces.EventQueue
import com.scriptmanager.boundedcontext.scriptmanager.command.historyreplay.RestoreScriptCommand
import com.scriptmanager.boundedcontext.scriptmanager.snapshot.RestoreSqlSupport
import org.springframework.stereotype.Component

/**
 * Undo of a `Delete*Script` (or redo of a `Create*`) — puts the row back under
 * its original id so tags, pins, `[script:<id>]` references and the execution
 * history (`historical_shell_script` has no FK) all line up again.
 */
@Component
class RestoreScriptCommandHandler(
    private val writer: ReplayWriter,
    private val sql: RestoreSqlSupport
) : CommandHandler<RestoreScriptCommand, Unit> {

    override fun handle(eventQueue: EventQueue, command: RestoreScriptCommand) {
        val snapshot = command.snapshot
        writer.writeScript(snapshot)
        sql.flushAndClear()
        sql.reindexScripts(snapshot.parentFolderId, snapshot.orderedSiblingScriptIds)
        sql.reindexPinnedItems(snapshot.orderedPinnedItemIds)
    }
}
