package com.scriptmanager.boundedcontext.scriptmanager.command.script

import com.machingclee.domain.util.common.interfaces.Command

data class DeleteScriptCommand(
    val scriptId: Int,
    val folderId: Int,
    /** Set after the user confirms deleting a script that still has pins. */
    val confirmPinnedDeletion: Boolean = false,
) : Command<Unit>

