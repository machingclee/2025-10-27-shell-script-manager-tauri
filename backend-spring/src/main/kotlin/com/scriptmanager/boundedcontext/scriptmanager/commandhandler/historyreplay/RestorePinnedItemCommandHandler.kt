package com.scriptmanager.boundedcontext.scriptmanager.commandhandler.historyreplay

import com.machingclee.domain.util.common.interfaces.CommandHandler
import com.machingclee.domain.util.common.interfaces.EventQueue
import com.scriptmanager.boundedcontext.scriptmanager.command.historyreplay.RestorePinnedItemCommand
import com.scriptmanager.boundedcontext.scriptmanager.snapshot.RestoreSqlSupport
import org.springframework.stereotype.Component

/**
 * Undo of `UnpinItemCommand`, or redo of `PinFolderCommand` /
 * `PinShellScriptCommand`: re-insert the `pinned_item` with its original id,
 * the matching `pinned_folder` / `pinned_shell_script` row, and the pinned
 * folder it was filed in, then restore the full pin order.
 */
@Component
class RestorePinnedItemCommandHandler(
    private val sql: RestoreSqlSupport
) : CommandHandler<RestorePinnedItemCommand, Unit> {

    override fun handle(eventQueue: EventQueue, command: RestorePinnedItemCommand) {
        sql.insertPinnedItem(command.snapshot)
        sql.flushAndClear()
        sql.reindexPinnedItems(command.orderedPinnedItemIds)
    }
}
