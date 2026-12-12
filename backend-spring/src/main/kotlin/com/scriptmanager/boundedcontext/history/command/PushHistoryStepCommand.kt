package com.scriptmanager.boundedcontext.history.command

import com.fasterxml.jackson.annotation.JsonIgnore
import com.machingclee.domain.util.common.interfaces.Command

/**
 * Remember one committed change on the session undo stack.
 *
 * [undo] and [redo] are ignored by Jackson for the same reason as on
 * [com.scriptmanager.boundedcontext.history.event.HistoryUndoRedoReadyEvent]:
 * the audit log must not store the snapshot those commands carry. The live
 * objects are what the handler pushes.
 */
data class PushHistoryStepCommand(
    val label: String,
    val undoCommand: String,
    val redoCommand: String,
    @get:JsonIgnore val undo: Command<*>,
    @get:JsonIgnore val redo: Command<*>
) : Command<Unit>
