package com.scriptmanager.boundedcontext.scriptmanager.commandhandler

import com.machingclee.domain.util.common.interfaces.CommandHandler
import com.machingclee.domain.util.common.interfaces.EventQueue
import com.scriptmanager.boundedcontext.scriptmanager.command.pinned.UpdatePinnedWorkspaceCommand
import com.scriptmanager.boundedcontext.scriptmanager.event.PinnedWorkspaceUpdatedEvent
import com.scriptmanager.common.entity.PinnedWorkspaceDTO
import com.scriptmanager.common.entity.toDTO
import com.scriptmanager.common.exception.ScriptManagerException
import com.scriptmanager.repository.PinnedWorkspaceRepository
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component

@Component
class UpdatePinnedWorkspaceHandler(
    private val pinnedWorkspaceRepository: PinnedWorkspaceRepository
) : CommandHandler<UpdatePinnedWorkspaceCommand, PinnedWorkspaceDTO> {

    override fun handle(
        eventQueue: EventQueue,
        command: UpdatePinnedWorkspaceCommand
    ): PinnedWorkspaceDTO {
        val workspace = pinnedWorkspaceRepository.findByIdOrNull(command.id)
            ?: throw ScriptManagerException("Pinned workspace not found")
        val name = command.name.trim()
        require(name.isNotBlank()) { "Pinned workspace name cannot be blank" }

        workspace.name = name
        val saved = pinnedWorkspaceRepository.save(workspace)
        val dto = saved.toDTO()
        eventQueue.add(PinnedWorkspaceUpdatedEvent(pinnedWorkspace = dto))
        return dto
    }
}
