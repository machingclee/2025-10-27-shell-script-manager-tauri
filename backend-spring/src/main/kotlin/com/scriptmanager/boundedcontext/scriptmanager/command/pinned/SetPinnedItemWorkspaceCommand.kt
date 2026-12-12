package com.scriptmanager.boundedcontext.scriptmanager.command.pinned

import com.machingclee.domain.util.common.interfaces.Command

/**
 * Files a pin into one group, or unfiles it when [pinnedWorkspaceId] is null.
 * Membership is 1:1 (a pin is in at most one group), so this replaces the old
 * membership rather than adding to a set.
 */
data class SetPinnedItemWorkspaceCommand(
    val pinnedItemId: Int,
    val pinnedWorkspaceId: Int?
) : Command<Unit>
