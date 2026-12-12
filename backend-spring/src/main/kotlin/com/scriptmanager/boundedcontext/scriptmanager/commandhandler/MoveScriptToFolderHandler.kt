package com.scriptmanager.boundedcontext.scriptmanager.commandhandler

import com.machingclee.domain.util.common.interfaces.CommandHandler
import com.machingclee.domain.util.common.interfaces.EventQueue
import com.scriptmanager.boundedcontext.history.service.HistoryStep
import com.scriptmanager.boundedcontext.history.service.SessionHistory
import com.scriptmanager.boundedcontext.scriptmanager.command.historyreplay.RestoreScriptLocationCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.script.MoveScriptToFolderCommand
import com.scriptmanager.boundedcontext.scriptmanager.event.ScriptMovedToFolderEvent
import com.scriptmanager.boundedcontext.scriptmanager.snapshot.SnapshotFactory
import com.scriptmanager.common.exception.ScriptManagerException
import com.scriptmanager.repository.ScriptsFolderRepository
import com.scriptmanager.repository.ShellScriptRepository
import jakarta.persistence.EntityManager
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component

@Component
class MoveScriptToFolderHandler(
    private val scriptRepository: ShellScriptRepository,
    private val folderRepository: ScriptsFolderRepository,
    private val entityManager: EntityManager,
    private val history: SessionHistory,
    private val snapshots: SnapshotFactory
) : CommandHandler<MoveScriptToFolderCommand, Unit> {

    override fun handle(eventQueue: EventQueue, command: MoveScriptToFolderCommand) {
        val script = scriptRepository.findByIdOrNull(command.scriptId)
            ?: throw ScriptManagerException("Script not found")
        val targetFolder = folderRepository.findByIdOrNull(command.targetFolderId)
            ?: throw ScriptManagerException("Folder not found")

        val originalFolder = script.parentFolder
        val originalFolderId = originalFolder?.id
        // Captured before the move: both folders are renumbered by it.
        val originalFolderScriptIds = snapshots.orderedScriptIds(originalFolder)

        if (originalFolder != null) {
            originalFolder.removeAndReorderScripts(script)
            entityManager.flush()
            entityManager.refresh(originalFolder)
        }
        targetFolder.addAndReorderScript(script)
        entityManager.flush()
        entityManager.refresh(targetFolder)

        eventQueue.add(
            ScriptMovedToFolderEvent(
                scriptId = command.scriptId,
                targetFolderId = command.targetFolderId
            )
        )

        if (originalFolderId != null && originalFolderId != command.targetFolderId) {
            history.recordHistory(
                eventQueue,
                HistoryStep(
                    label = "Move script",
                    undo = RestoreScriptLocationCommand(
                        scriptId = command.scriptId,
                        targetFolderId = originalFolderId,
                        sourceFolderId = command.targetFolderId,
                        sourceOrderedScriptIds = snapshots.orderedScriptIds(targetFolder),
                        targetOrderedScriptIds = originalFolderScriptIds
                    ),
                    redo = command
                )
            )
        }
    }

}
