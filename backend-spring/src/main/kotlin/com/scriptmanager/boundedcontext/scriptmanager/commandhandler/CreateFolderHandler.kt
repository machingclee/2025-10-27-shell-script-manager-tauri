package com.scriptmanager.boundedcontext.scriptmanager.commandhandler

import com.machingclee.domain.util.common.interfaces.CommandHandler
import com.machingclee.domain.util.common.interfaces.EventQueue
import com.scriptmanager.boundedcontext.history.service.HistoryStep
import com.scriptmanager.boundedcontext.history.service.SessionHistory
import com.scriptmanager.boundedcontext.scriptmanager.command.folder.CreateFolderCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.folder.DeleteFolderCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.historyreplay.RestoreFolderTreeCommand
import com.scriptmanager.boundedcontext.scriptmanager.event.FolderCreatedEvent
import com.scriptmanager.boundedcontext.scriptmanager.snapshot.SnapshotFactory
import com.scriptmanager.common.entity.ScriptsFolder
import com.scriptmanager.common.entity.toDTO
import com.scriptmanager.repository.ScriptsFolderRepository
import org.springframework.stereotype.Component

@Component
class CreateFolderHandler(
    private val folderRepository: ScriptsFolderRepository,
    private val history: SessionHistory,
    private val snapshots: SnapshotFactory
) : CommandHandler<CreateFolderCommand, ScriptsFolder> {

    override fun handle(eventQueue: EventQueue, command: CreateFolderCommand): ScriptsFolder {
        // Get count of folders to determine ordering
        val count = folderRepository.findAll().size

        // Create folder with ordering
        val newFolder = ScriptsFolder(
            name = command.name,
            ordering = count
        )

        val savedFolder = folderRepository.save(newFolder)

        eventQueue.add(FolderCreatedEvent(savedFolder.toDTO()))

        val savedId = savedFolder.id!!
        val snapshot = snapshots.folderTree(savedFolder)
        history.recordHistory(
            eventQueue,
            HistoryStep(
                label = "Create folder",
                undo = DeleteFolderCommand(folderId = savedId),
                redo = RestoreFolderTreeCommand(snapshot)
            )
        )

        return savedFolder
    }
}
