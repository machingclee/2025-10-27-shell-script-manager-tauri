package com.scriptmanager.boundedcontext.scriptmanager.commandhandler

import com.machingclee.domain.util.common.interfaces.CommandHandler
import com.machingclee.domain.util.common.interfaces.EventQueue
import com.scriptmanager.boundedcontext.history.service.HistoryStep
import com.scriptmanager.boundedcontext.history.service.SessionHistory
import com.scriptmanager.boundedcontext.scriptmanager.command.workspace.ReorderWorkspacesCommand
import com.scriptmanager.boundedcontext.scriptmanager.event.WorkspacesReorderedEvent
import com.scriptmanager.common.entity.toDTO
import com.scriptmanager.common.exception.ScriptManagerException
import com.scriptmanager.repository.WorkspaceRepository
import org.springframework.stereotype.Component

@Component
class ReorderWorkspacesHandler(
    private val workspaceRepository: WorkspaceRepository,
    private val history: SessionHistory
) : CommandHandler<ReorderWorkspacesCommand, Unit> {

    override fun handle(eventQueue: EventQueue, command: ReorderWorkspacesCommand) {
        val workspaces = workspaceRepository.findAll().sortedBy { it.ordering }

        // Validate indices
        if (command.fromIndex < 0 || command.fromIndex >= workspaces.size ||
            command.toIndex < 0 || command.toIndex >= workspaces.size
        ) {
            throw ScriptManagerException("Invalid indices")
        }

        // Reorder the workspaces
        val movedWorkspace = workspaces[command.fromIndex]
        val reordered = workspaces.toMutableList()
        reordered.removeAt(command.fromIndex)
        reordered.add(command.toIndex, movedWorkspace)

        // Update ordering values
        reordered.forEachIndexed { index, workspace ->
            workspace.ordering = index
        }
        workspaceRepository.saveAll(reordered)

        eventQueue.add(
            WorkspacesReorderedEvent(
                workspace = movedWorkspace.toDTO(),
                fromIndex = command.fromIndex,
                toIndex = command.toIndex
            )
        )

        if (command.fromIndex != command.toIndex) {
            history.recordHistory(
                eventQueue,
                HistoryStep(
                    label = "Reorder workspaces",
                    undo = ReorderWorkspacesCommand(
                        fromIndex = command.toIndex,
                        toIndex = command.fromIndex
                    ),
                    redo = command
                )
            )
        }
        //return movedWorkspace.toDTO()
    }

}
