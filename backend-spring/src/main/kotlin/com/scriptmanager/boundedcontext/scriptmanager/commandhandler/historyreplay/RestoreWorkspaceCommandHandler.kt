package com.scriptmanager.boundedcontext.scriptmanager.commandhandler.historyreplay

import com.machingclee.domain.util.common.interfaces.CommandHandler
import com.machingclee.domain.util.common.interfaces.EventQueue
import com.scriptmanager.boundedcontext.scriptmanager.command.historyreplay.RestoreWorkspaceCommand
import com.scriptmanager.boundedcontext.scriptmanager.snapshot.RestoreSqlSupport
import org.springframework.stereotype.Component

/**
 * Undo of a `DeleteWorkspaceCommand` (or redo of `CreateWorkspaceCommand`) —
 * puts the workspace back with its status links, every folder in it, every
 * script, every tag assignment and every pin, plus the workspace order.
 */
@Component
class RestoreWorkspaceCommandHandler(
    private val writer: ReplayWriter,
    private val sql: RestoreSqlSupport
) : CommandHandler<RestoreWorkspaceCommand, Unit> {

    override fun handle(eventQueue: EventQueue, command: RestoreWorkspaceCommand) {
        val snapshot = command.snapshot
        writer.writeWorkspace(snapshot)
        sql.flushAndClear()

        sql.reindexWorkspaces(snapshot.orderedSiblingWorkspaceIds)
        sql.reindexWorkspaceFolders(snapshot.id, snapshot.folders.map { it.id })
        snapshot.allFolders().forEach { node ->
            sql.reindexSubfolders(node.id, node.children.map { it.id })
            sql.reindexScripts(node.id, node.scripts.map { it.id })
        }
        sql.reindexPinnedItems(snapshot.orderedPinnedItemIds)
    }
}
