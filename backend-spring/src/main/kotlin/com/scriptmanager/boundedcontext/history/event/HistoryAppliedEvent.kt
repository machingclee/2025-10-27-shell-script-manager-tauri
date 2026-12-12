package com.scriptmanager.boundedcontext.history.event

import com.scriptmanager.boundedcontext.history.service.HistoryDirection

/**
 * An undo or redo command committed. The policy moves that step to the other
 * stack.
 */
data class HistoryAppliedEvent(
    val direction: HistoryDirection
)
