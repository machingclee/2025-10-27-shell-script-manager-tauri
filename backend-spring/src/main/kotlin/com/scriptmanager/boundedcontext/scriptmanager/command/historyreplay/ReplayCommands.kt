package com.scriptmanager.boundedcontext.scriptmanager.command.historyreplay

import com.machingclee.domain.util.common.interfaces.Command
import com.scriptmanager.boundedcontext.scriptmanager.snapshot.FolderTreeSnapshot
import com.scriptmanager.boundedcontext.scriptmanager.snapshot.PinnedItemSnapshot
import com.scriptmanager.boundedcontext.scriptmanager.snapshot.ScriptSnapshot
import com.scriptmanager.boundedcontext.scriptmanager.snapshot.TagFolderSnapshot
import com.scriptmanager.boundedcontext.scriptmanager.snapshot.TagSnapshot
import com.scriptmanager.boundedcontext.scriptmanager.snapshot.WorkspaceSnapshot

/**
 * Internal undo / redo replay commands.
 *
 * These are **plumbing, never user actions**: their handlers insert the exact
 * rows a previous command removed (ids included) with native SQL, emit no
 * domain events and never call `recordHistory`. Undo and redo surface them only
 * through [com.scriptmanager.boundedcontext.history.command.ApplyHistoryCommand].
 */

/** Put a deleted (or about-to-be-redone) script back, under its original id. */
data class RestoreScriptCommand(
    val snapshot: ScriptSnapshot
) : Command<Unit>

/** Put a deleted folder subtree back: every descendant folder, script, tag link and pin. */
data class RestoreFolderTreeCommand(
    val snapshot: FolderTreeSnapshot
) : Command<Unit>

/** Put a deleted workspace back with its statuses, folders, scripts and pins. */
data class RestoreWorkspaceCommand(
    val snapshot: WorkspaceSnapshot
) : Command<Unit>

/** Put a deleted tag back. */
data class RestoreTagCommand(
    val snapshot: TagSnapshot
) : Command<Unit>

/**
 * Put a deleted tag folder back. `tag.tag_folder_id` is set to NULL by the FK's
 * `ON DELETE SET NULL`, so the former members have to be re-pointed explicitly.
 */
data class RestoreTagFolderCommand(
    val snapshot: TagFolderSnapshot,
    val orderedFolderIds: List<Int>,
    val memberTagIds: List<Int>
) : Command<Unit>

/** Put one pin back and restore the full pin order. */
data class RestorePinnedItemCommand(
    val snapshot: PinnedItemSnapshot,
    val orderedPinnedItemIds: List<Int>
) : Command<Unit>

/**
 * Put a script back into [targetFolderId] at its original slot.
 *
 * Moving a script prepends it to index 0 and renumbers both folders, so simply
 * moving it back would drop it at the top of the original folder instead of its
 * old position. [sourceOrderedScriptIds] is the folder it currently sits in;
 * [targetOrderedScriptIds] is the folder it belonged to.
 */
data class RestoreScriptLocationCommand(
    val scriptId: Int,
    val targetFolderId: Int,
    val sourceFolderId: Int,
    val sourceOrderedScriptIds: List<Int>,
    val targetOrderedScriptIds: List<Int>
) : Command<Unit>

/**
 * Put a folder back into [targetWorkspaceId] (`null` = root level) at its
 * original slot. Mirror of [RestoreScriptLocationCommand] for the
 * workspace / root-level container.
 */
data class RestoreFolderWorkspaceCommand(
    val folderId: Int,
    val targetWorkspaceId: Int?,
    val sourceWorkspaceId: Int?,
    val sourceOrderedFolderIds: List<Int>,
    val targetOrderedFolderIds: List<Int>
) : Command<Unit>
