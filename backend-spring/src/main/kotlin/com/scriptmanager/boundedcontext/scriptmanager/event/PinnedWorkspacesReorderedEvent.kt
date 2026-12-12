package com.scriptmanager.boundedcontext.scriptmanager.event

data class PinnedWorkspacesReorderedEvent(
    val fromIndex: Int,
    val toIndex: Int
)
