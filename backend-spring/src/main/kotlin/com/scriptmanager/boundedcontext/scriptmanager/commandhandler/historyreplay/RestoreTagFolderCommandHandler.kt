package com.scriptmanager.boundedcontext.scriptmanager.commandhandler.historyreplay

import com.machingclee.domain.util.common.interfaces.CommandHandler
import com.machingclee.domain.util.common.interfaces.EventQueue
import com.scriptmanager.boundedcontext.scriptmanager.command.historyreplay.RestoreTagFolderCommand
import com.scriptmanager.boundedcontext.scriptmanager.snapshot.RestoreSqlSupport
import org.springframework.stereotype.Component

/**
 * Undo of `DeleteTagFolderCommand`, or redo of `CreateTagFolderCommand`.
 *
 * `tag.tag_folder_id` is `ON DELETE SET NULL`, so deleting a tag folder detaches
 * its members. The snapshot carries those member tag ids and they are
 * re-pointed here — otherwise undo would restore the folder and leave every tag
 * ungrouped.
 */
@Component
class RestoreTagFolderCommandHandler(
    private val sql: RestoreSqlSupport
) : CommandHandler<RestoreTagFolderCommand, Unit> {

    override fun handle(eventQueue: EventQueue, command: RestoreTagFolderCommand) {
        val snapshot = command.snapshot
        sql.clearTagFolderRow(snapshot.id)
        sql.insertTagFolder(snapshot)
        command.memberTagIds.forEach { tagId -> sql.setTagFolder(tagId, snapshot.id) }
        sql.flushAndClear()
        sql.reindexTagFolders(command.orderedFolderIds)
    }
}
