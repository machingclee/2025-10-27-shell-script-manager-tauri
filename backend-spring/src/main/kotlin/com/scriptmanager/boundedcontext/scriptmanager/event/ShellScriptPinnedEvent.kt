package com.scriptmanager.boundedcontext.scriptmanager.event

data class ShellScriptPinnedEvent(
    val pinnedItemId: Int,
    val scriptId: Int
)
