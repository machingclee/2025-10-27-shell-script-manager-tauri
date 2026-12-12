package com.scriptmanager.boundedcontext.scriptmanager.commandhandler

import com.machingclee.domain.util.common.interfaces.CommandHandler
import com.machingclee.domain.util.common.interfaces.EventQueue
import com.scriptmanager.boundedcontext.scriptmanager.command.pinned.SetPinnedItemWorkspaceCommand
import com.scriptmanager.boundedcontext.scriptmanager.event.PinnedItemWorkspaceChangedEvent
import com.scriptmanager.common.entity.PinnedWorkspaceItem
import com.scriptmanager.common.exception.ScriptManagerException
import com.scriptmanager.repository.PinnedItemRepository
import com.scriptmanager.repository.PinnedWorkspaceItemRepository
import com.scriptmanager.repository.PinnedWorkspaceRepository
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component

@Component
class SetPinnedItemWorkspaceHandler(
    private val pinnedItemRepository: PinnedItemRepository,
    private val pinnedWorkspaceRepository: PinnedWorkspaceRepository,
    private val pinnedWorkspaceItemRepository: PinnedWorkspaceItemRepository
) : CommandHandler<SetPinnedItemWorkspaceCommand, Unit> {

    override fun handle(eventQueue: EventQueue, command: SetPinnedItemWorkspaceCommand) {
        val pinnedItem = pinnedItemRepository.findByIdOrNull(command.pinnedItemId)
            ?: throw ScriptManagerException("Pinned item not found")
        val pinnedItemId = pinnedItem.id!!
        val existing = pinnedWorkspaceItemRepository.findByPinnedItemId(pinnedItemId)

        val targetWorkspaceId = command.pinnedWorkspaceId
        if (targetWorkspaceId == null) {
            // Unfile.
            existing?.let { pinnedWorkspaceItemRepository.delete(it) }
            pinnedWorkspaceItemRepository.flush()
        } else {
            pinnedWorkspaceRepository.findByIdOrNull(targetWorkspaceId)
                ?: throw ScriptManagerException("Pinned workspace not found")

            if (existing?.pinnedWorkspaceId != targetWorkspaceId) {
                existing?.let { pinnedWorkspaceItemRepository.delete(it) }
                pinnedWorkspaceItemRepository.flush()

                val nextOrdering = (
                    pinnedWorkspaceItemRepository
                        .findAllByPinnedWorkspaceIdOrderByOrderingAsc(targetWorkspaceId)
                        .maxOfOrNull { it.ordering } ?: -1
                    ) + 1
                pinnedWorkspaceItemRepository.save(
                    PinnedWorkspaceItem(
                        pinnedWorkspaceId = targetWorkspaceId,
                        pinnedItemId = pinnedItemId,
                        ordering = nextOrdering
                    )
                )
            }
        }

        eventQueue.add(
            PinnedItemWorkspaceChangedEvent(
                pinnedItemId = pinnedItemId,
                pinnedWorkspaceId = command.pinnedWorkspaceId
            )
        )
    }
}
