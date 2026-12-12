package com.scriptmanager.boundedcontext.scriptmanager.command.pinned

import com.machingclee.domain.util.common.interfaces.Command
import com.scriptmanager.common.entity.PinnedWorkspaceDTO

/** Renames a pinned workspace. */
data class UpdatePinnedWorkspaceCommand(
    val id: Int,
    val name: String
) : Command<PinnedWorkspaceDTO>
