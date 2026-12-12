package com.scriptmanager.boundedcontext.scriptmanager.commandhandler

import com.machingclee.domain.util.common.interfaces.CommandHandler
import com.machingclee.domain.util.common.interfaces.EventQueue
import com.scriptmanager.boundedcontext.history.service.HistoryStep
import com.scriptmanager.boundedcontext.history.service.SessionHistory
import com.scriptmanager.boundedcontext.scriptmanager.command.folder.MoveFolderToWorkspaceCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.historyreplay.RestoreFolderWorkspaceCommand
import com.scriptmanager.boundedcontext.scriptmanager.event.FolderAddedToWorkspaceEvent
import com.scriptmanager.boundedcontext.scriptmanager.snapshot.SnapshotFactory
import com.scriptmanager.common.dto.WorkspaceWithFoldersDTO
import com.scriptmanager.common.dto.toWorkspaceWithFoldersDTO
import com.scriptmanager.common.exception.ScriptManagerException
import com.scriptmanager.repository.ScriptsFolderRepository
import com.scriptmanager.repository.WorkspaceRepository
import jakarta.persistence.EntityManager
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component

@Component
class MoveFolderToWorkspaceHandler(
    private val folderRepository: ScriptsFolderRepository,
    private val workspaceRepository: WorkspaceRepository,
    private val entityManager: EntityManager,
    private val history: SessionHistory,
    private val snapshots: SnapshotFactory
) : CommandHandler<MoveFolderToWorkspaceCommand, WorkspaceWithFoldersDTO> {

    override fun handle(eventQueue: EventQueue, command: MoveFolderToWorkspaceCommand): WorkspaceWithFoldersDTO {
        val folder = folderRepository.findByIdOrNull(command.folderId)
            ?: throw ScriptManagerException("Folder not found")
        val newWorkspace = workspaceRepository.findByIdOrNull(command.workspaceId)
            ?: throw ScriptManagerException("Workspace not found")

        val originalParentWorkspaceId = folder.parentWorkspace?.id
        val originalParentWorkspace = workspaceRepository.findByIdOrNull(originalParentWorkspaceId ?: -1)
        // Captured before the move: both containers are renumbered by it.
        val originalFolderIds = if (originalParentWorkspace != null) {
            snapshots.orderedWorkspaceFolderIds(originalParentWorkspace)
        } else {
            snapshots.orderedRootFolderIds()
        }
        val moved = originalParentWorkspaceId != newWorkspace.id

        if (originalParentWorkspace != null) {
            originalParentWorkspace.removeAndReorderFolder(folder)
            entityManager.flush()
            entityManager.refresh(originalParentWorkspace)
        }

        newWorkspace.addAndReorderFolder(folder)
        folder.ordering = -1
        entityManager.flush()
        entityManager.refresh(newWorkspace)

        newWorkspace.resetFolderOrders()
        originalParentWorkspace?.resetFolderOrders()

        val result = newWorkspace.toWorkspaceWithFoldersDTO()
        eventQueue.add(FolderAddedToWorkspaceEvent(result))

        if (moved) {
            history.recordHistory(
                eventQueue,
                HistoryStep(
                    label = "Move folder to workspace",
                    undo = RestoreFolderWorkspaceCommand(
                        folderId = command.folderId,
                        targetWorkspaceId = originalParentWorkspaceId,
                        sourceWorkspaceId = newWorkspace.id,
                        sourceOrderedFolderIds = snapshots.orderedWorkspaceFolderIds(newWorkspace),
                        targetOrderedFolderIds = originalFolderIds
                    ),
                    redo = command
                )
            )
        }

        return result
    }

}
