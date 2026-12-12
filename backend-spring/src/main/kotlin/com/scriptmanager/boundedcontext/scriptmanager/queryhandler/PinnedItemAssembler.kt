package com.scriptmanager.boundedcontext.scriptmanager.queryhandler

import com.scriptmanager.common.dto.PinnedFolderInfo
import com.scriptmanager.common.dto.PinnedItemResponse
import com.scriptmanager.common.dto.PinnedItemWorkspaceRef
import com.scriptmanager.common.dto.PinnedScriptInfo
import com.scriptmanager.common.entity.PinnedFolder
import com.scriptmanager.common.entity.PinnedItem
import com.scriptmanager.common.entity.PinnedItemType
import com.scriptmanager.common.entity.PinnedShellScript
import com.scriptmanager.common.entity.PinnedWorkspaceItem
import com.scriptmanager.common.entity.ScriptsFolder
import com.scriptmanager.common.entity.ShellScript
import com.scriptmanager.repository.PinnedWorkspaceItemRepository
import com.scriptmanager.repository.PinnedWorkspaceRepository
import org.springframework.stereotype.Component

/**
 * Turns stored [PinnedItem] rows into the API shape the popover renders.
 *
 * The pin is polymorphic, so the specialization comes from the entity type
 * (`is PinnedFolder` / `is PinnedShellScript`) — no subtype lookup. Its
 * membership is a single optional row, so a pin is either unfiled or filed into
 * exactly one group.
 *
 * Pins whose target row has disappeared are skipped: the cleanup policy removes
 * them on delete events, but a pin must never blow up a read when the two are
 * momentarily out of sync.
 */
@Component
class PinnedItemAssembler(
    private val pinnedWorkspaceItemRepository: PinnedWorkspaceItemRepository,
    private val pinnedWorkspaceRepository: PinnedWorkspaceRepository
) {

    fun assemble(items: List<PinnedItem>): List<PinnedItemResponse> {
        if (items.isEmpty()) return emptyList()

        val pinnedItemIds = items.mapNotNull { it.id }
        if (pinnedItemIds.isEmpty()) return emptyList()

        val memberships = pinnedWorkspaceItemRepository
            .findAllByPinnedItemIdIn(pinnedItemIds)
            .associateBy { it.pinnedItemId }

        return items.mapNotNull { item ->
            val pinnedItemId = item.id ?: return@mapNotNull null
            val workspace = memberships[pinnedItemId].toWorkspaceRef()

            when (item) {
                is PinnedFolder -> PinnedItemResponse(
                    id = pinnedItemId,
                    itemType = PinnedItemType.FOLDER,
                    ordering = item.ordering,
                    workspace = workspace,
                    folder = item.scriptsFolder?.toPinnedFolderInfo() ?: return@mapNotNull null
                )

                is PinnedShellScript -> PinnedItemResponse(
                    id = pinnedItemId,
                    itemType = PinnedItemType.SHELL_SCRIPT,
                    ordering = item.ordering,
                    workspace = workspace,
                    script = item.shellScript?.toPinnedScriptInfo() ?: return@mapNotNull null
                )

                else -> null
            }
        }
    }
}

private fun PinnedWorkspaceItem?.toWorkspaceRef(): PinnedItemWorkspaceRef? =
    this?.let { PinnedItemWorkspaceRef(pinnedWorkspaceId = it.pinnedWorkspaceId, ordering = it.ordering) }

/** Root → self chain, cycle-safe (a corrupt `rel_folder_folder` must not hang the read). */
private fun ScriptsFolder.ancestorChain(): List<ScriptsFolder> {
    val chain = mutableListOf<ScriptsFolder>()
    val seen = mutableSetOf<Int>()
    var current: ScriptsFolder? = this
    while (current != null) {
        val id = current.id ?: break
        if (!seen.add(id)) break
        chain.add(current)
        current = current.parentFolder
    }
    return chain.asReversed()
}

private fun ScriptsFolder.toPinnedFolderInfo(): PinnedFolderInfo {
    val chain = ancestorChain()
    val selfId = id ?: 0
    return PinnedFolderInfo(
        id = selfId,
        name = name,
        rootFolderId = chain.firstOrNull()?.id ?: selfId,
        folderPath = chain.mapNotNull { it.id },
        pathLabel = chain.joinToString(" / ") { it.name }
    )
}

private fun ShellScript.toPinnedScriptInfo(): PinnedScriptInfo {
    val parentChain = parentFolder?.ancestorChain() ?: emptyList()
    return PinnedScriptInfo(
        id = id ?: 0,
        name = name,
        command = command,
        showShell = showShell,
        isMarkdown = isMarkdown,
        parentFolderId = parentFolder?.id,
        rootFolderId = parentChain.firstOrNull()?.id,
        parentFolderPath = parentChain.joinToString(" / ") { it.name }
    )
}
