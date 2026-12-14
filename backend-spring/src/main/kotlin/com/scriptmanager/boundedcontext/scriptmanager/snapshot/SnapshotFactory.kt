package com.scriptmanager.boundedcontext.scriptmanager.snapshot

import com.scriptmanager.common.entity.PinnedFolder
import com.scriptmanager.common.entity.PinnedItem
import com.scriptmanager.common.entity.PinnedItemType
import com.scriptmanager.common.entity.PinnedShellScript
import com.scriptmanager.common.entity.ScriptsFolder
import com.scriptmanager.common.entity.ShellScript
import com.scriptmanager.common.entity.Tag
import com.scriptmanager.common.entity.TagFolder
import com.scriptmanager.common.entity.Workspace
import com.scriptmanager.repository.PinnedFolderRepository
import com.scriptmanager.repository.PinnedItemRepository
import com.scriptmanager.repository.PinnedShellScriptRepository
import com.scriptmanager.repository.PinnedWorkspaceItemRepository
import com.scriptmanager.repository.ScriptsFolderRepository
import com.scriptmanager.repository.ShellScriptRepository
import com.scriptmanager.repository.TagFolderRepository
import com.scriptmanager.repository.TagRepository
import com.scriptmanager.repository.WorkspaceRepository
import org.springframework.stereotype.Component

/**
 * Captures the rows an undo step has to put back.
 *
 * Everything here must be read **before** the handler mutates (for deletes) or
 * **after** it settled (for creates), because the sibling order lists describe
 * the exact layout the replay has to reproduce.
 */
@Component
class SnapshotFactory(
    private val pinnedItemRepository: PinnedItemRepository,
    private val pinnedFolderRepository: PinnedFolderRepository,
    private val pinnedShellScriptRepository: PinnedShellScriptRepository,
    private val pinnedWorkspaceItemRepository: PinnedWorkspaceItemRepository,
    private val scriptRepository: ShellScriptRepository,
    private val folderRepository: ScriptsFolderRepository,
    private val workspaceRepository: WorkspaceRepository,
    private val tagRepository: TagRepository,
    private val tagFolderRepository: TagFolderRepository
) {

    // ------------------------------------------------------------------
    // Small catalog snapshots
    // ------------------------------------------------------------------

    fun tag(tag: Tag): TagSnapshot = TagSnapshot(
        id = tag.id ?: error("Tag id is null"),
        name = tag.name,
        tagFolderId = tag.tagFolderId
    )

    fun tagFolder(tagFolder: TagFolder): TagFolderSnapshot = TagFolderSnapshot(
        id = tagFolder.id ?: error("Tag folder id is null"),
        name = tagFolder.name,
        ordering = tagFolder.ordering
    )

    fun pinnedItem(item: PinnedItem): PinnedItemSnapshot {
        val id = item.id ?: error("Pinned item id is null")
        // Polymorphic: the specialization *is* the pin, so the target id is a
        // plain column read (no subtype lookup).
        val targetId = when (item) {
            is PinnedFolder -> item.scriptsFolderId
            is PinnedShellScript -> item.shellScriptId
            else -> error("Pinned item $id is not a PinnedFolder or PinnedShellScript")
        }
        val membership = membershipsOf(listOf(id))[id]
        return snapshotOf(id, item.itemType, item.ordering, targetId, item.createdAt, item.createdAtHk, membership)
    }

    // ------------------------------------------------------------------
    // Order lists — these are what make replay reproduce the exact layout
    // ------------------------------------------------------------------

    fun orderedPinnedItemIds(): List<Int> =
        pinnedItemRepository.findAllRows().map { it.id }

    fun orderedScriptIds(folder: ScriptsFolder?): List<Int> =
        folder?.shellScripts?.sortedBy { it.ordering }?.mapNotNull { it.id } ?: emptyList()

    /** Script ids of a folder read straight from the table, for use right after a native insert. */
    fun orderedScriptIdsInFolder(folderId: Int): List<Int> =
        scriptRepository.findByFolderId(folderId).mapNotNull { it.id }

    /** Folder ids of the container [folder] sits in, including [folder] itself. */
    fun orderedSiblingFolderIds(folder: ScriptsFolder): List<Int> {
        val parent = folder.parentFolder
        return if (parent != null) {
            parent.subfolders.sortedBy { it.ordering }.mapNotNull { it.id }
        } else {
            val workspace = folder.parentWorkspace
            if (workspace != null) {
                workspace.folders.sortedBy { it.ordering }.mapNotNull { it.id }
            } else {
                folderRepository.findAllRootLevelFolder().mapNotNull { it.id }
            }
        }
    }

    fun orderedWorkspaceFolderIds(workspace: Workspace): List<Int> =
        workspace.folders.sortedBy { it.ordering }.mapNotNull { it.id }

    fun orderedRootFolderIds(): List<Int> =
        folderRepository.findAllRootLevelFolder().mapNotNull { it.id }

    fun orderedWorkspaceIds(): List<Int> =
        workspaceRepository.findAll().sortedBy { it.ordering }.mapNotNull { it.id }

    fun orderedTagFolderIds(): List<Int> =
        tagFolderRepository.findAllOrderByOrdering().mapNotNull { it.id }

    /** Tags that point at [tagFolderId]; `tag_folder_id` is set to NULL by the FK on delete. */
    fun memberTagIds(tagFolderId: Int): List<Int> =
        tagRepository.findIdsByTagFolderId(tagFolderId)

    // ------------------------------------------------------------------
    // Scripts & folder trees
    // ------------------------------------------------------------------

    /**
     * A single script with its own pins. Used by the create / duplicate / delete
     * script handlers, where the pin lives on that one row. A script inside a
     * [folderTree] skips this — the tree collects every pin in one pass.
     */
    fun script(script: ShellScript): ScriptSnapshot {
        val parentFolder = script.parentFolder
        return scriptRow(script).copy(
            pinnedItems = pinnedItemsFor(
                scriptIds = setOfNotNull(script.id),
                folderIds = emptySet()
            ),
            orderedPinnedItemIds = orderedPinnedItemIds()
        )
    }

    private fun scriptRow(script: ShellScript): ScriptSnapshot = ScriptSnapshot(
        id = script.id ?: error("Script id is null"),
        name = script.name,
        command = script.command,
        ordering = script.ordering,
        locked = script.locked,
        showShell = script.showShell,
        isMarkdown = script.isMarkdown,
        useMathFont = script.useMathFont,
        isEditing = script.isEditing,
        createdAt = script.createdAt,
        createdAtHk = script.createdAtHk,
        parentFolderId = script.parentFolder?.id,
        assignedTags = script.assignedTags.mapNotNull { row ->
            val id = row.id ?: return@mapNotNull null
            AssignedTagSnapshot(id = id, tagId = row.tagId)
        },
        orderedSiblingScriptIds = orderedScriptIds(script.parentFolder)
    )

    fun folderTree(folder: ScriptsFolder): FolderTreeSnapshot {
        val snapshot = folderNode(folder)
        val folderIds = collectFolderIds(snapshot).toSet()
        val scriptIds = collectScriptIds(snapshot).toSet()
        return FolderTreeSnapshot(
            folder = snapshot,
            orderedSiblingFolderIds = orderedSiblingFolderIds(folder),
            pinnedItems = pinnedItemsFor(scriptIds = scriptIds, folderIds = folderIds),
            orderedPinnedItemIds = orderedPinnedItemIds()
        )
    }

    fun workspace(workspace: Workspace): WorkspaceSnapshot {
        val folders = workspace.folders.sortedBy { it.ordering }.map { folderNode(it, workspace.id) }
        val folderIds = folders.flatMap { collectFolderIds(it) }.toSet()
        val scriptIds = folders.flatMap { collectScriptIds(it) }.toSet()
        return WorkspaceSnapshot(
            id = workspace.id ?: error("Workspace id is null"),
            name = workspace.name.value,
            ordering = workspace.ordering,
            createdAt = workspace.createdAt,
            createdAtHk = workspace.createdAtHk,
            statusNames = workspace.statuses.map { it.name },
            folders = folders,
            orderedSiblingWorkspaceIds = orderedWorkspaceIds(),
            pinnedItems = pinnedItemsFor(scriptIds = scriptIds, folderIds = folderIds),
            orderedPinnedItemIds = orderedPinnedItemIds()
        )
    }

    private fun folderNode(folder: ScriptsFolder, overrideWorkspaceId: Int? = null): FolderSnapshot = FolderSnapshot(
        id = folder.id ?: error("Folder id is null"),
        name = folder.name,
        ordering = folder.ordering,
        systemLevel = folder.systemLevel,
        createdAt = folder.createdAt,
        createdAtHk = folder.createdAtHk,
        parentFolderId = folder.parentFolder?.id,
        parentWorkspaceId = overrideWorkspaceId ?: folder.parentWorkspace?.id,
        scripts = folder.shellScripts.sortedBy { it.ordering }.map(::scriptRow),
        children = folder.subfolders.sortedBy { it.ordering }.map { folderNode(it) }
    )

    private fun collectFolderIds(node: FolderSnapshot): List<Int> =
        listOf(node.id) + node.children.flatMap(::collectFolderIds)

    private fun collectScriptIds(node: FolderSnapshot): List<Int> =
        node.scripts.map { it.id } + node.children.flatMap(::collectScriptIds)

    /**
     * Pins whose target folder / script is in the deleted set.
     *
     * The delete cascades `pinned_folder` / `pinned_shell_script` and
     * `PinningPolicy` then drops the orphaned `pinned_item`, so the
     * snapshot has to be taken before the delete runs.
     */
    private fun pinnedItemsFor(scriptIds: Set<Int>, folderIds: Set<Int>): List<PinnedItemSnapshot> {
        if (scriptIds.isEmpty() && folderIds.isEmpty()) return emptyList()

        // Projections, not entities: a delete transaction must not hold the
        // subtype rows (they eagerly reference the target being deleted).
        val folderPins = pinnedFolderRepository.findAllTargets()
            .filter { it.scriptsFolderId in folderIds }
            .associate { it.pinnedItemId to it.scriptsFolderId }
        val scriptPins = pinnedShellScriptRepository.findAllTargets()
            .filter { it.shellScriptId in scriptIds }
            .associate { it.pinnedItemId to it.shellScriptId }
        if (folderPins.isEmpty() && scriptPins.isEmpty()) return emptyList()

        // Base rows only: materialising the polymorphic pin would load its
        // specialization (and the target being deleted).
        val rows = pinnedItemRepository.findAllRows().associateBy { it.id }
        val memberships = membershipsOf(folderPins.keys + scriptPins.keys)
        val snapshots = mutableListOf<PinnedItemSnapshot>()

        folderPins.forEach { (pinnedItemId, folderId) ->
            rows[pinnedItemId]?.let { row ->
                snapshots += snapshotOf(
                    id = row.id,
                    itemType = PinnedItemType.FOLDER,
                    ordering = row.ordering,
                    targetId = folderId,
                    createdAt = row.createdAt,
                    createdAtHk = row.createdAtHk,
                    membership = memberships[pinnedItemId]
                )
            }
        }
        scriptPins.forEach { (pinnedItemId, scriptId) ->
            rows[pinnedItemId]?.let { row ->
                snapshots += snapshotOf(
                    id = row.id,
                    itemType = PinnedItemType.SHELL_SCRIPT,
                    ordering = row.ordering,
                    targetId = scriptId,
                    createdAt = row.createdAt,
                    createdAtHk = row.createdAtHk,
                    membership = memberships[pinnedItemId]
                )
            }
        }
        return snapshots
    }

    private fun snapshotOf(
        id: Int,
        itemType: PinnedItemType,
        ordering: Int,
        targetId: Int,
        createdAt: Double?,
        createdAtHk: String?,
        membership: Membership?
    ): PinnedItemSnapshot = PinnedItemSnapshot(
        id = id,
        itemType = itemType,
        ordering = ordering,
        targetId = targetId,
        createdAt = createdAt,
        createdAtHk = createdAtHk,
        pinnedWorkspaceId = membership?.pinnedWorkspaceId,
        workspaceOrdering = membership?.ordering
    )

    private fun membershipsOf(ids: Collection<Int>): Map<Int, Membership> {
        if (ids.isEmpty()) return emptyMap()
        return pinnedWorkspaceItemRepository.findMembershipRows(ids).associate { row ->
            val membership = Membership(
                pinnedItemId = (row[0] as Number).toInt(),
                pinnedWorkspaceId = (row[1] as Number).toInt(),
                ordering = (row[2] as Number).toInt()
            )
            membership.pinnedItemId to membership
        }
    }

    private data class Membership(
        val pinnedItemId: Int,
        val pinnedWorkspaceId: Int,
        val ordering: Int
    )
}
