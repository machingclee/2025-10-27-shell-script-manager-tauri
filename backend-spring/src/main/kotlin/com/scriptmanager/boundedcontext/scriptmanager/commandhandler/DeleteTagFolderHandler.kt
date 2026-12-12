package com.scriptmanager.boundedcontext.scriptmanager.commandhandler

import com.machingclee.domain.util.common.interfaces.CommandHandler
import com.machingclee.domain.util.common.interfaces.EventQueue
import com.scriptmanager.boundedcontext.history.service.HistoryStep
import com.scriptmanager.boundedcontext.history.service.SessionHistory
import com.scriptmanager.boundedcontext.scriptmanager.command.historyreplay.RestoreTagFolderCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.tag.DeleteTagFolderCommand
import com.scriptmanager.boundedcontext.scriptmanager.event.TagFolderDeletedEvent
import com.scriptmanager.boundedcontext.scriptmanager.snapshot.SnapshotFactory
import com.scriptmanager.common.entity.toDTO
import com.scriptmanager.common.exception.ScriptManagerException
import com.scriptmanager.repository.TagFolderRepository
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component

@Component
class DeleteTagFolderHandler(
    private val tagFolderRepository: TagFolderRepository,
    private val history: SessionHistory,
    private val snapshots: SnapshotFactory
) : CommandHandler<DeleteTagFolderCommand, Unit> {

    override fun handle(eventQueue: EventQueue, command: DeleteTagFolderCommand) {
        val tagFolder = tagFolderRepository.findByIdOrNull(command.tagFolderId)
            ?: throw ScriptManagerException("Tag folder not found")
        val dto = tagFolder.toDTO()

        // Captured before the delete: `tag.tag_folder_id` is ON DELETE SET NULL,
        // so the members have to be remembered explicitly.
        val snapshot = snapshots.tagFolder(tagFolder)
        val orderedFolderIds = snapshots.orderedTagFolderIds()
        val memberTagIds = snapshots.memberTagIds(command.tagFolderId)

        tagFolderRepository.delete(tagFolder)
        val remaining = tagFolderRepository.findAllOrderByOrdering()
        remaining.forEachIndexed { index, folder ->
            folder.ordering = index
        }
        tagFolderRepository.saveAll(remaining)
        eventQueue.add(TagFolderDeletedEvent(dto))

        history.recordHistory(
            eventQueue,
            HistoryStep(
                label = "Delete tag folder",
                undo = RestoreTagFolderCommand(
                    snapshot = snapshot,
                    orderedFolderIds = orderedFolderIds,
                    memberTagIds = memberTagIds
                ),
                redo = command
            )
        )
    }
}
