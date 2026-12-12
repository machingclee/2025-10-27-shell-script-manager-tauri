package com.scriptmanager.boundedcontext.scriptmanager.commandhandler.historyreplay

import com.machingclee.domain.util.common.interfaces.CommandHandler
import com.machingclee.domain.util.common.interfaces.EventQueue
import com.scriptmanager.boundedcontext.scriptmanager.command.historyreplay.RestoreFolderWorkspaceCommand
import com.scriptmanager.boundedcontext.scriptmanager.snapshot.RestoreSqlSupport
import org.springframework.stereotype.Component

/**
 * Undo of `MoveFolderToWorkspaceCommand` and
 * `RemoveFolderFromWorkspaceCommand`.
 *
 * Both prepend the folder to index 0 of the new container and renumber the old
 * one, so the reverse command alone would land it in the wrong slot. This
 * re-points the `rel_workspace_folder` link and rewrites both order lists.
 *
 * A `null` workspace id means the root level, which is the absence of a
 * `rel_workspace_folder` row.
 */
@Component
class RestoreFolderWorkspaceCommandHandler(
    private val sql: RestoreSqlSupport
) : CommandHandler<RestoreFolderWorkspaceCommand, Unit> {

    override fun handle(eventQueue: EventQueue, command: RestoreFolderWorkspaceCommand) {
        val targetWorkspaceId = command.targetWorkspaceId
        if (targetWorkspaceId != null) {
            sql.linkFolderToWorkspace(targetWorkspaceId, command.folderId)
        } else {
            sql.unlinkFolderFromWorkspace(command.folderId)
        }
        sql.flushAndClear()

        val sourceWorkspaceId = command.sourceWorkspaceId
        if (sourceWorkspaceId != null) {
            sql.reindexWorkspaceFolders(sourceWorkspaceId, command.sourceOrderedFolderIds)
        } else {
            sql.reindexRootFolders(command.sourceOrderedFolderIds)
        }

        if (targetWorkspaceId != null) {
            sql.reindexWorkspaceFolders(targetWorkspaceId, command.targetOrderedFolderIds)
        } else {
            sql.reindexRootFolders(command.targetOrderedFolderIds)
        }
    }
}
