package com.scriptmanager.boundedcontext.scriptmanager.commandhandler

import com.machingclee.domain.util.common.interfaces.CommandHandler
import com.machingclee.domain.util.common.interfaces.EventQueue
import com.scriptmanager.boundedcontext.history.service.HistoryStep
import com.scriptmanager.boundedcontext.history.service.SessionHistory
import com.scriptmanager.boundedcontext.scriptmanager.command.historyreplay.RestoreScriptCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.script.CreateScriptCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.script.DeleteScriptCommand
import com.scriptmanager.boundedcontext.scriptmanager.event.ScriptCreatedEvent
import com.scriptmanager.boundedcontext.scriptmanager.snapshot.SnapshotFactory
import com.scriptmanager.common.dto.ShellScriptResponse
import com.scriptmanager.common.dto.toResponse
import com.scriptmanager.common.entity.ShellScript
import com.scriptmanager.common.exception.ScriptManagerException
import com.scriptmanager.repository.ScriptsFolderRepository
import com.scriptmanager.repository.ShellScriptRepository
import jakarta.persistence.EntityManager
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component

@Component
class CreateScriptHandler(
    private val scriptRepository: ShellScriptRepository,
    private val folderRepository: ScriptsFolderRepository,
    private val entityManager: EntityManager,
    private val history: SessionHistory,
    private val snapshots: SnapshotFactory
) : CommandHandler<CreateScriptCommand, ShellScriptResponse> {

    override fun handle(eventQueue: EventQueue, command: CreateScriptCommand): ShellScriptResponse {

        val folder = folderRepository.findByIdOrNull(command.folderId)
            ?: throw ScriptManagerException("Folder not found")

        val script = ShellScript(
            name = command.name,
            command = command.content,
            isMarkdown = false
        )

        val savedScript = scriptRepository.save(script)
        folder.addAndReorderScript(savedScript)
        entityManager.flush()
        entityManager.refresh(savedScript)

        val response = savedScript.toResponse()
        eventQueue.add(ScriptCreatedEvent(response))

        val savedId = savedScript.id!!
        // Captured after the create: the new script sits at its final slot.
        val snapshot = snapshots.script(savedScript)
        history.recordHistory(
            eventQueue,
            HistoryStep(
                label = "Create script",
                undo = DeleteScriptCommand(scriptId = savedId, folderId = command.folderId),
                redo = RestoreScriptCommand(snapshot)
            )
        )

        return response
    }

}
