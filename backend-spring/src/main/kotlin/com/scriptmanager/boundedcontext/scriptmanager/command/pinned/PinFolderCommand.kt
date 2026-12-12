package com.scriptmanager.boundedcontext.scriptmanager.command.pinned

import com.machingclee.domain.util.common.interfaces.Command
import com.scriptmanager.common.dto.PinnedItemResponse

/** Pins a folder. Idempotent: pinning an already-pinned folder returns the existing pin. */
data class PinFolderCommand(
    val folderId: Int
) : Command<PinnedItemResponse>
