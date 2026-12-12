package com.scriptmanager.boundedcontext.scriptmanager.commandhandler

import com.machingclee.domain.util.common.interfaces.CommandHandler
import com.machingclee.domain.util.common.interfaces.EventQueue
import com.scriptmanager.boundedcontext.history.service.HistoryStep
import com.scriptmanager.boundedcontext.history.service.SessionHistory
import com.scriptmanager.boundedcontext.scriptmanager.command.historyreplay.RestorePinnedItemCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.pinned.PinShellScriptCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.pinned.UnpinItemCommand
import com.scriptmanager.boundedcontext.scriptmanager.event.ShellScriptPinnedEvent
import com.scriptmanager.boundedcontext.scriptmanager.queryhandler.PinnedItemAssembler
import com.scriptmanager.boundedcontext.scriptmanager.snapshot.SnapshotFactory
import com.scriptmanager.common.dto.PinnedItemResponse
import com.scriptmanager.common.entity.PinnedShellScript
import com.scriptmanager.common.exception.ScriptManagerException
import com.scriptmanager.repository.PinnedItemRepository
import com.scriptmanager.repository.ShellScriptRepository
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component

@Component
class PinShellScriptHandler(
    private val shellScriptRepository: ShellScriptRepository,
    private val pinnedItemRepository: PinnedItemRepository,
    private val pinnedItemAssembler: PinnedItemAssembler,
    private val history: SessionHistory,
    private val snapshots: SnapshotFactory
) : CommandHandler<PinShellScriptCommand, PinnedItemResponse> {

    override fun handle(
        eventQueue: EventQueue,
        command: PinShellScriptCommand
    ): PinnedItemResponse {
        val script = shellScriptRepository.findByIdOrNull(command.scriptId)
            ?: throw ScriptManagerException("Script not found")
        val scriptId = script.id!!

        // A pin is a *placement*: pinning the same script again creates another
        // pin, which can then be filed into a different pinned workspace.
        val nextOrdering = nextOrdering()
        // Joined inheritance: saving the specialization writes both rows.
        val pinnedItem = pinnedItemRepository.save(
            PinnedShellScript(shellScriptId = scriptId, ordering = nextOrdering).apply {
                shellScript = script
            }
        )
        val pinnedItemId = pinnedItem.id!!

        eventQueue.add(ShellScriptPinnedEvent(pinnedItemId = pinnedItemId, scriptId = scriptId))

        val snapshot = snapshots.pinnedItem(pinnedItem)
        history.recordHistory(
            eventQueue,
            HistoryStep(
                label = "Pin script",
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
