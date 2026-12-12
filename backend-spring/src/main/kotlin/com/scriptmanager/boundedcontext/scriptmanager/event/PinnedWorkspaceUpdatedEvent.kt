package com.scriptmanager.boundedcontext.scriptmanager.event

import com.scriptmanager.common.entity.PinnedWorkspaceDTO

data class PinnedWorkspaceUpdatedEvent(
    val pinnedWorkspace: PinnedWorkspaceDTO
)
