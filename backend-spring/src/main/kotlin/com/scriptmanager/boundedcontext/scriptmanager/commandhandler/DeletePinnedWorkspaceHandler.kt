package com.scriptmanager.boundedcontext.scriptmanager.commandhandler

import com.machingclee.domain.util.common.interfaces.CommandHandler
import com.machingclee.domain.util.common.interfaces.EventQueue
import com.scriptmanager.boundedcontext.scriptmanager.command.pinned.DeletePinnedWorkspaceCommand
import com.scriptmanager.boundedcontext.scriptmanager.event.PinnedWorkspaceDeletedEvent
import com.scriptmanager.boundedcontext.scriptmanager.queryhandler.PinnedItemAssembler
import com.scriptmanager.common.entity.toDTO
import com.scriptmanager.common.exception.ScriptManagerException
import com.scriptmanager.repository.PinnedItemRepository
import com.scriptmanager.repository.PinnedWorkspaceItemRepository
import com.scriptmanager.repository.PinnedWorkspaceRepository
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component

@Component
class DeletePinnedWorkspaceHandler(
    private val pinnedWorkspaceRepository: PinnedWorkspaceRepository,
    private val pinnedWorkspaceItemRepository: PinnedWorkspaceItemRepository,
    private val pinnedItemRepository: PinnedItemRepository,
    private val pinnedItemAssembler: PinnedItemAssembler
) : CommandHandler<DeletePinnedWorkspaceCommand, Unit> {

    override fun handle(eventQueue: EventQueue, command: DeletePinnedWorkspaceCommand) {
        val workspace = pinnedWorkspaceRepository.findByIdOrNull(command.pinnedWorkspaceId)
            ?: throw ScriptManagerException("Pinned workspace not found")
        val dto = workspace.toDTO()

        // Captured before the delete, because the rows are gone afterwards:
        // PinningPolicy refuses the delete when this is not empty, which
        // rolls the transaction back.
        val containedItems = pinnedItemAssembler.assemble(
            pinnedWorkspaceItemRepository
                .findAllByPinnedWorkspaceIdOrderByOrderingAsc(command.pinnedWorkspaceId)
                .mapNotNull { pinnedItemRepository.findByIdOrNull(it.pinnedItemId) }
        )

        // Only the join rows cascade away: the pins themselves survive and
        // reappear in the unfiled list.
        pinnedWorkspaceRepository.delete(workspace)
        pinnedWorkspaceRepository.flush()

        val remaining = pinnedWorkspaceRepository.findAllOrderByOrdering()
        remaining.forEachIndexed { index, item ->
            item.ordering = index
        }
        pinnedWorkspaceRepository.saveAll(remaining)

        eventQueue.add(
            PinnedWorkspaceDeletedEvent(pinnedWorkspace = dto, pinnedItems = containedItems)
        )
    }
}
