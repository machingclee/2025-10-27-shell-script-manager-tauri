package com.scriptmanager.boundedcontext.scriptmanager.commandhandler

import com.machingclee.domain.util.common.interfaces.CommandHandler
import com.machingclee.domain.util.common.interfaces.EventQueue
import com.scriptmanager.boundedcontext.history.service.HistoryStep
import com.scriptmanager.boundedcontext.history.service.SessionHistory
import com.scriptmanager.boundedcontext.scriptmanager.command.workspace.UpdateWorkspaceStatusCommand
import com.scriptmanager.boundedcontext.scriptmanager.event.WorkspaceStatusUpdatedEvent
import com.scriptmanager.common.entity.WorkspaceStatusName
import com.scriptmanager.common.exception.ScriptManagerException
import com.scriptmanager.repository.WorkspaceRepository
import com.scriptmanager.repository.WorkspaceStatusRepository
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component


@Component
class UpdateWorkspaceStatusHandler(
    private val workspaceRepository: WorkspaceRepository,
    private val workspaceStatusRepository: WorkspaceStatusRepository,
    private val history: SessionHistory
) : CommandHandler<UpdateWorkspaceStatusCommand, Unit> {
    override fun handle(eventQueue: EventQueue, command: UpdateWorkspaceStatusCommand) {
        val (workspaceid, newStatus) = command
        val workspace = workspaceRepository.findByIdOrNull(workspaceid)
            ?: throw ScriptManagerException("Set not found")
        val targetNewStatus = workspaceStatusRepository.findByName(newStatus)
            ?: throw ScriptManagerException("No such status")
        val prevStatus = workspace.statuses.map { it.name }
        // A workspace holds a single status in practice; the previous one is what undo restores.
        val oldStatus = prevStatus.firstOrNull() ?: WorkspaceStatusName.ACTIVE
        workspace.statuses = mutableSetOf(targetNewStatus)
        val event = WorkspaceStatusUpdatedEvent(
            workspaceId = workspaceid,
            previousStatus = prevStatus,
            currentStatus = workspace.statuses.map { it.name }
        )
        eventQueue.add(event)

        if (oldStatus != newStatus) {
            history.recordHistory(
                eventQueue,
                HistoryStep(
                    label = "Update workspace status",
                    undo = UpdateWorkspaceStatusCommand(workspaceid = workspaceid, newStatus = oldStatus),
                    redo = command
                )
            )
        }
    }


}
