package com.scriptmanager.boundedcontext.scriptmanager.commandhandler

import com.machingclee.domain.util.common.interfaces.CommandHandler
import com.machingclee.domain.util.common.interfaces.EventQueue
import com.scriptmanager.boundedcontext.history.service.HistoryStep
import com.scriptmanager.boundedcontext.history.service.SessionHistory
import com.scriptmanager.boundedcontext.scriptmanager.command.workspace.UpdateWorkspaceCommand
import com.scriptmanager.boundedcontext.scriptmanager.event.WorkspaceUpdatedEvent
import com.scriptmanager.common.entity.Workspace
import com.scriptmanager.common.entity.WorkspaceDTO
import com.scriptmanager.common.entity.toDTO
import com.scriptmanager.common.exception.ScriptManagerException
import com.scriptmanager.repository.WorkspaceRepository
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component

@Component
class UpdateWorkspaceHandler(
    private val workspaceRepository: WorkspaceRepository,
    private val history: SessionHistory
) : CommandHandler<UpdateWorkspaceCommand, WorkspaceDTO> {

    override fun handle(eventQueue: EventQueue, command: UpdateWorkspaceCommand): WorkspaceDTO {
        val workspace = workspaceRepository.findByIdOrNull(command.id)
            ?: throw ScriptManagerException("Workspace not found")

        val oldName = workspace.name.value
        val oldOrdering = workspace.ordering
        val changed = oldName != command.name || oldOrdering != command.ordering

        workspace.name = Workspace.Name(command.name)
        workspace.ordering = command.ordering

        val result = workspaceRepository.save(workspace)
        val dto = result.toDTO()

        eventQueue.add(WorkspaceUpdatedEvent(dto))

        if (changed) {
            history.recordHistory(
                eventQueue,
                HistoryStep(
                    label = "Update workspace",
                    undo = UpdateWorkspaceCommand(id = command.id, name = oldName, ordering = oldOrdering),
                    redo = command
                )
            )
        }

        return dto
    }

}
