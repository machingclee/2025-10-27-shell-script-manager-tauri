package com.scriptmanager.boundedcontext.scriptmanager.snapshot

import com.scriptmanager.common.entity.PinnedItemType
import com.scriptmanager.common.entity.SystemLevel
import com.scriptmanager.common.entity.WorkspaceStatusName

/**
 * Plain, serialisable copies of the rows an undo step has to put back.
 *
 * A replay handler cannot use `repository.save()` to restore a deleted row
 * under its original primary key: every entity uses
 * `@GeneratedValue(IDENTITY)`, so Hibernate either throws
 * `PersistentObjectException` (`persist`) or allocates a fresh id (`merge` on a
 * missing row). The snapshots exist so the `Restore*` handlers can insert the
 * exact rows — ids included — with native SQL instead.
 */

/** One `assigned_tag` row plus the `rel_shellscript_tag` link that owns it. */
data class AssignedTagSnapshot(
    val id: Int,
    val tagId: Int
)

/** One `pinned_item` plus the `pinned_folder` / `pinned_shell_script` target it specialises. */
data class PinnedItemSnapshot(
    val id: Int,
    val itemType: PinnedItemType,
    val ordering: Int,
    /** `scripts_folder.id` or `shell_script.id`, per [itemType]. */
    val targetId: Int,
    val createdAt: Double? = null,
    val createdAtHk: String? = null,
    /**
     * The pinned folder this pin was filed in. Null means it sat in the unfiled
     * list. A script or folder can be pinned more than once, so this is the
     * placement of *this* pin, not of the target.
     */
    val pinnedWorkspaceId: Int? = null,
    /** Position inside [pinnedWorkspaceId]. Ignored when that is null. */
    val workspaceOrdering: Int? = null
)

/**
 * One `shell_script` row with everything needed to put it back exactly.
 *
 * [orderedSiblingScriptIds] is the parent folder's script ids in display order,
 * *including* [id] at its original slot. Restoring only the row's `ordering`
 * column would tie with a sibling, because undoing a create renumbers the
 * survivors to 0..n-1 and the created row keeps `ordering = 0`.
 */
data class ScriptSnapshot(
    val id: Int,
    val name: String,
    val command: String,
    val ordering: Int,
    val locked: Boolean? = false,
    val showShell: Boolean = false,
    val isMarkdown: Boolean = false,
    val useMathFont: Boolean = false,
    val isEditing: Boolean = false,
    val createdAt: Double? = null,
    val createdAtHk: String? = null,
    val parentFolderId: Int? = null,
    val assignedTags: List<AssignedTagSnapshot> = emptyList(),
    val orderedSiblingScriptIds: List<Int> = emptyList(),
    val pinnedItems: List<PinnedItemSnapshot> = emptyList(),
    val orderedPinnedItemIds: List<Int> = emptyList()
)

/** One `scripts_folder` row plus its own scripts and child folders. */
data class FolderSnapshot(
    val id: Int,
    val name: String,
    val ordering: Int,
    val systemLevel: SystemLevel = SystemLevel.USER,
    val createdAt: Double? = null,
    val createdAtHk: String? = null,
    val parentFolderId: Int? = null,
    val parentWorkspaceId: Int? = null,
    val scripts: List<ScriptSnapshot> = emptyList(),
    val children: List<FolderSnapshot> = emptyList()
)

/**
 * A deleted folder subtree: the folder itself, everything under it, and the
 * order of the container it used to sit in.
 */
data class FolderTreeSnapshot(
    val folder: FolderSnapshot,
    /** Folder ids in the parent container, *including* [folder] at its slot. */
    val orderedSiblingFolderIds: List<Int> = emptyList(),
    val pinnedItems: List<PinnedItemSnapshot> = emptyList(),
    val orderedPinnedItemIds: List<Int> = emptyList()
) {
    /** Every folder in the subtree, root first (pre-order). */
    fun allFolders(): List<FolderSnapshot> {
        val out = mutableListOf<FolderSnapshot>()
        fun walk(node: FolderSnapshot) {
            out.add(node)
            node.children.forEach(::walk)
        }
        walk(folder)
        return out
    }

    fun allFolderIds(): List<Int> = allFolders().map { it.id }

    fun allScripts(): List<ScriptSnapshot> = allFolders().flatMap { it.scripts }
}

/** One `workspace` row plus its statuses, folder trees and container order. */
data class WorkspaceSnapshot(
    val id: Int,
    val name: String,
    val ordering: Int,
    val createdAt: Double? = null,
    val createdAtHk: String? = null,
    val statusNames: List<WorkspaceStatusName> = emptyList(),
    val folders: List<FolderSnapshot> = emptyList(),
    /** Workspace ids in order, *including* [id] at its slot. */
    val orderedSiblingWorkspaceIds: List<Int> = emptyList(),
    val pinnedItems: List<PinnedItemSnapshot> = emptyList(),
    val orderedPinnedItemIds: List<Int> = emptyList()
) {
    fun allFolders(): List<FolderSnapshot> {
        val out = mutableListOf<FolderSnapshot>()
        fun walk(node: FolderSnapshot) {
            out.add(node)
            node.children.forEach(::walk)
        }
        folders.forEach(::walk)
        return out
    }

    fun allScripts(): List<ScriptSnapshot> = allFolders().flatMap { it.scripts }
}

/** One `tag` row. */
data class TagSnapshot(
    val id: Int,
    val name: String,
    val tagFolderId: Int? = null
)

/** One `tag_folder` row. */
data class TagFolderSnapshot(
    val id: Int,
    val name: String,
    val ordering: Int
)
