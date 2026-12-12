package com.scriptmanager.boundedcontext.scriptmanager.event

import com.scriptmanager.common.entity.PinnedShellScriptDTO
import com.scriptmanager.common.entity.ShellScriptDTO


data class ScriptDeletedEvent(
    val folderId: Int,
    val script: ShellScriptDTO,
    /** Pins that pointed at [script] before the delete. Empty for cascade deletes. */
    val pinnedShellScripts: List<PinnedShellScriptDTO> = emptyList(),
    /** True once the user has confirmed that those pins should be removed too. */
    val confirmPinnedDeletion: Boolean = false,
)

