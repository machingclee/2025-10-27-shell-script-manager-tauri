package com.scriptmanager.boundedcontext.scriptmanager.commandhandler

import com.machingclee.domain.util.common.interfaces.CommandHandler
import com.machingclee.domain.util.common.interfaces.EventQueue
import com.scriptmanager.boundedcontext.history.service.HistoryStep
import com.scriptmanager.boundedcontext.history.service.SessionHistory
import com.scriptmanager.boundedcontext.scriptmanager.command.folder.RemoveFolderFromWorkspaceCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.historyreplay.RestoreFolderWorkspaceCommand
import com.scriptmanager.boundedcontext.scriptmanager.event.FolderRemovedFromWorkspaceEvent
import com.scriptmanager.boundedcontext.scriptmanager.snapshot.SnapshotFactory
import com.scriptmanager.common.dto.WorkspaceWithFoldersDTO
import com.scriptmanager.common.dto.toWorkspaceWithFoldersDTO
import com.scriptmanager.common.exception.ScriptManagerException
import com.scriptmanager.repository.ScriptsFolderRepository
import com.scriptmanager.repository.WorkspaceRepository
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component

@Component
class RemoveFolderFromWorkspaceHandler(
    private val folderRepository: ScriptsFolderRepository,
    private val workspaceRepository: WorkspaceRepository,
    private val history: SessionHistory,
    private val snapshots: SnapshotFactory
) : CommandHandler<RemoveFolderFromWorkspaceCommand, WorkspaceWithFoldersDTO> {

    override fun handle(eventQueue: EventQueue, command: RemoveFolderFromWorkspaceCommand): WorkspaceWithFoldersDTO {
        val orphanedRootLevelFolders = folderRepository.findAllRootLevelFolder()

        val folder = folderRepository.findByIdOrNull(command.folderId)
            ?: throw ScriptManagerException("Folder not found")

        val workspace = workspaceRepository.findByIdOrNull(folder.parentWorkspace?.id ?: -1)
            ?: throw ScriptManagerException("Workspace not found")

        // Captured before the removal: the workspace loses a slot and the root
        // level gains one at index 0.
        val workspaceFolderIds = snapshots.orderedWorkspaceFolderIds(workspace)
        val rootFolderIds = orphanedRootLevelFolders.mapNotNull { it.id }

        workspace.removeAndReorderFolder(folder)

        val reorderedFolders = orphanedRootLevelFolders.toMutableList()
        reorderedFolders.add(0, folder)
        reorderedFolders.forEachIndexed { index, f ->
            f.ordering = index
        }
        folderRepository.saveAll(reorderedFolders)

        val result = workspace.toWorkspaceWithFoldersDTO()
        eventQueue.add(
            FolderRemovedFromWorkspaceEvent(
                workspace = result,
                folderId = command.folderId
            )
        )

        history.recordHistory(
            eventQueue,
            HistoryStep(
                label = "Remove folder from workspace",
                undo = RestoreFolderWorkspaceCommand(
                    folderId = command.folderId,
                    targetWorkspaceId = workspace.id,
                    sourceWorkspaceId = null,
                    sourceOrderedFolderIds = rootFolderIds,
                    targetOrderedFolderIds = workspaceFolderIds
                ),
                redo = command
            )
        )

        return result
    }

}
