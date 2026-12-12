package com.scriptmanager.boundedcontext.scriptmanager.commandhandler.historyreplay

import com.machingclee.domain.util.common.interfaces.CommandHandler
import com.machingclee.domain.util.common.interfaces.EventQueue
import com.scriptmanager.boundedcontext.scriptmanager.command.historyreplay.RestoreFolderTreeCommand
import com.scriptmanager.boundedcontext.scriptmanager.snapshot.RestoreSqlSupport
import org.springframework.stereotype.Component

/**
 * Undo of a `DeleteFolderCommand` (or redo of any `Create*Folder`) — puts the
 * whole subtree back verbatim: every descendant folder id, every script with
 * its tag assignments and pins, and the ordering of the container the root used
 * to sit in.
 */
@Component
class RestoreFolderTreeCommandHandler(
    private val writer: ReplayWriter,
    private val sql: RestoreSqlSupport
) : CommandHandler<RestoreFolderTreeCommand, Unit> {

    override fun handle(eventQueue: EventQueue, command: RestoreFolderTreeCommand) {
        val snapshot = command.snapshot
        writer.writeFolder(snapshot.folder)
        // Pins live at the tree root: a folder delete cascades `pinned_folder` /
        // `pinned_shell_script` and `PinningPolicy` then drops the
        // parent row, so every pin pointing into the subtree is remembered here.
        snapshot.pinnedItems.forEach(sql::insertPinnedItem)
        sql.flushAndClear()

        val root = snapshot.folder
        when {
            root.parentFolderId != null ->
                sql.reindexSubfolders(root.parentFolderId, snapshot.orderedSiblingFolderIds)

            root.parentWorkspaceId != null ->
                sql.reindexWorkspaceFolders(root.parentWorkspaceId, snapshot.orderedSiblingFolderIds)

            else -> sql.reindexRootFolders(snapshot.orderedSiblingFolderIds)
        }

        snapshot.allFolders().forEach { node ->
            sql.reindexSubfolders(node.id, node.children.map { it.id })
            sql.reindexScripts(node.id, node.scripts.map { it.id })
        }
        sql.reindexPinnedItems(snapshot.orderedPinnedItemIds)
    }
}
