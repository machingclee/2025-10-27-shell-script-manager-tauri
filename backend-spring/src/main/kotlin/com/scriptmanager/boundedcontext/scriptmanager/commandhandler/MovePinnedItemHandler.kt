package com.scriptmanager.boundedcontext.scriptmanager.commandhandler

import com.machingclee.domain.util.common.interfaces.CommandHandler
import com.machingclee.domain.util.common.interfaces.EventQueue
import com.scriptmanager.boundedcontext.scriptmanager.command.pinned.MovePinnedItemCommand
import com.scriptmanager.boundedcontext.scriptmanager.event.PinnedItemMovedEvent
import com.scriptmanager.common.entity.PinnedItem
import com.scriptmanager.common.entity.PinnedWorkspaceItem
import com.scriptmanager.common.exception.ScriptManagerException
import com.scriptmanager.repository.PinnedItemRepository
import com.scriptmanager.repository.PinnedWorkspaceItemRepository
import com.scriptmanager.repository.PinnedWorkspaceRepository
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component

/**
 * Cross-group drag placement. Membership is 1:1, so the pin's single membership
 * row moves with it: the source group loses it, the target group gets it at
 * [MovePinnedItemCommand.insertIndex] and both lists are re-indexed.
 *
 * Moving onto the unfiled list removes the membership.
 */
@Component
class MovePinnedItemHandler(
    private val pinnedItemRepository: PinnedItemRepository,
    private val pinnedWorkspaceRepository: PinnedWorkspaceRepository,
    private val pinnedWorkspaceItemRepository: PinnedWorkspaceItemRepository
) : CommandHandler<MovePinnedItemCommand, Unit> {

    override fun handle(eventQueue: EventQueue, command: MovePinnedItemCommand) {
        val pinnedItem = pinnedItemRepository.findByIdOrNull(command.pinnedItemId)
            ?: throw ScriptManagerException("Pinned item not found")
        val pinnedItemId = pinnedItem.id!!

        if (command.toWorkspaceId != null) {
            pinnedWorkspaceRepository.findByIdOrNull(command.toWorkspaceId)
                ?: throw ScriptManagerException("Pinned workspace not found")
        }

        val membership = pinnedWorkspaceItemRepository.findByPinnedItemId(pinnedItemId)
        val movedAcrossGroups =
            command.fromWorkspaceId != null &&
                command.fromWorkspaceId != command.toWorkspaceId

        if (membership != null && (command.toWorkspaceId == null || movedAcrossGroups)) {
            // Unfiling, or leaving the source group for a different one.
            pinnedWorkspaceItemRepository.delete(membership)
            pinnedWorkspaceItemRepository.flush()
        }

        if (command.toWorkspaceId == null) {
            insertIntoUnfiled(pinnedItem, command.insertIndex)
        } else {
            insertIntoWorkspace(pinnedItemId, command.toWorkspaceId, command.insertIndex)
            reindexWorkspace(command.fromWorkspaceId, command.toWorkspaceId)
        }

        eventQueue.add(
            PinnedItemMovedEvent(
                pinnedItemId = pinnedItemId,
                fromWorkspaceId = command.fromWorkspaceId,
                toWorkspaceId = command.toWorkspaceId,
                insertIndex = command.insertIndex
            )
        )
    }

    private fun unfiledPins(): List<PinnedItem> {
        val filedIds = pinnedWorkspaceItemRepository.findAll().map { it.pinnedItemId }.toSet()
        return pinnedItemRepository.findAllOrderByOrdering().filter { it.id !in filedIds }
    }

    private fun insertIntoUnfiled(pinnedItem: PinnedItem, insertIndex: Int) {
        val list = unfiledPins()
            .filter { it.id != pinnedItem.id }
            .toMutableList()
        val index = insertIndex.coerceIn(0, list.size)
        list.add(index, pinnedItem)
        list.forEachIndexed { position, item ->
            item.ordering = position
        }
        pinnedItemRepository.saveAll(list)
    }

    private fun insertIntoWorkspace(pinnedItemId: Int, workspaceId: Int, insertIndex: Int) {
        val row = pinnedWorkspaceItemRepository
            .findByPinnedWorkspaceIdAndPinnedItemId(workspaceId, pinnedItemId)
            ?: pinnedWorkspaceItemRepository.save(
                PinnedWorkspaceItem(
                    pinnedWorkspaceId = workspaceId,
                    pinnedItemId = pinnedItemId,
                    ordering = Int.MAX_VALUE
                )
            )
        pinnedWorkspaceItemRepository.flush()

        val rows = pinnedWorkspaceItemRepository
            .findAllByPinnedWorkspaceIdOrderByOrderingAsc(workspaceId)
            .filter { it.id != row.id }
            .toMutableList()
        val index = insertIndex.coerceIn(0, rows.size)
        rows.add(index, row)
        rows.forEachIndexed { position, entry ->
            entry.ordering = position
        }
        pinnedWorkspaceItemRepository.saveAll(rows)
    }

    /** After a cross-group move the source list can have ordering holes. */
    private fun reindexWorkspace(fromWorkspaceId: Int?, toWorkspaceId: Int?) {
        if (fromWorkspaceId == null || fromWorkspaceId == toWorkspaceId) return
        val rows = pinnedWorkspaceItemRepository
            .findAllByPinnedWorkspaceIdOrderByOrderingAsc(fromWorkspaceId)
        rows.forEachIndexed { position, entry ->
            entry.ordering = position
        }
        pinnedWorkspaceItemRepository.saveAll(rows)
    }
}
