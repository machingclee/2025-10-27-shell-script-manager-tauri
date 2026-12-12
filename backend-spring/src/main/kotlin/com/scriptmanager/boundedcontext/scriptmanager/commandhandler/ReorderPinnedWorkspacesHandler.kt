package com.scriptmanager.boundedcontext.scriptmanager.commandhandler

import com.machingclee.domain.util.common.interfaces.CommandHandler
import com.machingclee.domain.util.common.interfaces.EventQueue
import com.scriptmanager.boundedcontext.scriptmanager.command.pinned.ReorderPinnedWorkspacesCommand
import com.scriptmanager.boundedcontext.scriptmanager.event.PinnedWorkspacesReorderedEvent
import com.scriptmanager.common.exception.ScriptManagerException
import com.scriptmanager.repository.PinnedWorkspaceRepository
import org.springframework.stereotype.Component

@Component
class ReorderPinnedWorkspacesHandler(
    private val pinnedWorkspaceRepository: PinnedWorkspaceRepository
) : CommandHandler<ReorderPinnedWorkspacesCommand, Unit> {

    override fun handle(eventQueue: EventQueue, command: ReorderPinnedWorkspacesCommand) {
        val workspaces = pinnedWorkspaceRepository.findAllOrderByOrdering().toMutableList()
        if (command.fromIndex < 0 || command.fromIndex >= workspaces.size ||
            command.toIndex < 0 || command.toIndex >= workspaces.size
        ) {
            throw ScriptManagerException("Invalid indices")
        }

        val moved = workspaces.removeAt(command.fromIndex)
        workspaces.add(command.toIndex, moved)
        workspaces.forEachIndexed { index, workspace ->
            workspace.ordering = index
        }
        pinnedWorkspaceRepository.saveAll(workspaces)

        eventQueue.add(
            PinnedWorkspacesReorderedEvent(
                fromIndex = command.fromIndex,
                toIndex = command.toIndex
            )
        )
    }
}
