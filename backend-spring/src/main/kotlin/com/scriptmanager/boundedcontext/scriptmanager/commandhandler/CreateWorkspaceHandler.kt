package com.scriptmanager.boundedcontext.scriptmanager.commandhandler

import com.machingclee.domain.util.common.interfaces.CommandHandler
import com.machingclee.domain.util.common.interfaces.EventQueue
import com.scriptmanager.boundedcontext.history.service.HistoryStep
import com.scriptmanager.boundedcontext.history.service.SessionHistory
import com.scriptmanager.boundedcontext.scriptmanager.command.historyreplay.RestoreWorkspaceCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.workspace.CreateWorkspaceCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.workspace.DeleteWorkspaceCommand
import com.scriptmanager.boundedcontext.scriptmanager.event.WorkspaceCreatedEvent
import com.scriptmanager.boundedcontext.scriptmanager.snapshot.SnapshotFactory
import com.scriptmanager.common.entity.Workspace
import com.scriptmanager.common.entity.toDTO
import com.scriptmanager.repository.WorkspaceRepository
import org.springframework.stereotype.Component

@Component
class CreateWorkspaceHandler(
    private val workspaceRepository: WorkspaceRepository,
    private val history: SessionHistory,
    private val snapshots: SnapshotFactory
) : CommandHandler<CreateWorkspaceCommand, Workspace> {

    override fun handle(eventQueue: EventQueue, command: CreateWorkspaceCommand): Workspace {
        // Validate workspace name
        require(command.name.isNotBlank()) { "Workspace name cannot be blank" }

        // Get count of workspaces to determine ordering
        val count = workspaceRepository.findAll().size

        // Create workspace with ordering
        val newWorkspace = Workspace(
            name = Workspace.Name(command.name),
            ordering = count
        )

        val persistedWorkspace = workspaceRepository.save(newWorkspace)
        eventQueue.add(WorkspaceCreatedEvent(persistedWorkspace.toDTO()))

        val savedId = persistedWorkspace.id!!
        val snapshot = snapshots.workspace(persistedWorkspace)
        history.recordHistory(
            eventQueue,
            HistoryStep(
                label = "Create workspace",
                undo = DeleteWorkspaceCommand(id = savedId),
                redo = RestoreWorkspaceCommand(snapshot)
            )
        )

        return persistedWorkspace
    }

}
