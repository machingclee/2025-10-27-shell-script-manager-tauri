package com.scriptmanager.boundedcontext.scriptmanager.commandhandler

import com.machingclee.domain.util.common.interfaces.CommandHandler
import com.machingclee.domain.util.common.interfaces.EventQueue
import com.scriptmanager.boundedcontext.scriptmanager.command.pinned.CreatePinnedWorkspaceCommand
import com.scriptmanager.boundedcontext.scriptmanager.event.PinnedWorkspaceCreatedEvent
import com.scriptmanager.common.entity.PinnedWorkspace
import com.scriptmanager.common.entity.PinnedWorkspaceDTO
import com.scriptmanager.common.entity.toDTO
import com.scriptmanager.repository.PinnedWorkspaceRepository
import org.springframework.stereotype.Component

@Component
class CreatePinnedWorkspaceHandler(
    private val pinnedWorkspaceRepository: PinnedWorkspaceRepository
) : CommandHandler<CreatePinnedWorkspaceCommand, PinnedWorkspaceDTO> {

    override fun handle(
        eventQueue: EventQueue,
        command: CreatePinnedWorkspaceCommand
    ): PinnedWorkspaceDTO {
        val name = command.name.trim()
        require(name.isNotBlank()) { "Pinned workspace name cannot be blank" }

        val nextOrdering =
            (pinnedWorkspaceRepository.findAllOrderByOrdering().maxOfOrNull { it.ordering } ?: -1) + 1
        val saved = pinnedWorkspaceRepository.save(
            PinnedWorkspace(name = name, ordering = nextOrdering)
        )
        val dto = saved.toDTO()
        eventQueue.add(PinnedWorkspaceCreatedEvent(pinnedWorkspace = dto))
        return dto
    }
}
