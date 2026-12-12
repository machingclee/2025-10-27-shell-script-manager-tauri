package com.scriptmanager.boundedcontext.scriptmanager.commandhandler

import com.machingclee.domain.util.common.interfaces.CommandHandler
import com.machingclee.domain.util.common.interfaces.EventQueue
import com.scriptmanager.boundedcontext.history.service.HistoryStep
import com.scriptmanager.boundedcontext.history.service.SessionHistory
import com.scriptmanager.boundedcontext.scriptmanager.command.script.UpdateScriptCommand
import com.scriptmanager.boundedcontext.scriptmanager.event.ScriptUpdatedEvent
import com.scriptmanager.common.entity.ShellScriptDTO
import com.scriptmanager.common.entity.toDTO
import com.scriptmanager.common.exception.ScriptManagerException
import com.scriptmanager.repository.ShellScriptRepository
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component

@Component
class UpdateScriptHandler(
    private val scriptRepository: ShellScriptRepository,
    private val history: SessionHistory
) : CommandHandler<UpdateScriptCommand, ShellScriptDTO> {

    override fun handle(eventQueue: EventQueue, command: UpdateScriptCommand): ShellScriptDTO {
        val script = scriptRepository.findByIdOrNull(command.id)
            ?: throw ScriptManagerException("Script not found")

        val oldName = script.name
        val oldCommand = script.command
        val oldShowShell = script.showShell
        val oldLocked = script.locked ?: false
        val changed = oldName != command.name ||
            oldCommand != command.command ||
            oldShowShell != command.showShell ||
            oldLocked != command.locked

        script.apply {
            name = command.name
            this.command = command.command
            showShell = command.showShell
            locked = command.locked
        }

        val dto = script.toDTO()
        eventQueue.add(ScriptUpdatedEvent(dto))

        if (changed) {
            history.recordHistory(
                eventQueue,
                HistoryStep(
                    label = "Update script",
                    undo = UpdateScriptCommand(
                        id = command.id,
                        name = oldName,
                        command = oldCommand,
                        showShell = oldShowShell,
                        locked = oldLocked
                    ),
                    redo = command
                )
            )
        }

        return dto
    }

}
