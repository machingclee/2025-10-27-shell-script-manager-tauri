package com.scriptmanager.boundedcontext.scriptmanager.event

data class PinnedItemsReorderedEvent(
    val fromIndex: Int,
    val toIndex: Int,
    /** null = the unfiled list was reordered. */
    val pinnedWorkspaceId: Int?
)
