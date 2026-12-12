package com.scriptmanager.boundedcontext.scriptmanager.policy

import com.machingclee.domain.util.common.interfaces.Invariant
import com.machingclee.domain.util.common.interfaces.Policy
import com.scriptmanager.boundedcontext.scriptmanager.event.FolderDeletedEvent
import com.scriptmanager.boundedcontext.scriptmanager.event.PinnedItemMovedEvent
import com.scriptmanager.boundedcontext.scriptmanager.event.PinnedItemWorkspaceChangedEvent
import com.scriptmanager.boundedcontext.scriptmanager.event.PinnedWorkspaceDeletedEvent
import com.scriptmanager.boundedcontext.scriptmanager.event.ScriptDeletedEvent
import com.scriptmanager.boundedcontext.scriptmanager.event.WorkspaceDeletedEvent
import com.scriptmanager.common.exception.PinnedScriptDeleteConfirmationRequiredException
import com.scriptmanager.repository.PinnedFolderRepository
import com.scriptmanager.repository.PinnedItemRepository
import com.scriptmanager.repository.PinnedShellScriptRepository
import com.scriptmanager.repository.PinnedWorkspaceItemRepository
import com.scriptmanager.repository.PinnedWorkspaceRepository
import org.springframework.context.event.EventListener
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component

/**
 * Every invariant of the pinned items lives here:
 *
 * 1. **Cleanup** — deleting a folder / script cascades its `pinned_folder` /
 *    `pinned_shell_script` row but leaves the parent `pinned_item` behind; those
 *    orphans are dropped and the remaining order re-indexed.
 * 2. **Delete guard** — a pinned workspace that still contains pins cannot be
 *    deleted. A script that still has `pinned_shell_script` rows is not deleted
 *    until the command says the user confirmed.
 * 3. **Placement uniqueness** — a script or folder may be pinned several times,
 *    but at most one of those pins may sit in a given pinned workspace.
 *
 * All handlers run inside the originating command's transaction, so a throw rolls
 * the command back.
 */
@Component
class PinningPolicy(
    private val pinnedItemRepository: PinnedItemRepository,
    private val pinnedWorkspaceRepository: PinnedWorkspaceRepository,
    private val pinnedWorkspaceItemRepository: PinnedWorkspaceItemRepository,
    private val pinnedShellScriptRepository: PinnedShellScriptRepository,
    private val pinnedFolderRepository: PinnedFolderRepository
) : Policy {

    // ---------------------------------------------------------------- placement

    @EventListener
    @Invariant("A pinned workspace cannot contain the same script or folder twice")
    fun onPinnedItemMoved(event: PinnedItemMovedEvent) {
        event.toWorkspaceId?.let { assertUniqueTarget(it, event.pinnedItemId) }
    }

    @EventListener
    @Invariant("A pinned workspace cannot contain the same script or folder twice")
    fun onPinnedItemWorkspaceChanged(event: PinnedItemWorkspaceChangedEvent) {
        event.pinnedWorkspaceId?.let { assertUniqueTarget(it, event.pinnedItemId) }
    }

    private fun assertUniqueTarget(workspaceId: Int, pinnedItemId: Int) {
        val target = targetOf(pinnedItemId) ?: return
        val members = pinnedWorkspaceItemRepository
            .findAllByPinnedWorkspaceIdOrderByOrderingAsc(workspaceId)
        val clash = members.firstOrNull {
            it.pinnedItemId != pinnedItemId && targetOf(it.pinnedItemId) == target
        } ?: return

        val workspaceName = pinnedWorkspaceRepository.findByIdOrNull(workspaceId)?.name
        val place = if (workspaceName != null) "in '$workspaceName'" else "in this pinned folder"
        throw RuntimeException(
            "Cannot place this pin $place because the same ${target.kind.label} is already pinned there"
        )
    }

    /**
     * What a pin points at, with the id namespace made explicit: a script id and
     * a folder id are separate sequences and must not be compared as numbers.
     */
    private fun targetOf(pinnedItemId: Int): PlacementTarget? {
        pinnedShellScriptRepository.findByIdOrNull(pinnedItemId)?.let {
            return PlacementTarget(kind = TargetKind.SCRIPT, id = it.shellScriptId)
        }
        pinnedFolderRepository.findByIdOrNull(pinnedItemId)?.let {
            return PlacementTarget(kind = TargetKind.FOLDER, id = it.scriptsFolderId)
        }
        return null
    }

    private enum class TargetKind(val label: String) {
        SCRIPT("script"),
        FOLDER("folder")
    }

    private data class PlacementTarget(val kind: TargetKind, val id: Int)

    // -------------------------------------------------------------- delete guard

    @EventListener
    @Invariant("A pinned workspace that still contains pinned items cannot be deleted")
    fun onPinnedWorkspaceDeleted(event: PinnedWorkspaceDeletedEvent) {
        if (event.pinnedItems.isNotEmpty()) {
            throw RuntimeException(
                "Cannot delete pinned workspace '${event.pinnedWorkspace.name}' because it still " +
                    "contains ${event.pinnedItems.size} pinned item(s)"
            )
        }
    }

    // ------------------------------------------------------------------ cleanup

    @EventListener
    @Invariant(
        "A pin whose folder or script was deleted is removed",
        "Remaining pins keep contiguous orderings 0..n-1"
    )
    fun onFolderDeleted(event: FolderDeletedEvent) {
        cleanup()
    }

    @EventListener
    @Invariant("Deleting a script that still has pins requires confirmation")
    fun onScriptDeleted(event: ScriptDeletedEvent) {
        if (event.pinnedShellScripts.isNotEmpty() && !event.confirmPinnedDeletion) {
            throw PinnedScriptDeleteConfirmationRequiredException(
                scriptName = event.script.name,
                pinCount = event.pinnedShellScripts.size,
            )
        }
        cleanup()
    }

    /** A workspace delete cascades into its folders, so pins on them orphan too. */
    @EventListener
    @Invariant("Pins on folders deleted with a workspace are removed")
    fun onWorkspaceDeleted(event: WorkspaceDeletedEvent) {
        cleanup()
    }

    private fun cleanup() {
        // The delete that raised this event may still be pending in the session;
        // the native delete below reads the tables directly.
        pinnedItemRepository.flush()
        pinnedItemRepository.deleteOrphans()

        val remaining = pinnedItemRepository.findAllOrderByOrdering()
        remaining.forEachIndexed { index, item ->
            item.ordering = index
        }
        pinnedItemRepository.saveAll(remaining)
    }
}
