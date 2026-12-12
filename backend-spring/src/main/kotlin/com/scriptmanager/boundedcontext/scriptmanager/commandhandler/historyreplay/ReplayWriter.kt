package com.scriptmanager.boundedcontext.scriptmanager.commandhandler.historyreplay

import com.scriptmanager.boundedcontext.scriptmanager.snapshot.FolderSnapshot
import com.scriptmanager.boundedcontext.scriptmanager.snapshot.RestoreSqlSupport
import com.scriptmanager.boundedcontext.scriptmanager.snapshot.ScriptSnapshot
import com.scriptmanager.boundedcontext.scriptmanager.snapshot.WorkspaceSnapshot
import org.springframework.stereotype.Component

/**
 * Re-inserts snapped rows. Shared by the `Restore*` handlers so the three
 * subtree shapes (script / folder tree / workspace) walk the same code.
 *
 * No ordering is applied here — the caller re-indexes after every row is back,
 * because the insert order is not the display order.
 */
@Component
class ReplayWriter(
    private val sql: RestoreSqlSupport
) {

    fun writeScript(snapshot: ScriptSnapshot) {
        sql.deleteScriptRow(snapshot.id)
        sql.insertScript(snapshot)
        snapshot.parentFolderId?.let { folderId -> sql.linkScriptToFolder(folderId, snapshot.id) }
        snapshot.assignedTags.forEach { row ->
            sql.insertAssignedTag(row)
            sql.linkTagToScript(snapshot.id, row.id)
        }
        snapshot.pinnedItems.forEach(sql::insertPinnedItem)
    }

    /** Writes [folder] and everything under it, parents before children. */
    fun writeFolder(folder: FolderSnapshot) {
        sql.clearFolderRow(folder.id)
        sql.insertFolder(folder)
        when {
            folder.parentFolderId != null -> sql.linkFolderToParent(folder.parentFolderId, folder.id)
            folder.parentWorkspaceId != null -> sql.linkFolderToWorkspace(folder.parentWorkspaceId, folder.id)
        }
        folder.scripts.forEach(::writeScript)
        folder.children.forEach(::writeFolder)
    }

    /** Writes [snapshot] and its whole subtree. The workspace row must already exist. */
    fun writeWorkspace(snapshot: WorkspaceSnapshot) {
        sql.clearWorkspaceRow(snapshot.id)
        sql.insertWorkspace(snapshot)
        snapshot.statusNames.forEach { name ->
            workspaceStatusId(name.name)?.let { statusId -> sql.linkWorkspaceStatus(snapshot.id, statusId) }
        }
        snapshot.folders.forEach(::writeFolder)
        snapshot.pinnedItems.forEach(sql::insertPinnedItem)
    }

    private fun workspaceStatusId(name: String): Int? =
        sql.queryWorkspaceStatusId(name)
}
