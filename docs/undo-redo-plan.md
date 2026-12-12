# Implementation Plan — Session Undo / Redo (`recordHistory` Pattern)

Repository: `/Users/chingcheonglee/Repos/rust/2025-10-27-shell-script-manager-tauri`
Reference implementation: `/Users/chingcheonglee/Repos/Javascript/2026-08-23-tauri-pdf-focus-viewer`

---

## 0. Goal

Add process-wide **Undo (`Cmd/Ctrl+Z`)** and **Redo (`Cmd/Ctrl+Shift+Z`, `Cmd/Ctrl+Y`)** across all domain mutations (scripts, markdown notes, folders, subfolders, workspaces, tags, tag folders, pinned items) using the **`recordHistory` opposite-command pattern** established in `2026-08-23-tauri-pdf-focus-viewer`.

Key properties:
1. **In-memory session stack** in the Spring Boot backend (`HISTORY_LIMIT = 100`), shared across the main window and markdown subwindows; clears on app exit (nothing persisted to DB).
2. **Transaction-safe**: steps are queued via `eventQueue.addTransactional(...)` (`POST_COMMIT`) and only pushed to the undo stack after the database transaction commits. Rolled-back commands or policy refusals (e.g. `TagPolicy` rejecting deletion of an assigned tag) leave the stack untouched.
3. **ID-preserving replay**: undoing a `Create*` deletes the row and redoing it re-inserts the row under the **same primary key** (and vice versa for `Delete*`), so every other command on the stack (updates, moves, tag assignments, pins, `[script:<id>]` references) stays valid.
4. **Editor isolation**: `Cmd+Z` / `Cmd+Shift+Z` / `Cmd+Y` inside `<input>`, `<textarea>`, `[contenteditable="true"]`, or `.monaco-editor` stay native to the editor/input and never trigger library undo/redo.

---

## 1. How `recordHistory` Works in the Reference Project

Reference files studied in `/Users/chingcheonglee/Repos/Javascript/2026-08-23-tauri-pdf-focus-viewer`:
- `backend/src/bounded-contexts/history-management/service/SessionHistory.ts`
- `backend/src/bounded-contexts/history-management/service/recordHistory.ts`
- `backend/src/bounded-contexts/history-management/command/ApplyHistoryCommand.ts`
- `backend/src/bounded-contexts/history-management/commandhandler/ApplyHistoryCommandHandler.ts`
- `backend/src/bounded-contexts/history-management/event/HistoryUndoRedoReadyEvent.ts`
- `backend/src/bounded-contexts/history-management/event/HistoryAppliedEvent.ts`
- `backend/src/bounded-contexts/history-management/policy/HistoryPolicy.ts`
- `backend/src/routers/historyRouter.ts`
- `backend/src/bounded-contexts/pdf-tag-management/command/historyReplayCommands.ts`
- `backend/src/bounded-contexts/pdf-tag-management/commandhandler/{Create,Delete,Rename}PdfTag*.ts`
- `src/historyShortcut.ts`, `src/useHistoryShortcuts.ts`, `src/store/api/historyApi.ts`, `src/appMenu.ts`

### Core Flow

```text
Normal user write:
  Controller -> CommandBus.send(WriteCommand)
    -> Handler writes DB, captures before/after state
    -> Handler skips if no-op; else calls recordHistory(eventQueue, history, HistoryStep(label, undo, redo))
       -> if history.isApplying() -> return (no-op)
       -> else eventQueue.addTransactional(HistoryUndoRedoReadyEvent(...))
    -> Transaction COMMITS
    -> SpringDomainEventDispatcher fires afterCommit()
    -> HistoryPolicy.onHistoryUndoRedoReady -> history.push(step) (clears redoStack, caps undoStack at 100)

Undo / Redo:
  POST /history/undo (or /history/redo)
    -> history.runExclusive { commandBus.send(ApplyHistoryCommand(direction)) }
    -> ApplyHistoryCommandHandler:
       1. step = history.peek(direction) ?: throw HistoryEmptyException (HTTP 409)
       2. status = history.statusAfter(direction)
       3. history.beginApply()
       4. try:
            commandBus.send(if (UNDO) step.undo else step.redo)   // runs inside SAME outer TX!
            eventQueue.addTransactional(HistoryAppliedEvent(direction))
          finally:
            history.endApply()
       5. return status
    -> Outer transaction COMMITS
    -> HistoryPolicy.onHistoryApplied -> history.commitApply(direction) (pops from one stack, pushes to other)
```

### Why This Maps Cleanly to `com.machingclee:domain-util:0.2.11`

Verified directly in `domain-util-0.2.11-sources.jar`:
- `EventQueue.addTransactional(event)` marks events with `DispatchTiming.POST_COMMIT`.
- `SpringDomainEventDispatcher` registers a `TransactionSynchronization.afterCommit()` callback whenever a transaction is active. If the transaction rolls back (exception in handler or synchronous `@EventListener` policy like `TagPolicy`), `afterCommit()` never runs.
- `AbstractCommandBus.send(command)` checks `isNestedCommand && TransactionSynchronizationManager.isSynchronizationActive()` (nested calls inherit `MDC` `REQUEST_ID` and join the active transaction). Therefore, calling `commandBus.send(step.undo)` inside `ApplyHistoryCommandHandler` executes atomically inside the same transaction as `ApplyHistoryCommand`.

---

## 2. Skills the Implementing Agent MUST Read First

| Skill | Path | Why |
|---|---|---|
| Command native metadata | `.claude/skills/spring--command-native-metadata/SKILL.md` | **Mandatory.** Every new `Command`, `CommandHandler`, `Event`, and DTO must be registered in `NativeHintsRegistrar.kt` and `reachability-metadata.json` or GraalVM native image serializes them as `{}`. |
| domain-util | `~/.claude/skills/spring--ddd-machingclee-domain-util/SKILL.md` | Command / Handler / Event / Policy conventions used by `backend-spring/`. |
| GraalVM native | `~/.claude/skills/spring--graalvm-native/SKILL.md` | Native-image constraints (no lazy to-one proxies, Jackson reflection). |

---

## 3. Architecture Decisions & Critical Constraints

### 3.1 New Bounded Context Package

Create `com.scriptmanager.boundedcontext.history` (parallel to `scriptmanager`), keeping the history stack and replay trigger decoupled from domain handlers:

```text
backend-spring/src/main/kotlin/com/scriptmanager/
├── boundedcontext/
│   ├── history/
│   │   ├── command/ApplyHistoryCommand.kt
│   │   ├── commandhandler/ApplyHistoryCommandHandler.kt
│   │   ├── event/HistoryUndoRedoReadyEvent.kt
│   │   ├── event/HistoryAppliedEvent.kt
│   │   ├── policy/HistoryPolicy.kt
│   │   └── service/
│   │       ├── SessionHistory.kt
│   │       └── recordHistory.kt
│   └── scriptmanager/
│       ├── command/historyreplay/        # Internal Restore* commands (not user actions)
│       ├── commandhandler/historyreplay/ # Handlers using native SQL for explicit ID restore
│       └── snapshot/                     # Plain Kotlin data-class snapshots for restore
└── controller/HistoryController.kt       # POST /history/undo, POST /history/redo, GET /history/status
```

### 3.2 `domain-util` Audit Log Serialization Pitfall (`@JsonIgnore`)

`domain-util`'s `DomainEventLogger` serializes every emitted event into the `event` audit table using Jackson 2.
`HistoryUndoRedoReadyEvent` carries `undo: Command<*>` and `redo: Command<*>`.

- **MUST annotate `undo` and `redo` with `@JsonIgnore`** on `HistoryUndoRedoReadyEvent` (using `com.fasterxml.jackson.annotation.JsonIgnore`), and include lightweight string fields (`label: String`, `undoCommand: String`, `redoCommand: String`) for clean audit logs.
- **Why**: Serializing polymorphic `Command<*>` fields containing deep subtree snapshots into `event.payload` bloats the audit table and breaks in GraalVM native image if any nested snapshot type lacks reflection metadata.

### 3.3 Explicit-ID Restore in H2 & PostgreSQL (`JdbcTemplate` Native SQL)

All entities use `@Id @GeneratedValue(strategy = GenerationType.IDENTITY)` and SQL tables use `INT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY` (`V1__init.sql`, `V4__add_tag.sql`, `V5__add_tag_folder.sql`, `V9__add_pinned_item.sql`).

- **Do NOT use JPA `repository.save()` to restore a deleted row with its original `id`.** Hibernate with `IDENTITY` generation either throws `PersistentObjectException` (`persist`) or issues a new sequence ID (`merge` on missing row).
- **Use `JdbcTemplate` (or `EntityManager.createNativeQuery`) inside the active Spring transaction** for `Restore*` handlers to `INSERT INTO <table> (id, ...) VALUES (?, ...)` with the exact snapshotted primary key, followed by `entityManager.flush()` / `entityManager.clear()` so Hibernate's first-level cache never holds stale entities.
- **Verify `backend-spring/src/test/resources/schema.sql`**: ensure Testcontainers PostgreSQL tables also allow explicit ID inserts (`GENERATED BY DEFAULT AS IDENTITY` or `SERIAL`). Because every restored ID was previously allocated by that database's identity sequence, the sequence's next value is already greater than the restored ID; however, add a small safety helper in `RestoreSqlSupport` that ensures the sequence is at least `MAX(id) + 1` if needed.
- **Replay handlers MUST NOT emit domain events and MUST NOT call `recordHistory`.** They are internal replay plumbing, never user actions.

### 3.4 HTTP 409 Conflict for Empty Stack

Add a dedicated exception:
```kotlin
class HistoryEmptyException(message: String) : RuntimeException(message)
```
Update `GlobalExceptionHandler.kt` to map `HistoryEmptyException` to `HttpStatus.CONFLICT` (`409`).
- On the frontend, `httpBaseQuery.ts` currently pops a destructive toast for *every* non-2xx response with `errorMessage`. Add an optional `silentStatuses?: number[]` field to `HttpQueryArgs` (and pass `silentStatuses: [409]` in `historyApi.ts`) so pressing `Cmd+Z` on an empty stack is a quiet no-op with no error toast.

### 3.5 Thread Safety (Virtual Threads)

`application.yml` enables `spring.threads.virtual.enabled: true`.
- `SessionHistory` must guard stack mutations and serialize undo/redo execution using a `ReentrantLock` (`runExclusive { ... }`), NOT `synchronized` (to avoid virtual-thread carrier pinning during DB I/O).
- Track `applying` with an `AtomicInteger` (or `ThreadLocal<Int>` + guarded inside the exclusive lock) so `isApplying()` is safe even if concurrent read/write requests arrive. Note: also guard normal write commits vs `runExclusive` or synchronize `push`/`commitApply`/`peek`/`statusAfter` with an internal `ReentrantLock`.

---

## 4. Backend Design (`backend-spring/`)

### 4.1 Core History Context (`boundedcontext/history/`)

1. **`SessionHistory.kt`** (`@Service`):
   - `const val HISTORY_LIMIT = 100`
   - `enum class HistoryDirection { UNDO, REDO }`
   - `data class HistoryStep(val label: String, val undo: Command<*>, val redo: Command<*>)`
   - `data class HistoryStatus(val label: String, val canUndo: Boolean, val canRedo: Boolean)`
   - Private `undoStack = ArrayDeque<HistoryStep>()`, `redoStack = ArrayDeque<HistoryStep>()`, `applyLock = ReentrantLock()`, `stackLock = ReentrantLock()`, `applying = AtomicInteger(0)`.
   - Methods:
     - `isApplying(): Boolean`
     - `beginApply()` / `endApply()`
     - `peek(direction): HistoryStep?`
     - `currentStatus(): HistoryStatus` (for optional `GET /history/status`)
     - `statusAfter(direction): HistoryStatus`
     - `push(step: HistoryStep)` — clears `redoStack`, appends to `undoStack`, drops oldest while `size > HISTORY_LIMIT`.
     - `commitApply(direction: HistoryDirection)` — moves top step between stacks.
     - `fun <T> runExclusive(block: () -> T): T` — acquires `applyLock` so two rapid `Cmd+Z` presses or two windows never interleave.
     - `clear()` — test aid (call in `BaseTest` `@BeforeEach` alongside event truncation!).

2. **`recordHistory.kt`**:
   ```kotlin
   fun recordHistory(
       eventQueue: EventQueue,
       history: SessionHistory,
       step: HistoryStep
   ) {
       if (history.isApplying()) return
       eventQueue.addTransactional(
           HistoryUndoRedoReadyEvent(
               label = step.label,
               undoCommand = step.undo::class.simpleName ?: "Unknown",
               redoCommand = step.redo::class.simpleName ?: "Unknown",
               undo = step.undo,
               redo = step.redo
           )
       )
   }
   ```

3. **`ApplyHistoryCommand.kt` & `ApplyHistoryCommandHandler.kt`**:
   - `data class ApplyHistoryCommand(val direction: HistoryDirection) : Command<HistoryStatus>`
   - Handler peeks `step` (throws `HistoryEmptyException("Nothing to undo" / "Nothing to redo")` if null), computes `status = history.statusAfter(command.direction)`, runs `commandBus.send(targetCommand)` inside `beginApply()` / `try-finally endApply()`, adds `HistoryAppliedEvent(command.direction)` via `eventQueue.addTransactional(...)`, returns `status`.

4. **`HistoryPolicy.kt`** (`@Component`, implements `Policy`):
   - `@EventListener @Invariant("A committed domain command records its opposite on the session stack")`
     `fun onHistoryUndoRedoReady(event: HistoryUndoRedoReadyEvent)`: if `!history.isApplying()`, calls `history.push(...)`.
   - `@EventListener @Invariant("An applied undo or redo moves the step to the opposite stack")`
     `fun onHistoryApplied(event: HistoryAppliedEvent)`: calls `history.commitApply(event.direction)`.

5. **`HistoryController.kt`** (`@RestController`, `@RequestMapping("/history")`):
   - `POST /history/undo` → `ApiResponse(history.runExclusive { commandBus.send(ApplyHistoryCommand(HistoryDirection.UNDO)) })`
   - `POST /history/redo` → `ApiResponse(history.runExclusive { commandBus.send(ApplyHistoryCommand(HistoryDirection.REDO)) })`
   - `GET /history/status` → `ApiResponse(history.currentStatus())` (useful for tests & optional menu/tooltip state)

---

### 4.2 Complete Command-by-Command Mapping (All 37 Existing Commands)

Every existing command handler in `boundedcontext/scriptmanager/commandhandler/` is accounted for below.

#### A. Excluded Commands (Do NOT call `recordHistory`)

| Command | Reason |
|---|---|
| `UpdateAppStateCommand` | Persists UI layout (last opened folder, column widths); not an undoable user document edit. |
| `CreateScriptHistoryCommand` | Execution log triggered by `RecordExecutedCommandIntoHistoryPolicy`; executing a shell script cannot be undone. |
| `ApplyHistoryCommand` & all `Restore*Command` | Internal undo/redo replay plumbing. |

#### B. Symmetric Commands (Undo = Same Command with Previous Values / Swapped Indices)

Skip calling `recordHistory` when the command is a **no-op** (e.g. `fromIndex == toIndex`, or all fields equal the previous values).

| Command | Label | Undo Command | Redo Command | Notes |
|---|---|---|---|---|
| `UpdateFolderCommand` | `"Update folder"` | `UpdateFolderCommand(id, oldName, oldOrdering)` | `command` | Skip if `name` and `ordering` unchanged. |
| `UpdateScriptCommand` | `"Update script"` | `UpdateScriptCommand(id, oldName, oldCommand, oldShowShell, oldLocked)` | `command` | Capture before mutating entity. Skip if unchanged. |
| `UpdateMarkdownCommand` | `"Update markdown"` | `UpdateMarkdownCommand(id, oldName, oldContent)` | `command` | Skip if `name` and `command` unchanged. |
| `UpdateWorkspaceCommand` | `"Update workspace"` | `UpdateWorkspaceCommand(id, oldName, oldOrdering)` | `command` | Skip if unchanged. |
| `UpdateWorkspaceStatusCommand` | `"Update workspace status"` | `UpdateWorkspaceStatusCommand(workspaceid, oldStatus)` | `command` | Capture current status before replacing; skip if equal. |
| `UpdateTagCommand` | `"Update tag"` | `UpdateTagCommand(id, oldName, oldTagFolderId)` | `command` | Skip if unchanged. |
| `UpdateTagFolderCommand` | `"Update tag folder"` | `UpdateTagFolderCommand(id, oldName)` | `command` | Skip if trimmed `name` unchanged. |
| `ReorderScriptsCommand` | `"Reorder scripts"` | `ReorderScriptsCommand(folderId, toIndex, fromIndex)` | `command` | Skip if `fromIndex == toIndex`. |
| `ReorderFoldersCommand` | `"Reorder folders"` | `ReorderFoldersCommand(parentFolderId, parentWorkspaceId, toIndex, fromIndex)` | `command` | Skip if `fromIndex == toIndex`. |
| `ReorderWorkspaceFoldersCommand` | `"Reorder workspace folders"` | `ReorderWorkspaceFoldersCommand(workspaceId, toIndex, fromIndex)` | `command` | Skip if `fromIndex == toIndex`. |
| `ReorderWorkspacesCommand` | `"Reorder workspaces"` | `ReorderWorkspacesCommand(toIndex, fromIndex)` | `command` | Skip if `fromIndex == toIndex`. |
| `ReorderTagFoldersCommand` | `"Reorder tag folders"` | `ReorderTagFoldersCommand(toIndex, fromIndex)` | `command` | Skip if `fromIndex == toIndex`. |
| `ReorderPinnedItemsCommand` | `"Reorder pinned items"` | `ReorderPinnedItemsCommand(toIndex, fromIndex)` | `command` | Skip if `fromIndex == toIndex`. |
| `AssignTagToScriptCommand` | `"Assign tag"` | `UnassignTagFromScriptCommand(scriptId, tagIds)` | `command` | Uses `tagIds.distinct()`. |
| `UnassignTagFromScriptCommand` | `"Unassign tag"` | `AssignTagToScriptCommand(scriptId, tagIds)` | `command` | Uses `tagIds.distinct()`. |

#### C. Move Commands (Preserve Exact Ordering in Both Source & Target)

Because `MoveScriptToFolderHandler`, `MoveFolderToWorkspaceHandler`, and `RemoveFolderFromWorkspaceHandler` prepend the moved item to index `0` and renumber both source and target, simply calling the reverse move would put the item at index `0` instead of its original position.

| Command | Label | Undo Command | Redo Command |
|---|---|---|---|
| `MoveScriptToFolderCommand` | `"Move script"` | `RestoreScriptLocationCommand(scriptId, oldFolderId, oldSourceScriptIds, oldTargetScriptIds)` | `command` |
| `MoveFolderToWorkspaceCommand` | `"Move folder to workspace"` | `RestoreFolderWorkspaceCommand(folderId, oldWorkspaceId, oldSourceFolderIds, oldTargetFolderIds)` | `command` |
| `RemoveFolderFromWorkspaceCommand` | `"Remove folder from workspace"` | `RestoreFolderWorkspaceCommand(folderId, oldWorkspaceId, oldWorkspaceFolderIds, oldRootFolderIds)` | `command` |

*(Skip `recordHistory` in `MoveScriptToFolderHandler` if `originalFolder?.id == targetFolder.id`, and in `MoveFolderToWorkspaceHandler` if `originalParentWorkspace?.id == newWorkspace.id`.)*

#### D. Create / Duplicate / Pin Commands (Undo = Delete, Redo = ID-Preserving Restore)

| Command | Label | Undo Command | Redo Command |
|---|---|---|---|
| `CreateScriptCommand` | `"Create script"` | `DeleteScriptCommand(saved.id!!, command.folderId)` | `RestoreScriptCommand(snapshotAfterCreate)` |
| `CreateMarkdownCommand` | `"Create markdown"` | `DeleteScriptCommand(saved.id!!, actualFolderId)` | `RestoreScriptCommand(snapshotAfterCreate)` |
| `DuplicateScriptCommand` | `"Duplicate script"` | `DeleteScriptCommand(copy.id!!, folderId)` | `RestoreScriptCommand(snapshotAfterCreate)` |
| `CreateFolderCommand` | `"Create folder"` | `DeleteFolderCommand(saved.id!!)` | `RestoreFolderTreeCommand(snapshotAfterCreate)` |
| `AddSubfolderCommand` | `"Add subfolder"` | `DeleteFolderCommand(saved.id!!)` | `RestoreFolderTreeCommand(snapshotAfterCreate)` |
| `CreateFolderInWorkspaceCommand` | `"Create folder"` | `DeleteFolderCommand(saved.id!!)` | `RestoreFolderTreeCommand(snapshotAfterCreate)` |
| `CreateWorkspaceCommand` | `"Create workspace"` | `DeleteWorkspaceCommand(saved.id!!)` | `RestoreWorkspaceCommand(snapshotAfterCreate)` |
| `CreateTagCommand` | `"Create tag"` | `DeleteTagCommand(saved.id!!)` | `RestoreTagCommand(snapshotAfterCreate)` |
| `CreateTagFolderCommand` | `"Create tag folder"` | `DeleteTagFolderCommand(saved.id!!)` | `RestoreTagFolderCommand(snapshotAfterCreate, orderAfterCreate, emptyList())` |
| `PinFolderCommand` | `"Pin folder"` | `UnpinItemCommand(pinnedItemId)` | `RestorePinnedItemCommand(snapshotAfterPin, orderAfterPin)` |
| `PinShellScriptCommand` | `"Pin script"` | `UnpinItemCommand(pinnedItemId)` | `RestorePinnedItemCommand(snapshotAfterPin, orderAfterPin)` |

*(In `PinFolderHandler` and `PinShellScriptHandler`: if the item was **already pinned**, return early as today and do **not** call `recordHistory`.)*

#### E. Delete / Unpin Commands (Undo = ID-Preserving Restore, Redo = Original Delete)

| Command | Label | Snapshot Captured BEFORE Delete | Undo Command | Redo Command |
|---|---|---|---|---|
| `DeleteScriptCommand` | `"Delete script"` | `ScriptSnapshot` (script row, `parentFolderId`, sibling script IDs in order before delete, list of `assigned_tag` rows `(id, tagId)`, optional `PinnedItemSnapshot` + full pinned item ID order before delete). *Note: `historical_shell_script` has no FK to `shell_script`, so execution history rows survive deletion and automatically re-associate when restored under the same `id`.* | `RestoreScriptCommand(snapshot)` | `command` |
| `DeleteFolderCommand` | `"Delete folder"` | `FolderTreeSnapshot` (root folder + all recursive subfolders, parent link `parentFolderId`/`parentWorkspaceId`, sibling folder IDs in order before delete, all scripts in the subtree with their `ScriptSnapshot` data, and all `PinnedItemSnapshot`s referencing any folder/script in the subtree + full pinned item ID order before delete). | `RestoreFolderTreeCommand(snapshot)` | `command` |
| `DeleteWorkspaceCommand` | `"Delete workspace"` | `WorkspaceSnapshot` (workspace row, `workspace_status` IDs, sibling workspace IDs in order before delete, list of `FolderTreeSnapshot`s for all folders in the workspace, and all affected `PinnedItemSnapshot`s + pinned order before delete). | `RestoreWorkspaceCommand(snapshot)` | `command` |
| `DeleteTagCommand` | `"Delete tag"` | `TagSnapshot(id, name, tagFolderId)`. *(If tag is assigned, `TagPolicy` throws inside the TX, rolling back and preventing `HistoryUndoRedoReadyEvent` from firing!)* | `RestoreTagCommand(snapshot)` | `command` |
| `DeleteTagFolderCommand` | `"Delete tag folder"` | `TagFolderSnapshot(id, name, ordering)`, full `tag_folder` ID order before delete, AND `memberTagIds: List<Int>` (all tags where `tag_folder_id == tagFolderId`, because `V5__add_tag_folder.sql` sets `tag_folder_id = NULL` on delete!). | `RestoreTagFolderCommand(snapshot, prevOrder, memberTagIds)` | `command` |
| `UnpinItemCommand` | `"Unpin item"` | `PinnedItemSnapshot(id, itemType, ordering, targetId, createdAt, createdAtHk)` + full `pinned_item` ID order before delete. | `RestorePinnedItemCommand(snapshot, prevOrder)` | `command` |

### 4.3 Snapshot & Replay Commands Summary

Only **8 internal replay commands** are needed to cover all 35 undoable commands cleanly:
1. `RestoreScriptCommand(snapshot: ScriptSnapshot)`
2. `RestoreFolderTreeCommand(snapshot: FolderTreeSnapshot)`
3. `RestoreWorkspaceCommand(snapshot: WorkspaceSnapshot)`
4. `RestoreTagCommand(snapshot: TagSnapshot)`
5. `RestoreTagFolderCommand(snapshot: TagFolderSnapshot, orderedFolderIds: List<Int>, memberTagIds: List<Int>)`
6. `RestorePinnedItemCommand(snapshot: PinnedItemSnapshot, orderedPinnedItemIds: List<Int>)`
7. `RestoreScriptLocationCommand(scriptId: Int, targetFolderId: Int, sourceFolderId: Int, sourceOrderedScriptIds: List<Int>, targetOrderedScriptIds: List<Int>)`
8. `RestoreFolderWorkspaceCommand(folderId: Int, targetWorkspaceId: Int?, sourceWorkspaceId: Int?, sourceOrderedFolderIds: List<Int>, targetOrderedFolderIds: List<Int>)`

> [!IMPORTANT]
> **Watch `PinnedItemCleanupPolicy` on `DeleteFolder` / `DeleteScript` / `DeleteWorkspace`:**
> When a folder/script/workspace is deleted, the DB cascade deletes `pinned_folder`/`pinned_shell_script`, and `PinnedItemCleanupPolicy` synchronously deletes the orphaned `pinned_item` row and re-indexes remaining pins.
> Therefore, the `Delete*` handler **must snapshot any pins targeting the deleted folder/subtree/script AND the full `pinned_item` ordering list BEFORE deleting**. `Restore*` then re-inserts the `pinned_item` + `pinned_folder`/`pinned_shell_script` rows with their original IDs and restores the saved `pinned_item` ordering.

### 4.4 GraalVM Native Image Metadata

Follow `.claude/skills/spring--command-native-metadata/SKILL.md`:
- Register `ApplyHistoryCommand`, all 8 `Restore*Command`s, `HistoryUndoRedoReadyEvent`, `HistoryAppliedEvent`, `HistoryStatus`, and `HistoryDirection` in `NativeHintsRegistrar.kt` AND `backend-spring/src/main/resources/META-INF/native-image/reachability-metadata.json`.
- Because `HistoryUndoRedoReadyEvent` marks `undo`/`redo` with `@JsonIgnore`, snapshot data classes do not need to be serialized by `DomainEventLogger` (though registering the replay commands themselves is still required because `AbstractCommandBus` audits every command sent via `commandBus.send(...)`).

---

## 5. Tauri Native Menu (`src-tauri/src/lib.rs`)

Currently on macOS (`setup_macos_menu`, ~L1724–L1803):
- `PredefinedMenuItem::undo(app, None)` claims `Cmd+Z` at the AppKit menu layer **before** `window`'s `keydown` listener ever sees it.
- `MenuItemBuilder::with_id("redo", "Redo").accelerator("Cmd+Y")` claims `Cmd+Y` and executes `document.execCommand('redo')` on `main`.

**Required change (mirroring `2026-08-23-tauri-pdf-focus-viewer/src/appMenu.ts`):**
1. Replace `PredefinedMenuItem::undo` and the `Cmd+Y` `redo_item` with **custom `MenuItem`s without accelerators** (`id = "undo"`, `text = "Undo"`; `id = "redo"`, `text = "Redo"`).
   - **Why no accelerator**: AppKit intercepts menu accelerators before WKWebView's JS `keydown` handler. Removing the accelerators lets `Cmd+Z`, `Cmd+Shift+Z`, and `Cmd+Y` flow naturally into the webview:
     - When focused in `<input>`, `<textarea>`, `[contenteditable="true"]`, or `.monaco-editor`, the browser / Monaco handles text undo/redo natively.
     - When focused anywhere else, `useHistoryShortcuts` intercepts the keystroke and triggers library undo/redo.
2. In `setup_menu_handlers(app)`:
   - When menu item `"undo"` or `"redo"` is clicked from the macOS menu bar, find the currently focused webview window (falling back to `"main"`) and emit `"history-undo"` or `"history-redo"` to it.
3. Windows already has no native menu bar (`#[cfg(target_os = "macos")]`), so `Ctrl+Z` / `Ctrl+Shift+Z` / `Ctrl+Y` already reach the webview directly.

---

## 6. Frontend Design (`src/`)

### 6.1 Export `ALL_TAG_TYPES` (`src/store/api/baseApi.ts`)

Extract the `tagTypes` array to a named export `export const ALL_TAG_TYPES = [...] as const;` and pass it to `createApi({ tagTypes: ALL_TAG_TYPES, ... })`.

### 6.2 Quiet 409 Support (`src/store/api/baseQuery/httpBaseQuery.ts`)

Add `silentStatuses?: number[]` to `HttpQueryArgs`. Before calling `toast({ variant: "destructive", ... })`, skip the toast if `silentStatuses?.includes(response.status)`.

### 6.3 History RTK Query API (`src/store/api/historyApi.ts`)

```ts
export interface HistoryStatus {
    label: string;
    canUndo: boolean;
    canRedo: boolean;
}
```
- `undo` mutation: `POST /history/undo`, `silentStatuses: [409]`, `invalidatesTags: ALL_TAG_TYPES.map((type) => ({ type }))`, unwrap `response.data`.
- `redo` mutation: `POST /history/redo`, `silentStatuses: [409]`, `invalidatesTags: ALL_TAG_TYPES.map((type) => ({ type }))`, unwrap `response.data`.
- In `onQueryStarted`, after a successful `undo` or `redo`:
  1. Emit Tauri event `emit("history-applied", { direction, label: data.label })` so all other windows (main + open markdown subwindows) refresh their caches.
  2. Show a brief non-destructive toast (`Undid: ${data.label}` / `Redid: ${data.label}`) so the user gets immediate feedback on what changed.

### 6.4 Shortcut Matching & Hook (`src/lib/historyShortcut.ts`, `src/hooks/useHistoryShortcuts.ts`)

Port directly from `2026-08-23-tauri-pdf-focus-viewer/src/{historyShortcut.ts,useHistoryShortcuts.ts}`:
- `historyShortcut(event)`: matches `metaKey || ctrlKey` (without `altKey`) on `event.code`:
  - `KeyZ` without `shiftKey` → `"undo"`
  - `KeyZ` with `shiftKey` → `"redo"`
  - `KeyY` without `shiftKey` → `"redo"`
- `isEditableShortcutTarget(target)`: returns `true` if `target instanceof Element` and `target.closest("input, textarea, select, [contenteditable='true'], .monaco-editor")` exists and is visible (`getClientRects().length > 0`).
- `useHistoryShortcuts()`:
  - Uses a module-level `locked` boolean so rapid key repeats or menu+key races never double-fire.
  - Registers a `capture: true` `window.addEventListener("keydown", ...)` listener.
  - Listens for Tauri `"history-undo"` and `"history-redo"` menu events (if `isEditableShortcutTarget(document.activeElement)` is true when clicked from the Edit menu, fall back to `document.execCommand(direction)` so Edit -> Undo still works while typing in an input!).
  - Listens for Tauri `"history-applied"` from *other* windows and dispatches `baseApi.util.invalidateTags(ALL_TAG_TYPES.map((type) => ({ type })))` so subwindows and the main window stay in sync.

### 6.5 Mount & UI Polish

- Call `useHistoryShortcuts()` in:
  - `src/App.tsx` (main window)
  - `src/subwindows/markdown-window-entry.tsx` (markdown subwindows, so `Cmd+Z` outside Monaco or after closing edit mode also works and cross-window sync stays active).
- **Selected-folder resilience**: verify what happens in `src/App.tsx` / `ScriptsColumn` when `selectedRootFolderId` points to a folder that was just deleted by an undo (e.g. undoing `CreateFolder`). If `getFolderContent` returns 404/error or the folder disappears from `allFolders`, clear or fall back `selectedRootFolderId` cleanly instead of leaving a broken panel or showing an error toast.
- **Shortcuts help dialog**: update `src/components/KeyboardShortcutsDialog.tsx` to document global `⌘ Z` (Undo) and `⌘ ⇧ Z` / `⌘ Y` (Redo) alongside the editor shortcuts.

---

## 7. Verification & Test Plan

### 7.1 Backend Integration Tests (`backend-spring/`)

Add `backend-spring/src/test/kotlin/com/scriptmanager/integration/domain/history/HistoryUndoRedoTest.kt` extending `BaseTest` (and call `sessionHistory.clear()` in `BaseTest.@BeforeEach`):
1. **Stack mechanics**:
   - Empty stack throws `HistoryEmptyException` (HTTP 409 via MockMvc).
   - Pushing a new write after an undo clears the redo stack.
   - `HISTORY_LIMIT` (100) evicts oldest step.
   - Rolled-back command / policy refusal (`DeleteTagCommand` on an assigned tag) does **not** push onto the undo stack.
   - No-op updates/reorders/re-pins do **not** push onto the undo stack.
2. **Round-trip (`do -> undo -> redo`) with exact ID & ordering assertions** for every group:
   - Scripts: create, update, duplicate, move across folders (exact ordering restored in both source and target), reorder, delete (with tags + pin + execution history surviving).
   - Markdown: create, update, delete.
   - Folders: create root, add subfolder, create in workspace, rename/update, reorder, move to workspace, remove from workspace, delete nested subtree (verifying every descendant folder ID, script ID, tag assignment, and pin is restored verbatim).
   - Workspaces: create, update, update status, reorder, reorder workspace folders, delete workspace with folders/scripts/pins.
   - Tags & Tag Folders: create/update/delete tag, assign/unassign tags on script, create/update/reorder/delete tag folder (verifying `tag.tag_folder_id` is restored for all former member tags!).
   - Pinned Items: pin folder, pin script, duplicate pin (no-op), reorder pins, unpin item.
3. **Chained multi-step sequence**:
   - `CreateFolder -> CreateScript -> AssignTag -> UpdateScript -> PinScript -> DeleteFolder` → undo all 6 steps back to empty → redo all 6 steps → assert identical IDs, names, contents, tags, and pins at the end.
4. **Excluded commands**:
   - `UpdateAppStateCommand` and `CreateScriptHistoryCommand` do not add history steps.

Run:
```bash
cd backend-spring && ./gradlew test
```

### 7.2 Frontend & Tauri Verification

1. Unit test `historyShortcut` and `isEditableShortcutTarget` (matching `2026-08-23-tauri-pdf-focus-viewer`).
2. `npm run build` (TypeScript + Vite build passes with zero errors).
3. `cd src-tauri && cargo check` (Rust menu changes compile cleanly).
4. Manual smoke test in `tauri dev`:
   - Create/rename/reorder/delete a script, folder, tag, and pin; press `Cmd+Z` / `Cmd+Shift+Z` / `Cmd+Y` and verify UI updates immediately and toast shows the step label.
   - Focus search input, rename dialog, and Monaco markdown editor; press `Cmd+Z` and verify it undoes text only and does **not** call `/history/undo`.
   - Press `Cmd+Z` when stack is empty and verify no error toast appears.
   - Open a markdown subwindow, trigger undo in main window, verify subwindow reflects the change.

---

## 8. Suggested Delegation Task Split

1. **Task 1 — Backend History Core & Controller**: `boundedcontext/history/*`, `HistoryEmptyException`, `GlobalExceptionHandler` 409 mapping, `HistoryController`, `BaseTest` `sessionHistory.clear()`.
2. **Task 2 — Snapshot Types & 8 `Restore*` Replay Handlers**: `snapshot/*`, `command/historyreplay/*`, `commandhandler/historyreplay/*` using `JdbcTemplate` explicit-ID inserts.
3. **Task 3 — Wire `recordHistory` into All 35 Domain Command Handlers**: add `SessionHistory` injection + no-op guards + snapshot capture + `recordHistory(...)`.
4. **Task 4 — GraalVM Native Metadata & Backend Integration Tests**: update `NativeHintsRegistrar.kt` + `reachability-metadata.json`, write `HistoryUndoRedoTest.kt`, pass `./gradlew test`.
5. **Task 5 — Tauri Menu & Frontend Hooks**: update `src-tauri/src/lib.rs`, `baseApi.ts`, `httpBaseQuery.ts`, `historyApi.ts`, `historyShortcut.ts`, `useHistoryShortcuts.ts`, mount in `App.tsx` + `markdown-window-entry.tsx`, update `KeyboardShortcutsDialog.tsx`.

---

## 9. Open Decisions (Defaults Chosen — Confirm or Override)

- **Undo/Redo Toast**: Plan defaults to showing a brief non-destructive toast (`Undid: <label>` / `Redid: <label>`). Remove if completely silent behavior (like the PDF viewer) is preferred.
- **Toolbar Undo/Redo Buttons**: Plan only wires keyboard shortcuts + macOS Edit menu (matching the PDF viewer). Add header buttons later using `GET /history/status` if desired.
- **Script Execution History (`CreateScriptHistoryCommand`) & UI Layout (`UpdateAppStateCommand`)**: Excluded from undo/redo by default.
