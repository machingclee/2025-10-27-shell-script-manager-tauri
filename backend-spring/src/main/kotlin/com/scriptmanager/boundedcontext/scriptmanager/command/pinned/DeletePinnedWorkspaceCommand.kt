package com.scriptmanager.boundedcontext.scriptmanager.command.pinned

import com.machingclee.domain.util.common.interfaces.Command

/**
 * Deletes the group only. Its pins survive and become unfiled; only the join rows
 * (memberships) are removed, by the DB cascade.
 */
data class DeletePinnedWorkspaceCommand(
    val pinnedWorkspaceId: Int
) : Command<Unit>
