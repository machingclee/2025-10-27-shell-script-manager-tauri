package com.scriptmanager.boundedcontext.scriptmanager.commandhandler

import com.machingclee.domain.util.common.interfaces.CommandHandler
import com.machingclee.domain.util.common.interfaces.EventQueue
import com.scriptmanager.boundedcontext.history.service.HistoryStep
import com.scriptmanager.boundedcontext.history.service.SessionHistory
import com.scriptmanager.boundedcontext.scriptmanager.command.historyreplay.RestorePinnedItemCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.pinned.UnpinItemCommand
import com.scriptmanager.boundedcontext.scriptmanager.event.PinnedItemUnpinnedEvent
import com.scriptmanager.boundedcontext.scriptmanager.snapshot.SnapshotFactory
import com.scriptmanager.common.exception.ScriptManagerException
import com.scriptmanager.repository.PinnedItemRepository
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component

@Component
class UnpinItemHandler(
    private val pinnedItemRepository: PinnedItemRepository,
    private val history: SessionHistory,
    private val snapshots: SnapshotFactory
) : CommandHandler<UnpinItemCommand, Unit> {

    override fun handle(eventQueue: EventQueue, command: UnpinItemCommand) {
        val pinnedItem = pinnedItemRepository.findByIdOrNull(command.pinnedItemId)
            ?: throw ScriptManagerException("Pinned item not found")

        // Captured before the delete: the pin row and the full order both vanish.
        val snapshot = snapshots.pinnedItem(pinnedItem)
        val orderedPinnedItemIds = snapshots.orderedPinnedItemIds()

        // The DB cascades the specialized pinned_folder / pinned_shell_script row.
        pinnedItemRepository.delete(pinnedItem)
        pinnedItemRepository.flush()

        val remaining = pinnedItemRepository.findAllOrderByOrdering()
        remaining.forEachIndexed { index, item ->
            item.ordering = index
        }
        pinnedItemRepository.saveAll(remaining)

        eventQueue.add(PinnedItemUnpinnedEvent(pinnedItemId = command.pinnedItemId))

        history.recordHistory(
            eventQueue,
            HistoryStep(
                label = "Unpin item",
                undo = RestorePinnedItemCommand(
                    snapshot = snapshot,
                    orderedPinnedItemIds = orderedPinnedItemIds
                ),
                redo = command
            )
        )
    }
}
