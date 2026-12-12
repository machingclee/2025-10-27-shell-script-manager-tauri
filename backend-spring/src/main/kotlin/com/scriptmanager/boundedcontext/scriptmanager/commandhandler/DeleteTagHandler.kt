package com.scriptmanager.boundedcontext.scriptmanager.commandhandler

import com.machingclee.domain.util.common.interfaces.CommandHandler
import com.machingclee.domain.util.common.interfaces.EventQueue
import com.scriptmanager.boundedcontext.history.service.HistoryStep
import com.scriptmanager.boundedcontext.history.service.SessionHistory
import com.scriptmanager.boundedcontext.scriptmanager.command.historyreplay.RestoreTagCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.tag.DeleteTagCommand
import com.scriptmanager.boundedcontext.scriptmanager.event.TagDeletedEvent
import com.scriptmanager.boundedcontext.scriptmanager.snapshot.SnapshotFactory
import com.scriptmanager.common.entity.toDTO
import com.scriptmanager.common.exception.ScriptManagerException
import com.scriptmanager.repository.TagRepository
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component

@Component
class DeleteTagHandler(
    private val tagRepository: TagRepository,
    private val history: SessionHistory,
    private val snapshots: SnapshotFactory
) : CommandHandler<DeleteTagCommand, Unit> {

    override fun handle(eventQueue: EventQueue, command: DeleteTagCommand) {
        val tag = tagRepository.findByIdOrNull(command.tagId)
            ?: throw ScriptManagerException("Tag not found")
        val snapshot = snapshots.tag(tag)
        val assignedTags = tag.assignedTags.map { it.toDTO() }
        val dto = tag.toDTO()
        tagRepository.delete(tag)
        eventQueue.add(TagDeletedEvent(tag = dto, assignedTags = assignedTags))

        // TagPolicy refuses to delete an assigned tag by throwing on this
        // (synchronous, IMMEDIATE) event. That rolls the transaction back, so the
        // POST_COMMIT history event queued here is never delivered and the
        // refused delete never becomes an undo step.
        history.recordHistory(
            eventQueue,
            HistoryStep(
                label = "Delete tag",
                undo = RestoreTagCommand(snapshot),
                redo = command
            )
        )
    }
}
