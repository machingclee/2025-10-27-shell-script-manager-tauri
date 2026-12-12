package com.scriptmanager.boundedcontext.scriptmanager.event

import com.scriptmanager.common.entity.PinnedWorkspaceDTO

data class PinnedWorkspaceCreatedEvent(
    val pinnedWorkspace: PinnedWorkspaceDTO
)
