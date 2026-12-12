package com.scriptmanager.boundedcontext.scriptmanager.command.pinned

import com.machingclee.domain.util.common.interfaces.Command
import com.scriptmanager.common.dto.PinnedItemResponse

/** Pins a shell script (or markdown). Idempotent like [PinFolderCommand]. */
data class PinShellScriptCommand(
    val scriptId: Int
) : Command<PinnedItemResponse>
