package com.scriptmanager.boundedcontext.scriptmanager.commandhandler

import com.machingclee.domain.util.common.interfaces.CommandHandler
import com.machingclee.domain.util.common.interfaces.EventQueue
import com.scriptmanager.boundedcontext.scriptmanager.command.pinned.ReorderPinnedItemsCommand
import com.scriptmanager.boundedcontext.scriptmanager.event.PinnedItemsReorderedEvent
import com.scriptmanager.common.exception.ScriptManagerException
import com.scriptmanager.repository.PinnedItemRepository
import com.scriptmanager.repository.PinnedWorkspaceItemRepository
import org.springframework.stereotype.Component

/**
 * Reorders one drag surface: the pins of a single pinned workspace, or — when
 * [ReorderPinnedItemsCommand.pinnedWorkspaceId] is null — the pins that belong to
 * no group at all. Membership order lives on the join row, so the two scopes
 * patch different tables.
 */
@Component
class ReorderPinnedItemsHandler(
    private val pinnedItemRepository: PinnedItemRepository,
    private val pinnedWorkspaceItemRepository: PinnedWorkspaceItemRepository
) : CommandHandler<ReorderPinnedItemsCommand, Unit> {

    override fun handle(eventQueue: EventQueue, command: ReorderPinnedItemsCommand) {
        val workspaceId = command.pinnedWorkspaceId

        if (workspaceId == null) {
            val filedIds = pinnedWorkspaceItemRepository.findAll().map { it.pinnedItemId }.toSet()
            val items = pinnedItemRepository
                .findAllOrderByOrdering()
                .filter { it.id !in filedIds }
                .toMutableList()
            moveAndReindex(items, command.fromIndex, command.toIndex) { item, index ->
                item.ordering = index
            }
            pinnedItemRepository.saveAll(items)
        } else {
            val rows = pinnedWorkspaceItemRepository
                .findAllByPinnedWorkspaceIdOrderByOrderingAsc(workspaceId)
                .toMutableList()
            moveAndReindex(rows, command.fromIndex, command.toIndex) { row, index ->
                row.ordering = index
            }
            pinnedWorkspaceItemRepository.saveAll(rows)
        }

        eventQueue.add(
            PinnedItemsReorderedEvent(
                fromIndex = command.fromIndex,
                toIndex = command.toIndex,
                pinnedWorkspaceId = workspaceId
            )
        )
    }

    private fun <T> moveAndReindex(
        items: MutableList<T>,
        fromIndex: Int,
        toIndex: Int,
        setOrdering: (T, Int) -> Unit
    ) {
        if (fromIndex < 0 || fromIndex >= items.size || toIndex < 0 || toIndex >= items.size) {
            throw ScriptManagerException("Invalid indices")
        }
        val moved = items.removeAt(fromIndex)
        items.add(toIndex, moved)
        items.forEachIndexed { index, item -> setOrdering(item, index) }
    }
}
