package com.scriptmanager.boundedcontext.scriptmanager.commandhandler

import com.machingclee.domain.util.common.interfaces.CommandHandler
import com.machingclee.domain.util.common.interfaces.EventQueue
import com.scriptmanager.boundedcontext.history.service.HistoryStep
import com.scriptmanager.boundedcontext.history.service.SessionHistory
import com.scriptmanager.boundedcontext.scriptmanager.command.script.UpdateMarkdownCommand
import com.scriptmanager.boundedcontext.scriptmanager.event.MarkdownUpdatedEvent
import com.scriptmanager.common.entity.ShellScriptDTO
import com.scriptmanager.common.entity.toDTO
import com.scriptmanager.common.exception.ScriptManagerException
import com.scriptmanager.repository.ShellScriptRepository
import jakarta.persistence.EntityManager
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component

@Component
class UpdateMarkdownHandler(
    private val shellScriptRepository: ShellScriptRepository,
    private val entityManager: EntityManager,
    private val history: SessionHistory
) : CommandHandler<UpdateMarkdownCommand, ShellScriptDTO> {
    override fun handle(eventQueue: EventQueue, command: UpdateMarkdownCommand): ShellScriptDTO {
        val markdownScript = shellScriptRepository.findByIdOrNull(command.scriptId)
            ?: throw ScriptManagerException("Script not found")

        val oldName = markdownScript.name
        val oldContent = markdownScript.command
        val oldUseMathFont = markdownScript.useMathFont
        val nextUseMathFont = command.useMathFont ?: oldUseMathFont
        val changed = oldName != command.name ||
            oldContent != command.content ||
            oldUseMathFont != nextUseMathFont

        markdownScript.name = command.name
        markdownScript.command = command.content
        markdownScript.useMathFont = nextUseMathFont
        val savedScript = shellScriptRepository.save(markdownScript)
        entityManager.flush()
        eventQueue.add(
            MarkdownUpdatedEvent(
                scriptId = savedScript.id!!,
                content = savedScript.command
            )
        )

        if (changed) {
            history.recordHistory(
                eventQueue,
                HistoryStep(
                    label = "Update markdown",
                    undo = UpdateMarkdownCommand(
                        scriptId = command.scriptId,
                        name = oldName,
                        content = oldContent,
                        useMathFont = oldUseMathFont
                    ),
                    redo = command.copy(useMathFont = nextUseMathFont)
                )
            )
        }

        return savedScript.toDTO()
    }

}
