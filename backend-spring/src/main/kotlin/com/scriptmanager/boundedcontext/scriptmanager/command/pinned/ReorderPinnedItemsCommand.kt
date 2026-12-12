package com.scriptmanager.boundedcontext.scriptmanager.command.pinned

import com.machingclee.domain.util.common.interfaces.Command

/**
 * Moves one pin from [fromIndex] to [toIndex] inside its scope: the named
 * [pinnedWorkspaceId] group, or the unfiled list when it is null.
 */
data class ReorderPinnedItemsCommand(
    val fromIndex: Int,
    val toIndex: Int,
    val pinnedWorkspaceId: Int? = null
) : Command<Unit>
