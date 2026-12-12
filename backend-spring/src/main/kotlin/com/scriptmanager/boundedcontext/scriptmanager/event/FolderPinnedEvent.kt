package com.scriptmanager.boundedcontext.scriptmanager.event

/**
 * Raised after a folder pin is created. Re-used when the pin already existed is
 * NOT raised — the handler returns the existing pin silently.
 */
data class FolderPinnedEvent(
    val pinnedItemId: Int,
    val folderId: Int
)
