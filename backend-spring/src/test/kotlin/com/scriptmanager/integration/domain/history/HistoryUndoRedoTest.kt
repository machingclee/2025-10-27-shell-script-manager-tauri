package com.scriptmanager.integration.domain.history

import com.machingclee.domain.util.common.interfaces.CommandBus
import com.scriptmanager.boundedcontext.history.command.ApplyHistoryCommand
import com.scriptmanager.boundedcontext.history.service.HISTORY_LIMIT
import com.scriptmanager.boundedcontext.history.service.HistoryDirection
import com.scriptmanager.boundedcontext.history.service.HistoryStatus
import com.scriptmanager.boundedcontext.history.service.SessionHistory
import com.scriptmanager.boundedcontext.scriptmanager.command.appstate.UpdateAppStateCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.folder.AddSubfolderCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.folder.CreateFolderCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.folder.DeleteFolderCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.folder.ReorderScriptsCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.pinned.CreatePinnedWorkspaceCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.pinned.PinShellScriptCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.pinned.SetPinnedItemWorkspaceCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.pinned.UnpinItemCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.script.AssignTagToScriptCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.script.CreateScriptCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.script.CreateScriptHistoryCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.script.DeleteScriptCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.script.MoveScriptToFolderCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.script.UpdateScriptCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.tag.CreateTagCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.tag.CreateTagFolderCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.tag.DeleteTagCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.tag.DeleteTagFolderCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.tag.UpdateTagCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.workspace.CreateFolderInWorkspaceCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.workspace.CreateWorkspaceCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.workspace.DeleteWorkspaceCommand
import com.scriptmanager.common.exception.HistoryEmptyException
import com.scriptmanager.common.exception.PinnedScriptDeleteConfirmationRequiredException
import com.scriptmanager.integration.BaseTest
import com.scriptmanager.repository.EventRepository
import com.scriptmanager.repository.PinnedItemRepository
import com.scriptmanager.repository.PinnedShellScriptRepository
import com.scriptmanager.repository.PinnedWorkspaceItemRepository
import com.scriptmanager.repository.ScriptsFolderRepository
import com.scriptmanager.repository.ShellScriptRepository
import com.scriptmanager.repository.TagFolderRepository
import com.scriptmanager.repository.TagRepository
import com.scriptmanager.repository.WorkspaceRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.data.repository.findByIdOrNull

/**
 * `Cmd+Z` / `Cmd+Y` over the whole Domain.
 *
 * These cases are deliberately **not** `@Transactional`: an undo step is pushed
 * by `HistoryPolicy` in `afterCommit()`, so a test transaction that rolled back
 * would never exercise the mechanism at all.
 */
class HistoryUndoRedoTest(
    private val eventRepository: EventRepository,
    private val commandBus: CommandBus,
    private val history: SessionHistory,
    private val folderRepository: ScriptsFolderRepository,
    private val scriptRepository: ShellScriptRepository,
    private val tagRepository: TagRepository,
    private val tagFolderRepository: TagFolderRepository,
    private val workspaceRepository: WorkspaceRepository,
    private val pinnedItemRepository: PinnedItemRepository,
    private val pinnedShellScriptRepository: PinnedShellScriptRepository,
    private val pinnedWorkspaceItemRepository: PinnedWorkspaceItemRepository
) : BaseTest(eventRepository) {

    private fun undo(): HistoryStatus = commandBus.send(ApplyHistoryCommand(HistoryDirection.UNDO))

    private fun redo(): HistoryStatus = commandBus.send(ApplyHistoryCommand(HistoryDirection.REDO))

    private fun folderIds(folderId: Int): List<Int> =
        scriptRepository.findByFolderId(folderId).mapNotNull { it.id }

    private fun uniq(prefix: String) = "${prefix}_${System.nanoTime()}"

    private fun newFolder(prefix: String): Int = commandBus.send(CreateFolderCommand(uniq(prefix))).id!!

    // ------------------------------------------------------------------
    // Stack mechanics
    // ------------------------------------------------------------------

    @Test
    fun `An empty stack refuses to undo and redo`() {
        val undoError = assertThrows(HistoryEmptyException::class.java) { undo() }
        assertEquals("Nothing to undo", undoError.message)

        val redoError = assertThrows(HistoryEmptyException::class.java) { redo() }
        assertEquals("Nothing to redo", redoError.message)
    }

    @Test
    fun `A new write clears the redo stack`() {
        val first = commandBus.send(CreateFolderCommand(uniq("HistRedo")))
        undo()
        assertTrue(history.currentStatus().canRedo)

        commandBus.send(CreateFolderCommand(uniq("HistRedo2")))

        assertFalse(history.currentStatus().canRedo)
        // `first` stays undone; the new write did not resurrect it.
        assertNull(folderRepository.findByIdOrNull(first.id!!))
    }

    @Test
    fun `A no-op update does not push a step`() {
        val script = commandBus.send(CreateScriptCommand(newFolder("HistNoopFolder"), "same", "echo same"))
        history.clear()

        commandBus.send(
            UpdateScriptCommand(
                id = script.id!!,
                name = "same",
                command = "echo same",
                showShell = false,
                locked = false
            )
        )

        assertFalse(history.currentStatus().canUndo)
    }

    @Test
    fun `A reorder that does not move anything does not push a step`() {
        val folderId = newFolder("HistNoopReorder")
        commandBus.send(CreateScriptCommand(folderId, "only", "echo only"))
        history.clear()

        commandBus.send(ReorderScriptsCommand(folderId = folderId, fromIndex = 0, toIndex = 0))

        assertFalse(history.currentStatus().canUndo)
    }

    @Test
    fun `A policy refusal leaves the stack untouched`() {
        val script = commandBus.send(CreateScriptCommand(newFolder("HistPolicyFolder"), "policied", "echo p"))
        val tag = commandBus.send(CreateTagCommand(uniq("HistPolicyTag")))
        commandBus.send(AssignTagToScriptCommand(script.id!!, listOf(tag.id!!)))
        history.clear()

        // TagPolicy throws on TagDeletedEvent, rolling the transaction back.
        assertThrows(RuntimeException::class.java) {
            commandBus.send(DeleteTagCommand(tag.id!!))
        }

        assertFalse(history.currentStatus().canUndo)
        assertNotNull(tagRepository.findByIdOrNull(tag.id!!))
    }

    @Test
    fun `Excluded commands never reach the stack`() {
        val folderId = newFolder("HistExcluded")
        val script = commandBus.send(CreateScriptCommand(folderId, "excluded", "echo e"))
        history.clear()

        commandBus.send(UpdateAppStateCommand(null, folderId, null, null, null, null))
        commandBus.send(CreateScriptHistoryCommand(scriptId = script.id!!, time = System.currentTimeMillis()))

        assertFalse(history.currentStatus().canUndo)
    }

    @Test
    fun `The stack keeps at most HISTORY_LIMIT steps`() {
        repeat(HISTORY_LIMIT + 5) {
            commandBus.send(CreateFolderCommand(uniq("HistLimit")))
        }
        var undone = 0
        while (history.currentStatus().canUndo) {
            undo()
            undone++
        }
        assertEquals(HISTORY_LIMIT, undone)
    }

    @Test
    fun `The audit payload keeps the replay commands out`() {
        commandBus.send(CreateFolderCommand(uniq("HistAudit")))

        val payload = eventRepository.findAll()
            .first { it.getEventType() == "HistoryUndoRedoReadyEvent" }
            .payload

        // `undo` / `redo` are @JsonIgnore'd: a deep subtree snapshot in
        // `event.payload` would bloat the audit table and needs reflection
        // metadata for every nested snapshot type in a native image.
        assertTrue(payload.contains("undoCommand"))
        assertTrue(payload.contains("redoCommand"))
        assertFalse(payload.contains("\"undo\":"))
        assertFalse(payload.contains("\"redo\":"))
    }

    // ------------------------------------------------------------------
    // Folders
    // ------------------------------------------------------------------

    @Test
    fun `Create folder round trip keeps the id and the name`() {
        val name = uniq("HistCreateFolder")
        val folder = commandBus.send(CreateFolderCommand(name))
        val folderId = folder.id!!

        val undone = undo()
        assertEquals("Create folder", undone.label)
        assertFalse(undone.canUndo)
        assertTrue(undone.canRedo)
        assertNull(folderRepository.findByIdOrNull(folderId))

        redo()
        val restored = folderRepository.findByIdOrNull(folderId)
        assertNotNull(restored)
        assertEquals(name, restored!!.name)
    }

    @Test
    fun `Delete folder restores the whole subtree verbatim`() {
        val root = commandBus.send(CreateFolderCommand(uniq("HistTreeRoot")))
        val sub = commandBus.send(AddSubfolderCommand(root.id!!, "Sub"))
        val grandChild = commandBus.send(AddSubfolderCommand(sub.id!!, "GrandChild"))
        val script = commandBus.send(CreateScriptCommand(grandChild.id!!, "deep", "echo deep"))
        history.clear()

        commandBus.send(DeleteFolderCommand(root.id!!))
        assertNull(folderRepository.findByIdOrNull(root.id!!))
        assertNull(folderRepository.findByIdOrNull(sub.id!!))
        assertNull(folderRepository.findByIdOrNull(grandChild.id!!))
        assertNull(scriptRepository.findByIdOrNull(script.id!!))

        undo()

        val restoredRoot = folderRepository.findByIdOrNull(root.id!!)
        assertNotNull(restoredRoot)
        assertEquals(root.name, restoredRoot!!.name)

        val restoredSub = folderRepository.findByIdOrNull(sub.id!!)
        assertNotNull(restoredSub)
        assertEquals(root.id, restoredSub!!.parentFolder?.id)

        val restoredGrandChild = folderRepository.findByIdOrNull(grandChild.id!!)
        assertNotNull(restoredGrandChild)
        assertEquals(sub.id, restoredGrandChild!!.parentFolder?.id)

        val restoredScript = scriptRepository.findByIdOrNull(script.id!!)
        assertNotNull(restoredScript)
        assertEquals(grandChild.id, restoredScript!!.parentFolder?.id)
        assertEquals("echo deep", restoredScript.command)
    }

    // ------------------------------------------------------------------
    // Scripts
    // ------------------------------------------------------------------

    @Test
    fun `Create script round trip keeps the id and the exact slot`() {
        val folderId = newFolder("HistScriptFolder")
        val first = commandBus.send(CreateScriptCommand(folderId, "first", "echo 1"))
        val second = commandBus.send(CreateScriptCommand(folderId, "second", "echo 2"))
        // addAndReorderScript prepends, so the newest script sits at index 0.
        assertEquals(listOf(second.id!!, first.id!!), folderIds(folderId))

        undo()
        assertEquals(listOf(first.id!!), folderIds(folderId))

        redo()
        assertEquals(listOf(second.id!!, first.id!!), folderIds(folderId))
        assertEquals("second", scriptRepository.findByIdOrNull(second.id!!)!!.name)
    }

    @Test
    fun `Update script round trip restores every field`() {
        val script = commandBus.send(CreateScriptCommand(newFolder("HistUpdateFolder"), "before", "echo before"))

        commandBus.send(
            UpdateScriptCommand(
                id = script.id!!,
                name = "after",
                command = "echo after",
                showShell = true,
                locked = true
            )
        )
        assertEquals("after", scriptRepository.findByIdOrNull(script.id!!)!!.name)

        undo()
        val restored = scriptRepository.findByIdOrNull(script.id!!)!!
        assertEquals("before", restored.name)
        assertEquals("echo before", restored.command)
        assertFalse(restored.showShell)
        assertFalse(restored.locked == true)

        redo()
        val reapplied = scriptRepository.findByIdOrNull(script.id!!)!!
        assertEquals("after", reapplied.name)
        assertEquals("echo after", reapplied.command)
        assertTrue(reapplied.showShell)
        assertTrue(reapplied.locked == true)
    }

    @Test
    fun `Delete script restores its row, tags, pin and slot`() {
        val folderId = newFolder("HistDeleteScriptFolder")
        val keeper = commandBus.send(CreateScriptCommand(folderId, "keeper", "echo k"))
        val victim = commandBus.send(CreateScriptCommand(folderId, "victim", "echo v"))
        val tag = commandBus.send(CreateTagCommand(uniq("HistDeleteScriptTag")))
        commandBus.send(AssignTagToScriptCommand(victim.id!!, listOf(tag.id!!)))
        commandBus.send(PinShellScriptCommand(victim.id!!))

        val orderBefore = folderIds(folderId)
        history.clear()

        commandBus.send(
            DeleteScriptCommand(
                scriptId = victim.id!!,
                folderId = folderId,
                confirmPinnedDeletion = true,
            )
        )
        assertNull(scriptRepository.findByIdOrNull(victim.id!!))
        assertTrue(pinnedShellScriptRepository.findAllByShellScriptIdIn(listOf(victim.id!!)).isEmpty())

        undo()

        assertNotNull(scriptRepository.findByIdOrNull(victim.id!!))
        assertEquals(orderBefore, folderIds(folderId))

        val tagIds = scriptRepository.fetchAssignedTags(listOf(victim.id!!))
            .first { it.id == victim.id }
            .assignedTags
            .map { it.tagId }
        assertEquals(listOf(tag.id!!), tagIds)

        val restoredPin = pinnedShellScriptRepository.findAllByShellScriptIdIn(listOf(victim.id!!)).single()
        assertNotNull(pinnedItemRepository.findByIdOrNull(restoredPin.id!!))

        // `keeper` never moved and is still in the folder.
        assertTrue(folderIds(folderId).contains(keeper.id!!))
    }

    @Test
    fun `Delete script with a pin is refused until the deletion is confirmed`() {
        val folderId = newFolder("HistPinnedDeleteGuard")
        val victim = commandBus.send(CreateScriptCommand(folderId, "pinned", "echo p"))
        commandBus.send(PinShellScriptCommand(victim.id!!))

        val error = assertThrows(PinnedScriptDeleteConfirmationRequiredException::class.java) {
            commandBus.send(DeleteScriptCommand(scriptId = victim.id!!, folderId = folderId))
        }
        assertTrue(error.message!!.contains("pinned"))
        assertNotNull(scriptRepository.findByIdOrNull(victim.id!!))
        assertEquals(1, pinnedShellScriptRepository.findAllByShellScriptIdIn(listOf(victim.id!!)).size)

        commandBus.send(
            DeleteScriptCommand(
                scriptId = victim.id!!,
                folderId = folderId,
                confirmPinnedDeletion = true,
            )
        )
        assertNull(scriptRepository.findByIdOrNull(victim.id!!))
        assertTrue(pinnedShellScriptRepository.findAllByShellScriptIdIn(listOf(victim.id!!)).isEmpty())
    }

    @Test
    fun `Reorder scripts round trip restores the order`() {
        val folderId = newFolder("HistReorderFolder")
        commandBus.send(CreateScriptCommand(folderId, "a", "echo a"))
        commandBus.send(CreateScriptCommand(folderId, "b", "echo b"))
        val c = commandBus.send(CreateScriptCommand(folderId, "c", "echo c"))
        val orderBefore = folderIds(folderId)
        history.clear()

        commandBus.send(ReorderScriptsCommand(folderId = folderId, fromIndex = 0, toIndex = 2))
        val orderAfter = folderIds(folderId)
        assertTrue(orderAfter != orderBefore)

        undo()
        assertEquals(orderBefore, folderIds(folderId))

        redo()
        assertEquals(orderAfter, folderIds(folderId))
        assertEquals(c.id!!, orderAfter.last())
    }

    @Test
    fun `Move script round trip restores both folders exactly`() {
        val sourceId = newFolder("HistMoveSource")
        val targetId = newFolder("HistMoveTarget")
        commandBus.send(CreateScriptCommand(sourceId, "s0", "echo 0"))
        val mover = commandBus.send(CreateScriptCommand(sourceId, "mover", "echo m"))
        commandBus.send(CreateScriptCommand(targetId, "t0", "echo t0"))

        val sourceBefore = folderIds(sourceId)
        val targetBefore = folderIds(targetId)
        history.clear()

        commandBus.send(MoveScriptToFolderCommand(scriptId = mover.id!!, targetFolderId = targetId))
        assertTrue(folderIds(sourceId).none { it == mover.id })
        assertEquals(mover.id, folderIds(targetId).first())

        undo()
        assertEquals(sourceBefore, folderIds(sourceId))
        assertEquals(targetBefore, folderIds(targetId))

        redo()
        assertEquals(mover.id, folderIds(targetId).first())
    }

    // ------------------------------------------------------------------
    // Tags & tag folders
    // ------------------------------------------------------------------

    @Test
    fun `Tag create, update and delete round trip`() {
        val originalName = uniq("HistTag")
        val tag = commandBus.send(CreateTagCommand(originalName))
        val tagId = tag.id!!

        commandBus.send(UpdateTagCommand(id = tagId, name = "${originalName}_renamed", tagFolderId = null))
        assertEquals("${originalName}_renamed", tagRepository.findByIdOrNull(tagId)!!.name)

        undo()
        assertEquals(originalName, tagRepository.findByIdOrNull(tagId)!!.name)

        redo()
        assertEquals("${originalName}_renamed", tagRepository.findByIdOrNull(tagId)!!.name)

        commandBus.send(DeleteTagCommand(tagId))
        assertNull(tagRepository.findByIdOrNull(tagId))

        undo()
        assertEquals("${originalName}_renamed", tagRepository.findByIdOrNull(tagId)!!.name)
    }

    @Test
    fun `Delete tag folder restores its member tags`() {
        val tagFolder = commandBus.send(CreateTagFolderCommand(uniq("HistTagFolder")))
        val tagFolderId = tagFolder.id!!
        val tag = commandBus.send(CreateTagCommand(uniq("HistMemberTag"), tagFolderId))
        history.clear()

        commandBus.send(DeleteTagFolderCommand(tagFolderId))
        assertNull(tagFolderRepository.findByIdOrNull(tagFolderId))
        // The FK is ON DELETE SET NULL, so the member lost its group.
        assertNull(tagRepository.findByIdOrNull(tag.id!!)!!.tagFolderId)

        undo()

        assertNotNull(tagFolderRepository.findByIdOrNull(tagFolderId))
        assertEquals(tagFolderId, tagRepository.findByIdOrNull(tag.id!!)!!.tagFolderId)
    }

    // ------------------------------------------------------------------
    // Pins
    // ------------------------------------------------------------------

    @Test
    fun `Unpin round trip restores the pin under its original id`() {
        val script = commandBus.send(CreateScriptCommand(newFolder("HistPinFolder"), "pinned", "echo p"))
        val pin = commandBus.send(PinShellScriptCommand(script.id!!))
        history.clear()

        commandBus.send(UnpinItemCommand(pin.id))
        assertNull(pinnedItemRepository.findByIdOrNull(pin.id))

        undo()
        assertNotNull(pinnedItemRepository.findByIdOrNull(pin.id))
        assertNotNull(pinnedShellScriptRepository.findByIdOrNull(pin.id))

        redo()
        assertNull(pinnedItemRepository.findByIdOrNull(pin.id))
    }

    @Test
    fun `Unpin of one pin leaves the other pins of the same script`() {
        val script = commandBus.send(CreateScriptCommand(newFolder("HistPinMany"), "twice", "echo p"))
        val first = commandBus.send(PinShellScriptCommand(script.id!!))
        val second = commandBus.send(PinShellScriptCommand(script.id!!))
        history.clear()

        commandBus.send(UnpinItemCommand(first.id))
        assertNull(pinnedShellScriptRepository.findByIdOrNull(first.id))
        assertNotNull(pinnedShellScriptRepository.findByIdOrNull(second.id))

        undo()

        assertNotNull(pinnedShellScriptRepository.findByIdOrNull(first.id))
        assertEquals(script.id!!, pinnedShellScriptRepository.findByIdOrNull(first.id)!!.shellScriptId)
        assertEquals(script.id!!, pinnedShellScriptRepository.findByIdOrNull(second.id)!!.shellScriptId)
    }

    @Test
    fun `Unpin restores a pin into the folder it was filed in`() {
        val script = commandBus.send(CreateScriptCommand(newFolder("HistPinFoldered"), "filed", "echo p"))
        val pin = commandBus.send(PinShellScriptCommand(script.id!!))
        val workspace = commandBus.send(CreatePinnedWorkspaceCommand(uniq("HistPinGroup")))
        commandBus.send(SetPinnedItemWorkspaceCommand(pin.id, workspace.id))
        history.clear()

        commandBus.send(UnpinItemCommand(pin.id))
        assertNull(pinnedWorkspaceItemRepository.findByPinnedItemId(pin.id))

        undo()

        val membership = pinnedWorkspaceItemRepository.findByPinnedItemId(pin.id)
        assertNotNull(membership)
        assertEquals(workspace.id!!, membership!!.pinnedWorkspaceId)
        assertNotNull(pinnedShellScriptRepository.findByIdOrNull(pin.id))
    }

    // ------------------------------------------------------------------
    // Workspaces
    // ------------------------------------------------------------------

    @Test
    fun `Delete workspace restores it with its folders and scripts`() {
        val workspace = commandBus.send(CreateWorkspaceCommand(uniq("HistWorkspace")))
        val workspaceId = workspace.id!!
        val folder = commandBus.send(
            CreateFolderInWorkspaceCommand(workspaceId = workspaceId, name = "inner")
        )
        val script = commandBus.send(CreateScriptCommand(folder.id!!, "inside", "echo inside"))
        history.clear()

        commandBus.send(DeleteWorkspaceCommand(workspaceId))
        assertNull(workspaceRepository.findByIdOrNull(workspaceId))
        assertNull(folderRepository.findByIdOrNull(folder.id!!))
        assertNull(scriptRepository.findByIdOrNull(script.id!!))

        undo()

        assertNotNull(workspaceRepository.findByIdOrNull(workspaceId))
        val restoredFolder = folderRepository.findByIdOrNull(folder.id!!)
        assertNotNull(restoredFolder)
        assertEquals(workspaceId, restoredFolder!!.parentWorkspace?.id)

        val restoredScript = scriptRepository.findByIdOrNull(script.id!!)
        assertNotNull(restoredScript)
        assertEquals("echo inside", restoredScript!!.command)
    }

    // ------------------------------------------------------------------
    // Chains
    // ------------------------------------------------------------------

    @Test
    fun `A chained sequence unwinds and replays in order`() {
        // The tag is created before the recorded chain, so it is not itself a step.
        val tag = commandBus.send(CreateTagCommand(uniq("HistChainTag")))
        history.clear()

        val folder = commandBus.send(CreateFolderCommand(uniq("HistChain")))
        val folderId = folder.id!!
        val script = commandBus.send(CreateScriptCommand(folderId, "chain", "echo v1"))
        commandBus.send(AssignTagToScriptCommand(script.id!!, listOf(tag.id!!)))
        commandBus.send(
            UpdateScriptCommand(
                id = script.id!!,
                name = "chain",
                command = "echo v2",
                showShell = false,
                locked = false
            )
        )
        val pin = commandBus.send(PinShellScriptCommand(script.id!!))

        // The layout right after the chain — this is what replaying must reproduce.
        val scriptIdsAfterChain = folderIds(folderId)
        assertEquals(1, scriptIdsAfterChain.size)

        // Unwind every step.
        while (history.currentStatus().canUndo) {
            undo()
        }
        assertNull(folderRepository.findByIdOrNull(folderId))
        assertNull(scriptRepository.findByIdOrNull(script.id!!))
        assertTrue(pinnedShellScriptRepository.findAllByShellScriptIdIn(listOf(script.id!!)).isEmpty())
        // The tag predates the chain, so it survives; only its assignment is undone.
        assertNotNull(tagRepository.findByIdOrNull(tag.id!!))

        // Replay every step.
        while (history.currentStatus().canRedo) {
            redo()
        }

        assertNotNull(folderRepository.findByIdOrNull(folderId))
        assertEquals(scriptIdsAfterChain, folderIds(folderId))

        val restoredScript = scriptRepository.findByIdOrNull(script.id!!)
        assertNotNull(restoredScript)
        // Redo of the update re-applies the new content, not the snapshot's.
        assertEquals("echo v2", restoredScript!!.command)

        val tagIds = scriptRepository.fetchAssignedTags(listOf(script.id!!))
            .first { it.id == script.id }
            .assignedTags
            .map { it.tagId }
        assertEquals(listOf(tag.id!!), tagIds)

        assertTrue(pinnedShellScriptRepository.findAllByShellScriptIdIn(listOf(script.id!!)).isNotEmpty())
        assertEquals(script.id, pin.script?.id)
    }
}
