package com.scriptmanager.boundedcontext.history.command

import com.machingclee.domain.util.common.interfaces.Command
import com.scriptmanager.boundedcontext.history.service.HistoryDirection
import com.scriptmanager.boundedcontext.history.service.HistoryStatus

/** Cmd+Z (UNDO) or Cmd+Y / Cmd+Shift+Z (REDO). [com.scriptmanager.controller.HistoryController] is the only caller. */
data class ApplyHistoryCommand(
    val direction: HistoryDirection
) : Command<HistoryStatus>
