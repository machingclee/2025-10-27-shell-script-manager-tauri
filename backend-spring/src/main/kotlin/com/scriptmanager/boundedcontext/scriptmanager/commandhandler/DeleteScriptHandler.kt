package com.scriptmanager.boundedcontext.scriptmanager.commandhandler

import com.machingclee.domain.util.common.interfaces.CommandHandler
import com.machingclee.domain.util.common.interfaces.EventQueue
import com.scriptmanager.boundedcontext.history.service.HistoryStep
import com.scriptmanager.boundedcontext.history.service.SessionHistory
import com.scriptmanager.boundedcontext.scriptmanager.command.historyreplay.RestoreScriptCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.script.DeleteScriptCommand
import com.scriptmanager.boundedcontext.scriptmanager.event.ScriptDeletedEvent
import com.scriptmanager.boundedcontext.scriptmanager.snapshot.SnapshotFactory
import com.scriptmanager.common.entity.toDTO
import com.scriptmanager.common.exception.ScriptManagerException
import com.scriptmanager.repository.ShellScriptRepository
import jakarta.persistence.EntityManager
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component

@Component
class DeleteScriptHandler(
    private val scriptRepository: ShellScriptRepository,
    private val history: SessionHistory,
    private val snapshots: SnapshotFactory,
    private val entityManager: EntityManager,
) : CommandHandler<DeleteScriptCommand, Unit> {

    override fun handle(eventQueue: EventQueue, command: DeleteScriptCommand) {
        val script = scriptRepository.findByIdOrNull(command.scriptId)
            ?: throw ScriptManagerException("Script not found")
        // Captured before the delete: the row, its tag rows, its pin and the
        // sibling order it occupied all disappear with it.
        val snapshot = snapshots.script(script)
        val scriptToDeleteDTO = script.toDTO()
        // DTOs first: PinningPolicy reads them off the event. Detach the pins
        // afterwards — a managed pin eagerly points at this script and blocks
        // the delete.
        val managedPins = script.pinnedShellScripts.toList()
        val pinnedShellScripts = managedPins.map { it.toDTO() }
        script.pinnedShellScripts.clear()
        managedPins.forEach { entityManager.detach(it) }
        val parentFolder = script.parentFolder

        // Delete the script (cascade will handle relationship)
        if (parentFolder == null) {
            // this case is not possible, but just place a logic here
            scriptRepository.deleteById(command.scriptId)
        } else {
            parentFolder.removeAndReorderScripts(script)
            scriptRepository.deleteById(command.scriptId)
        }

        eventQueue.add(
            ScriptDeletedEvent(
                folderId = command.folderId,
                script = scriptToDeleteDTO,
                pinnedShellScripts = pinnedShellScripts,
                confirmPinnedDeletion = command.confirmPinnedDeletion,
            )
        )

        history.recordHistory(
            eventQueue,
            HistoryStep(
                label = "Delete script",
                undo = RestoreScriptCommand(snapshot),
                redo = command
            )
        )
    }

}
