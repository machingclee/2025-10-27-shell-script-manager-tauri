package com.scriptmanager.boundedcontext.scriptmanager.commandhandler

import com.machingclee.domain.util.common.interfaces.CommandHandler
import com.machingclee.domain.util.common.interfaces.EventQueue
import com.scriptmanager.boundedcontext.history.service.HistoryStep
import com.scriptmanager.boundedcontext.history.service.SessionHistory
import com.scriptmanager.boundedcontext.scriptmanager.command.folder.AddSubfolderCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.folder.DeleteFolderCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.historyreplay.RestoreFolderTreeCommand
import com.scriptmanager.boundedcontext.scriptmanager.event.SubfolderAddedEvent
import com.scriptmanager.boundedcontext.scriptmanager.snapshot.SnapshotFactory
import com.scriptmanager.common.entity.ScriptsFolder
import com.scriptmanager.common.entity.toDTO
import com.scriptmanager.common.exception.ScriptManagerException
import com.scriptmanager.repository.ScriptsFolderRepository
import jakarta.persistence.EntityManager
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component

@Component
class AddSubfolderHandler(
    private val folderRepository: ScriptsFolderRepository,
    private val entityManager: EntityManager,
    private val history: SessionHistory,
    private val snapshots: SnapshotFactory
) : CommandHandler<AddSubfolderCommand, ScriptsFolder> {

    override fun handle(eventQueue: EventQueue, command: AddSubfolderCommand): ScriptsFolder {
        val parentFolder = folderRepository.findByIdOrNull(command.parentFolderId)
            ?: throw ScriptManagerException("Parent folder not found")

        val newSubfolder = ScriptsFolder(
            name = command.name,
            ordering = -1
        )

        folderRepository.save(newSubfolder)

        parentFolder.addAndReorderFolders(newSubfolder)
        entityManager.flush()
        entityManager.refresh(newSubfolder)

        eventQueue.add(
            SubfolderAddedEvent(
                parentFolderId = command.parentFolderId,
                subfolder = newSubfolder.toDTO()
            )
        )

        val savedId = newSubfolder.id!!
        val snapshot = snapshots.folderTree(newSubfolder)
        history.recordHistory(
            eventQueue,
            HistoryStep(
                label = "Add subfolder",
                undo = DeleteFolderCommand(folderId = savedId),
                redo = RestoreFolderTreeCommand(snapshot)
            )
        )

        return newSubfolder
    }

}
