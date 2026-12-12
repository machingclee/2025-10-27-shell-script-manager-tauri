package com.scriptmanager.boundedcontext.scriptmanager.command.pinned

import com.machingclee.domain.util.common.interfaces.Command
import com.scriptmanager.common.entity.PinnedWorkspaceDTO

/** Creates a group that pinned items can be organised into (appended at the end). */
data class CreatePinnedWorkspaceCommand(
    val name: String
) : Command<PinnedWorkspaceDTO>
