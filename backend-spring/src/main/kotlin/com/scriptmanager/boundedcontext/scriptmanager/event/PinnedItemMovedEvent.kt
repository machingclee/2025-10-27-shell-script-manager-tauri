package com.scriptmanager.boundedcontext.scriptmanager.event

/** A pin changed group (or moved to/from the unfiled list) and its position. */
data class PinnedItemMovedEvent(
    val pinnedItemId: Int,
    val fromWorkspaceId: Int?,
    val toWorkspaceId: Int?,
    val insertIndex: Int
)
