package com.scriptmanager.common.dto

import com.machingclee.domain.util.common.query.interfaces.Query
import com.scriptmanager.common.entity.*

data class ApiResponse<T>(
    val result: T? = null,
    val success: Boolean? = true,
    val errorMessage: String? = null,
    // HTTP / application error code (optional). For successful responses this is null.
    val errorCode: Int? = null
)

data class FolderResponse(
    val folder: ScriptsFolderDTO,
    val scripts: List<ShellScriptDTO>
)

data class CreateScriptRequest(
    val name: String,
    val content: String,
    val folderId: Int
)

data class CreateMarkdownRequest(
    val name: String,
    val content: String,
    val folderId: Int
)

data class ReorderRequest(
    val parentFolderId: Int?,
    val parentWorkspaceId: Int?,
    val fromIndex: Int,
    val toIndex: Int
)

data class ReorderTagFoldersRequest(
    val fromIndex: Int,
    val toIndex: Int
)

data class ReorderScriptsRequest(
    val folderId: Int,
    val fromIndex: Int,
    val toIndex: Int
)

data class CreateFolderRequest(
    val name: String
)

data class CreateTagRequest(
    val name: String,
    val tagFolderId: Int? = null
)

data class CreateTagFolderRequest(
    val name: String
)

data class ScriptsFolderResponse(
    val id: Int?,
    val name: String,
    val ordering: Int,
    val createdAt: Double?,
    val createdAtHk: String?,
    val shellScripts: List<ShellScriptResponse>,
    val systemLevel: SystemLevel,
    val parentFolder: ScriptsFolderDTO? = null,
    val parentWorkspace: WorkspaceDTO? = null,
    val subfolders: List<ScriptsFolderResponse>
)


fun ScriptsFolder.toResponse(): ScriptsFolderResponse {
    if (this.subfolders.isEmpty()) {
        return ScriptsFolderResponse(
            id = this.id,
            name = this.name,
            ordering = this.ordering,
            createdAt = this.createdAt,
            createdAtHk = this.createdAtHk,
            systemLevel = this.systemLevel,
            shellScripts = this.shellScripts.sortedBy { it.ordering }.map { it.toResponse() },
            parentFolder = this.parentFolder?.toDTO(),
            parentWorkspace = this.parentWorkspace?.toDTO(),
            subfolders = emptyList()
        )
    }

    return ScriptsFolderResponse(
        id = this.id,
        name = this.name,
        ordering = this.ordering,
        createdAt = this.createdAt,
        createdAtHk = this.createdAtHk,
        shellScripts = this.shellScripts.sortedBy { it.ordering }.map { it.toResponse() },
        parentFolder = this.parentFolder?.toDTO(),
        parentWorkspace = this.parentWorkspace?.toDTO(),
        systemLevel = this.systemLevel,
        subfolders = this.subfolders?.map { it.toResponse() }?.toList()?.sortedBy { it.ordering } ?: emptyList()
    )
}

fun ShellScript.toResponse(): ShellScriptResponse {
    return ShellScriptResponse(
        id = this.id,
        name = this.name,
        command = this.command,
        ordering = this.ordering,
        locked = this.locked!!,
        showShell = this.showShell,
        createdAt = this.createdAt,
        createdAtHk = this.createdAtHk,
        parentFolderId = this.parentFolder?.id,
        isMarkdown = this.isMarkdown ?: false,
        useMathFont = this.useMathFont,
        assignedTags = this.assignedTags.map {
            ScriptAssignedTagResponse(
                assignedTagId = it.id,
                tagId = it.tagId,
                name = it.tag?.name ?: ""
            )
        }.sortedBy { it.name.lowercase() }
    )
}

data class ScriptAssignedTagResponse(
    val assignedTagId: Int?,
    val tagId: Int,
    val name: String
)

data class AssignTagRequest(
    val tagIds: List<Int>
)

data class ShellScriptResponse(
    val id: Int?,
    val name: String,
    val command: String,
    val ordering: Int,
    val locked: Boolean,
    val showShell: Boolean,
    val createdAt: Double?,
    val createdAtHk: String?,
    val parentFolderId: Int?,
    val isMarkdown: Boolean,
    val useMathFont: Boolean = false,
    val assignedTags: List<ScriptAssignedTagResponse> = emptyList()
)

data class CreateSubfolderRequest(
    val name: String
)

data class WorkspaceFolderResponse(
    public val id: Int?,
    public val name: String,
    public val ordering: Int,
    public val createdAt: Double?,
    public val createdAtHk: String?,
    public val parentWorkspaceId: Int?,
)

data class WorkspaceWithFoldersDTO(
    val id: Int?,
    val name: String,
    val ordering: Int,
    val createdAt: Double?,
    val createdAtHk: String?,
    val folders: List<WorkspaceFolderResponse>
)

fun Workspace.toWorkspaceWithFoldersDTO(): WorkspaceWithFoldersDTO {
    return WorkspaceWithFoldersDTO(
        id = this.id,
        name = this.name.value,
        ordering = this.ordering,
        createdAt = this.createdAt,
        createdAtHk = this.createdAtHk,
        folders = this.folders.sortedBy { it.ordering }.map {
            WorkspaceFolderResponse(
                id = it.id,
                name = it.name,
                ordering = it.ordering,
                createdAt = it.createdAt,
                createdAtHk = it.createdAtHk,
                parentWorkspaceId = this.id
            )
        }
    )
}

data class CreateWorkspaceRequest(
    val name: String
)


data class ReorderWorkspacesRequest(
    val fromIndex: Int,
    val toIndex: Int
)

data class ReorderWorkspaceFoldersRequest(
    val fromIndex: Int,
    val toIndex: Int
)


fun Workspace.toResponse(): WorkspaceResponse {
    return WorkspaceResponse(
        id = this.id,
        name = this.name.value,
        ordering = this.ordering,
        folders = this.folders.sortedBy { it.ordering }.map { it.toResponse() },
        createdAt = this.createdAt,
        createdAtHk = this.createdAtHk,
        statuses = this.statuses?.map { it.name }?.takeIf { it.isNotEmpty() } ?: listOf(WorkspaceStatusName.ACTIVE)
    )
}

data class WorkspaceResponse(
    val id: Int?,
    val name: String,
    val ordering: Int,
    val folders: List<ScriptsFolderResponse>,
    val createdAt: Double?,
    val createdAtHk: String?,
    val statuses: List<WorkspaceStatusName>
)

/** Just enough of a pinned workspace to label a menu entry. */
data class PinnedWorkspaceBrief(
    val id: Int,
    val name: String
)

/** Where a script is pinned: the pin handle plus the group it was filed into. */
data class ScriptPinInfo(
    /** `pinned_item.id`, i.e. what `DELETE /pinned-items/{id}` expects. */
    val pinnedItemId: Int,
    /** Null when the pin is unfiled (a pin belongs to at most one group). */
    val workspace: PinnedWorkspaceBrief? = null
)

data class HistoricalShellScriptResponse(
    val parentFolderPath: String,
    /** Workspace-level root folder id (direct child of workspace), used for navigation */
    val rootFolderId: Int? = null,
    val history: HistoricalShellScriptDTO,
    val shellScript: ShellScriptResponse,
    /** One entry per pin of this script (a script can be pinned several times). */
    val pins: List<ScriptPinInfo> = emptyList()
)

data class UpdateWorkspaceStatusRequest(
    val statusName: WorkspaceStatusName
)

data class SearchScriptRequest(
    val search: String = "",
    /** When set together with [search], both must match. */
    val tagId: Int? = null,
    val page: Int = 0,
    val size: Int = 10
)

data class SearchScriptQuery(
    val search: String = "",
    /** When set together with [search], both must match. */
    val tagId: Int? = null,
    val page: Int = 0,
    val size: Int = 10
) : Query<ScriptsWithTotal>

data class SearchScriptsByTagsRequest(
    val tagIds: List<Int>,
    val page: Int = 0,
    val size: Int = 10
)

data class SearchScriptsByTagsQuery(
    val tagIds: List<Int>,
    val page: Int = 0,
    val size: Int = 10
) : Query<ScriptsWithTotal>

data class ScriptsWithTotal(
    val scripts: List<ShellScriptResponse>,
    val total: Long
)

/**
 * One row of the audit log. Field names follow the sales event log
 * (`payload`, `id`) rather than the entity's backing fields (`event`, `entityId`).
 */
data class EventLogDTO(
    val id: Int,
    val createdAt: Double?,
    val createdAtHk: String?,
    val requestId: String,
    val eventType: String,
    val payload: String,
    val eventOrder: Int,
    val requestUserEmail: String,
    val success: Boolean,
    val failureReason: String
)

data class EventsWithTotal(
    val events: List<EventLogDTO>,
    val total: Long
)

// ---------------------------------------------------------------------------
// Pinned items
// ---------------------------------------------------------------------------

/** A pinned folder, flattened enough for the title-bar popover row. */
data class PinnedFolderInfo(
    val id: Int,
    val name: String,
    /** Top-most ancestor (self when the folder is a root folder). */
    val rootFolderId: Int,
    /** Ancestor ids root → self (inclusive), used to reveal the folder tree. */
    val folderPath: List<Int>,
    /** "Root / Sub / Self" subtitle for the popover row. */
    val pathLabel: String,
)

/** A pinned shell script (markdown documents are `shell_script` rows too). */
data class PinnedScriptInfo(
    val id: Int,
    val name: String,
    val command: String,
    val showShell: Boolean,
    val isMarkdown: Boolean,
    val parentFolderId: Int?,
    val rootFolderId: Int?,
    /** "Root / Sub" subtitle for the popover row. */
    val parentFolderPath: String,
)

/** One membership: which pinned workspace a pin sits in, and its position there. */
data class PinnedItemWorkspaceRef(
    val pinnedWorkspaceId: Int,
    val ordering: Int,
)

data class PinnedItemResponse(
    val id: Int,
    val itemType: PinnedItemType,
    /** Order among pins that belong to no pinned workspace. */
    val ordering: Int,
    /** The single group this pin is filed into; null means unfiled. */
    val workspace: PinnedItemWorkspaceRef? = null,
    val folder: PinnedFolderInfo? = null,
    val script: PinnedScriptInfo? = null,
)

data class PinFolderRequest(
    val folderId: Int = 0
)

data class PinScriptRequest(
    val scriptId: Int = 0
)

data class ReorderPinnedItemsRequest(
    val fromIndex: Int = 0,
    val toIndex: Int = 0,
    /** null reorders the pins that belong to no pinned workspace. */
    val pinnedWorkspaceId: Int? = null
)

/** Files a pin into one group (or unfiles it when null). */
data class SetPinnedItemWorkspaceRequest(
    val pinnedWorkspaceId: Int? = null
)

/**
 * One drag placement. null means the unfiled list; [insertIndex] is the insertion
 * point in the target list as displayed.
 */
data class MovePinnedItemRequest(
    val fromWorkspaceId: Int? = null,
    val toWorkspaceId: Int? = null,
    val insertIndex: Int = 0
)

data class CreatePinnedWorkspaceRequest(
    val name: String = ""
)

data class UpdatePinnedWorkspaceRequest(
    val name: String = ""
)

data class ReorderPinnedWorkspacesRequest(
    val fromIndex: Int = 0,
    val toIndex: Int = 0
)
