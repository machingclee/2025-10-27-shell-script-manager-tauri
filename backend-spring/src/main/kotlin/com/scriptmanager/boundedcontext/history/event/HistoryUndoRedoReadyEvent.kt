package com.scriptmanager.boundedcontext.history.event

import com.fasterxml.jackson.annotation.JsonIgnore
import com.machingclee.domain.util.common.interfaces.Command

/**
 * A domain command committed, and the commands that undo and redo it are ready
 * to remember.
 *
 * The bus delivers this event only after the transaction commits, so a
 * rolled-back command (or a policy refusal such as `TagPolicy` rejecting the
 * deletion of an assigned tag) never becomes an undo step.
 *
 * [undo] and [redo] are ignored by Jackson on purpose: `domain-util`'s
 * `DomainEventLogger` serialises every emitted event into the `event` audit
 * table, and a replay command carries a deep subtree snapshot. Writing that
 * into `event.payload` bloats the table and, in a GraalVM native image, fails
 * when a nested snapshot type lacks reflection metadata. The two string fields
 * give the audit log a readable summary instead.
 */
data class HistoryUndoRedoReadyEvent(
    val label: String,
    val undoCommand: String,
    val redoCommand: String,
    @get:JsonIgnore val undo: Command<*>,
    @get:JsonIgnore val redo: Command<*>
)
