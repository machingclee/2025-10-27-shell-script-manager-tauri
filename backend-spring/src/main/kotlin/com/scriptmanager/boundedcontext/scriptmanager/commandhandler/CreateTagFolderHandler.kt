package com.scriptmanager.boundedcontext.scriptmanager.commandhandler

import com.machingclee.domain.util.common.interfaces.CommandHandler
import com.machingclee.domain.util.common.interfaces.EventQueue
import com.scriptmanager.boundedcontext.history.service.HistoryStep
import com.scriptmanager.boundedcontext.history.service.SessionHistory
import com.scriptmanager.boundedcontext.scriptmanager.command.historyreplay.RestoreTagFolderCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.tag.CreateTagFolderCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.tag.DeleteTagFolderCommand
import com.scriptmanager.boundedcontext.scriptmanager.event.TagFolderCreatedEvent
import com.scriptmanager.boundedcontext.scriptmanager.snapshot.SnapshotFactory
import com.scriptmanager.common.entity.TagFolder
import com.scriptmanager.common.entity.toDTO
import com.scriptmanager.repository.TagFolderRepository
import org.springframework.stereotype.Component

@Component
class CreateTagFolderHandler(
    private val tagFolderRepository: TagFolderRepository,
    private val history: SessionHistory,
    private val snapshots: SnapshotFactory
) : CommandHandler<CreateTagFolderCommand, TagFolder> {

    override fun handle(eventQueue: EventQueue, command: CreateTagFolderCommand): TagFolder {
        val name = command.name.trim()
        require(name.isNotBlank()) { "Tag folder name cannot be blank" }

        val nextOrdering = (tagFolderRepository.findAllOrderByOrdering().maxOfOrNull { it.ordering } ?: -1) + 1
        val saved = tagFolderRepository.save(TagFolder(name = name, ordering = nextOrdering))
        eventQueue.add(TagFolderCreatedEvent(saved.toDTO()))

        val savedId = saved.id!!
        val snapshot = snapshots.tagFolder(saved)
        val orderedFolderIds = snapshots.orderedTagFolderIds()
        history.recordHistory(
            eventQueue,
            HistoryStep(
                label = "Create tag folder",
                undo = DeleteTagFolderCommand(tagFolderId = savedId),
                redo = RestoreTagFolderCommand(
                    snapshot = snapshot,
                    orderedFolderIds = orderedFolderIds,
                    memberTagIds = emptyList()
                )
            )
        )

        return saved
    }
}
