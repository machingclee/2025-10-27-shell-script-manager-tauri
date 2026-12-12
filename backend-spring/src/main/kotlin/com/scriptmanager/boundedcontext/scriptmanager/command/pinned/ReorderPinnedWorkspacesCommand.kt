package com.scriptmanager.boundedcontext.scriptmanager.command.pinned

import com.machingclee.domain.util.common.interfaces.Command

data class ReorderPinnedWorkspacesCommand(
    val fromIndex: Int,
    val toIndex: Int
) : Command<Unit>
