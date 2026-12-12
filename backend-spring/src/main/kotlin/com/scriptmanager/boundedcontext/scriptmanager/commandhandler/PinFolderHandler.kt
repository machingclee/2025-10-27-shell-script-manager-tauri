package com.scriptmanager.boundedcontext.scriptmanager.commandhandler

import com.machingclee.domain.util.common.interfaces.CommandHandler
import com.machingclee.domain.util.common.interfaces.EventQueue
import com.scriptmanager.boundedcontext.history.service.HistoryStep
import com.scriptmanager.boundedcontext.history.service.SessionHistory
import com.scriptmanager.boundedcontext.scriptmanager.command.historyreplay.RestorePinnedItemCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.pinned.PinFolderCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.pinned.UnpinItemCommand
import com.scriptmanager.boundedcontext.scriptmanager.event.FolderPinnedEvent
import com.scriptmanager.boundedcontext.scriptmanager.queryhandler.PinnedItemAssembler
import com.scriptmanager.boundedcontext.scriptmanager.snapshot.SnapshotFactory
import com.scriptmanager.common.dto.PinnedItemResponse
import com.scriptmanager.common.entity.PinnedFolder
import com.scriptmanager.common.exception.ScriptManagerException
import com.scriptmanager.repository.PinnedItemRepository
import com.scriptmanager.repository.ScriptsFolderRepository
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component

@Component
class PinFolderHandler(
    private val scriptsFolderRepository: ScriptsFolderRepository,
    private val pinnedItemRepository: PinnedItemRepository,
    private val pinnedItemAssembler: PinnedItemAssembler,
    private val history: SessionHistory,
    private val snapshots: SnapshotFactory
) : CommandHandler<PinFolderCommand, PinnedItemResponse> {

    override fun handle(eventQueue: EventQueue, command: PinFolderCommand): PinnedItemResponse {
        val folder = scriptsFolderRepository.findByIdOrNull(command.folderId)
            ?: throw ScriptManagerException("Folder not found")
        val folderId = folder.id!!

        // A pin is a *placement*: pinning the same folder again creates another
        // pin, which can then be filed into a different pinned workspace.
        val nextOrdering = nextOrdering()
        // Joined inheritance: saving the specialization writes both rows.
        val pinnedItem = pinnedItemRepository.save(
            PinnedFolder(scriptsFolderId = folderId, ordering = nextOrdering).apply {
                scriptsFolder = folder
            }
        )
        val pinnedItemId = pinnedItem.id!!

        eventQueue.add(FolderPinnedEvent(pinnedItemId = pinnedItemId, folderId = folderId))

        val snapshot = snapshots.pinnedItem(pinnedItem)
        history.recordHistory(
            eventQueue,
            HistoryStep(
                label = "Pin folder",
                undo = UnpinItemCommand(pinnedItemId = pinnedItemId),
                redo = RestorePinnedItemCommand(
                    snapshot = snapshot,
                    orderedPinnedItemIds = snapshots.orderedPinnedItemIds()
                )
            )
        )

        return pinnedItemAssembler.assemble(listOf(pinnedItem)).firstOrNull()
            ?: throw ScriptManagerException("Pinned item not found")
    }

    /** Appends to the end; uses max + 1 so a stale duplicate ordering cannot collide. */
    private fun nextOrdering(): Int =
        (pinnedItemRepository.findAllOrderByOrdering().maxOfOrNull { it.ordering } ?: -1) + 1
}
