package com.scriptmanager.boundedcontext.scriptmanager.commandhandler.historyreplay

import com.machingclee.domain.util.common.interfaces.CommandHandler
import com.machingclee.domain.util.common.interfaces.EventQueue
import com.scriptmanager.boundedcontext.scriptmanager.command.historyreplay.RestoreScriptLocationCommand
import com.scriptmanager.boundedcontext.scriptmanager.snapshot.RestoreSqlSupport
import org.springframework.stereotype.Component

/**
 * Undo of `MoveScriptToFolderCommand`.
 *
 * A move prepends the script to index 0 and renumbers both folders, so calling
 * the reverse move would drop it at the top of the original folder. This
 * re-points the folder link and then rewrites *both* order lists from the
 * snapshot, so the exact source and target layout comes back.
 */
@Component
class RestoreScriptLocationCommandHandler(
    private val sql: RestoreSqlSupport
) : CommandHandler<RestoreScriptLocationCommand, Unit> {

    override fun handle(eventQueue: EventQueue, command: RestoreScriptLocationCommand) {
        // Relocate first: the re-index below must see the script in its
        // destination and no longer in its source.
        sql.linkScriptToFolder(command.targetFolderId, command.scriptId)
        sql.flushAndClear()

        sql.reindexScripts(command.sourceFolderId, command.sourceOrderedScriptIds)
        sql.reindexScripts(command.targetFolderId, command.targetOrderedScriptIds)
    }
}
