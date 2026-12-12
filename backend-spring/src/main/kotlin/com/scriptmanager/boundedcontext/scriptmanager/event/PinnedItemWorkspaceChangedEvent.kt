package com.scriptmanager.boundedcontext.scriptmanager.event

data class PinnedItemWorkspaceChangedEvent(
    val pinnedItemId: Int,
    /** Null when the pin was unfiled. */
    val pinnedWorkspaceId: Int?
)
