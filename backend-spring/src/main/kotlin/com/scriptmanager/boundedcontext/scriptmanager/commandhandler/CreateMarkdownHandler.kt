package com.scriptmanager.boundedcontext.scriptmanager.commandhandler

import com.machingclee.domain.util.common.interfaces.CommandHandler
import com.machingclee.domain.util.common.interfaces.EventQueue
import com.scriptmanager.boundedcontext.history.service.HistoryStep
import com.scriptmanager.boundedcontext.history.service.SessionHistory
import com.scriptmanager.boundedcontext.scriptmanager.command.historyreplay.RestoreScriptCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.script.CreateMarkdownCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.script.DeleteScriptCommand
import com.scriptmanager.boundedcontext.scriptmanager.event.MarkdownCreatedEvent
import com.scriptmanager.boundedcontext.scriptmanager.snapshot.SnapshotFactory
import com.scriptmanager.common.dto.ShellScriptResponse
import com.scriptmanager.common.dto.toResponse
import com.scriptmanager.common.entity.ShellScript
import com.scriptmanager.repository.ScriptsFolderRepository
import com.scriptmanager.repository.ShellScriptRepository
import jakarta.persistence.EntityManager
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component


@Component
class CreateMarkdownHandler(
    private val folderRepository: ScriptsFolderRepository,
    private val scriptRepository: ShellScriptRepository,
    private val entityManager: EntityManager,
    private val history: SessionHistory,
    private val snapshots: SnapshotFactory
) : CommandHandler<CreateMarkdownCommand, ShellScriptResponse> {

    override fun handle(eventQueue: EventQueue, command: CreateMarkdownCommand): ShellScriptResponse {

        val folder = command.folderId?.let { folderRepository.findByIdOrNull(it) }

        val script = ShellScript(
            name = command.name,
            command = command.content,
            isMarkdown = true
        )

        val savedScript = scriptRepository.save(script)
        savedScript.ordering = -1

        if (folder != null) {
            folder.addAndReorderScript(savedScript)
            folderRepository.save(folder)
            folder.addAndReorderScript(savedScript)
            folderRepository.save(folder)
            entityManager.flush()
        }

        entityManager.refresh(savedScript)
        val response = savedScript.toResponse()

        eventQueue.add(
            MarkdownCreatedEvent(
                scriptId = response.id!!,
                content = response.command
            )
        )

        val savedId = response.id!!
        val actualFolderId = folder?.id ?: command.folderId
        if (actualFolderId != null) {
            val snapshot = snapshots.script(savedScript)
            history.recordHistory(
                eventQueue,
                HistoryStep(
                    label = "Create markdown",
                    undo = DeleteScriptCommand(scriptId = savedId, folderId = actualFolderId),
                    redo = RestoreScriptCommand(snapshot)
                )
            )
        }

        return response
    }

}
