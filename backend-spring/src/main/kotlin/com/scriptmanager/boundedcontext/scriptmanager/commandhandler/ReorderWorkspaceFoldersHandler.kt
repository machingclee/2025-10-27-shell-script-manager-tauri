package com.scriptmanager.boundedcontext.scriptmanager.commandhandler

import com.machingclee.domain.util.common.interfaces.CommandHandler
import com.machingclee.domain.util.common.interfaces.EventQueue
import com.scriptmanager.boundedcontext.history.service.HistoryStep
import com.scriptmanager.boundedcontext.history.service.SessionHistory
import com.scriptmanager.boundedcontext.scriptmanager.command.workspace.ReorderWorkspaceFoldersCommand
import com.scriptmanager.boundedcontext.scriptmanager.event.WorkspaceFoldersReorderedEvent
import com.scriptmanager.common.entity.toDTO
import com.scriptmanager.common.exception.ScriptManagerException
import com.scriptmanager.repository.ScriptsFolderRepository
import com.scriptmanager.repository.WorkspaceRepository
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component

@Component
class ReorderWorkspaceFoldersHandler(
    private val workspaceRepository: WorkspaceRepository,
    private val folderRepository: ScriptsFolderRepository,
    private val history: SessionHistory
) : CommandHandler<ReorderWorkspaceFoldersCommand, Unit> {

    override fun handle(eventQueue: EventQueue, command: ReorderWorkspaceFoldersCommand) {
        val workspace = workspaceRepository.findByIdOrNull(command.workspaceId)
            ?: throw ScriptManagerException("Workspace not found")

        val folders = workspace.folders.sortedBy { it.ordering }.toMutableList()

        // Validate indices
        if (command.fromIndex < 0 || command.fromIndex >= folders.size ||
            command.toIndex < 0 || command.toIndex >= folders.size
        ) {
            throw ScriptManagerException("Invalid indices")
        }

        // Reorder the folders
        val movedFolder = folders[command.fromIndex]
        folders.removeAt(command.fromIndex)
        folders.add(command.toIndex, movedFolder)

        // Update ordering values
        folders.forEachIndexed { index, folder ->
            folder.ordering = index
        }
        folderRepository.saveAll(folders)

        eventQueue.add(
            WorkspaceFoldersReorderedEvent(
                workspaceId = command.workspaceId,
                movedFolder = movedFolder.toDTO(),
                fromIndex = command.fromIndex,
                toIndex = command.toIndex
            )
        )

        if (command.fromIndex != command.toIndex) {
            history.recordHistory(
                eventQueue,
                HistoryStep(
                    label = "Reorder workspace folders",
                    undo = ReorderWorkspaceFoldersCommand(
                        workspaceId = command.workspaceId,
                        fromIndex = command.toIndex,
                        toIndex = command.fromIndex
                    ),
                    redo = command
                )
            )
        }
        //return movedFolder.toDTO()
    }

}
