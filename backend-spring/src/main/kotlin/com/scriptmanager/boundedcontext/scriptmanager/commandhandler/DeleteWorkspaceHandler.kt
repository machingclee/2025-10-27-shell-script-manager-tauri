package com.scriptmanager.boundedcontext.scriptmanager.commandhandler

import com.machingclee.domain.util.common.interfaces.CommandHandler
import com.machingclee.domain.util.common.interfaces.EventQueue
import com.scriptmanager.boundedcontext.history.service.HistoryStep
import com.scriptmanager.boundedcontext.history.service.SessionHistory
import com.scriptmanager.boundedcontext.scriptmanager.command.historyreplay.RestoreWorkspaceCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.workspace.DeleteWorkspaceCommand
import com.scriptmanager.boundedcontext.scriptmanager.event.FolderDeletedEvent
import com.scriptmanager.boundedcontext.scriptmanager.event.ScriptDeletedEvent
import com.scriptmanager.boundedcontext.scriptmanager.event.WorkspaceDeletedEvent
import com.scriptmanager.boundedcontext.scriptmanager.snapshot.SnapshotFactory
import com.scriptmanager.common.entity.toDTO
import com.scriptmanager.common.exception.ScriptManagerException
import com.scriptmanager.repository.WorkspaceRepository
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component

@Component
class DeleteWorkspaceHandler(
    private val workspaceRepository: WorkspaceRepository,
    private val history: SessionHistory,
    private val snapshots: SnapshotFactory
) : CommandHandler<DeleteWorkspaceCommand, Unit> {

    override fun handle(eventQueue: EventQueue, command: DeleteWorkspaceCommand) {
        val workspace = workspaceRepository.findByIdOrNull(command.id)
            ?: throw ScriptManagerException("Workspace not found")

        // Captured before the cascade removes the folders, scripts and pins.
        val snapshot = snapshots.workspace(workspace)

        val allfolders = workspace.folders.flatMap { it.getAllSubfolders() }
        val allscripts = workspace.folders.flatMap { it.getAllShellScripts() }
        val allChildrenDeletedEvents = allfolders.map {
            FolderDeletedEvent(
                folder = it.toDTO()
            )
        }
        val allScriptsDeletedEvent = allscripts.map {
            ScriptDeletedEvent(
                folderId = it.folder.id!!,
                script = it.script.toDTO()
            )
        }
        workspaceRepository.deleteById(workspace.id!!)
        // Reorder remaining workspaces
        val remainingWorkspaces = workspaceRepository.findAll().sortedBy { it.ordering }
        remainingWorkspaces.forEachIndexed { index, w ->
            w.ordering = index
        }
        workspaceRepository.saveAll(remainingWorkspaces)
        eventQueue.add(WorkspaceDeletedEvent(command.id))
        eventQueue.addAll(allChildrenDeletedEvents)
        eventQueue.addAll(allScriptsDeletedEvent)

        history.recordHistory(
            eventQueue,
            HistoryStep(
                label = "Delete workspace",
                undo = RestoreWorkspaceCommand(snapshot),
                redo = command
            )
        )
    }

}
