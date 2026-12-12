package com.scriptmanager.boundedcontext.scriptmanager.command.pinned

import com.machingclee.domain.util.common.interfaces.Command

/**
 * Drag-and-drop placement: move one pin out of [fromWorkspaceId] (a group, or the
 * unfiled list when null) and insert it into [toWorkspaceId] at [insertIndex].
 *
 * [insertIndex] is the insertion point in the target list *as it was displayed*
 * (0..size). A pin can already be a member of the target group (membership is
 * many-to-many), so the handler removes it from that list before inserting.
 * Moving onto the unfiled list unfiles the pin (all memberships are dropped).
 */
data class MovePinnedItemCommand(
    val pinnedItemId: Int,
    val fromWorkspaceId: Int?,
    val toWorkspaceId: Int?,
    val insertIndex: Int
) : Command<Unit>
