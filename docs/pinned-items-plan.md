# Implementation Plan — Pinned Items (pin button + sortable popover + context-menu "Pin")

Repository: `/Users/chingcheonglee/Repos/rust/2025-10-27-shell-script-manager-tauri`

## 0. Goal

1. A **Pin button** sits immediately to the **left of the search field** (the field whose placeholder is `"/tags for a more refined tag search"`, `src/App.tsx` ~L819–L895).
2. Clicking it opens a **popover dropdown with a fixed height** (scrolls inside) listing all pinned items in stored order.
3. The list is **drag-to-reorder** with dnd-kit, using the **whole row as the drag activator** (no left GripVertical handle).
4. Clicking a row:
   - **Folder** → navigate to that folder.
   - **Shell script** → **execute it directly** (no confirm dialog).
5. Each row has a **delete (unpin)** button.
6. Every **folder** and **shell_script** item gets a context-menu action **"Pin"** (shows **"Unpin"** when already pinned).

## 1. Skills the implementing agent MUST read first

| Skill | Path | Why |
|---|---|---|
| dnd sortable list | `~/.claude/skills/frontend--dnd-sortable-list/SKILL.md` | Sensors, animation suppression, DragOverlay, backend-driven reorder. **Deviation:** whole-row activator instead of handle. |
| domain-util | `~/.claude/skills/spring--ddd-machingclee-domain-util/SKILL.md` | Command / Handler / Event / Policy / Query conventions used by the backend. |
| GraalVM native | `~/.claude/skills/spring--graalvm-native/SKILL.md` | Backend ships as a native image: new commands/events/DTOs must be registered, no lazy to-one associations. |
| RTK optimistic update | `~/.claude/skills/frontend--rtk-optimistic-update/SKILL.md` | Reorder must patch cache immediately (mirror `reorderTagFolders`). |

## 2. Current state (already done — do NOT redo)

- Migration [V9__add_pinned_item.sql](file:///Users/chingcheonglee/Repos/rust/2025-10-27-shell-script-manager-tauri/backend-spring/src/main/resources/db/migration/V9__add_pinned_item.sql) (H2 dialect) creates:
  - `pinned_item(id, item_type VARCHAR NOT NULL, ordering INT NOT NULL DEFAULT 0, created_at, created_at_hk)`
  - `pinned_folder(id, pinned_item_id UNIQUE → pinned_item ON DELETE CASCADE, scripts_folder_id UNIQUE → scripts_folder ON DELETE CASCADE)`
  - `pinned_shell_script(id, pinned_item_id UNIQUE → pinned_item ON DELETE CASCADE, shell_script_id UNIQUE → shell_script ON DELETE CASCADE)`
- DrawDB diagram `backend-spring/schema-design/DrawDB/shell-script-manager.json` already contains the three tables incl. `ordering`.
- **No schema change is needed.** If you decide one is needed, follow `/db--drawdb-schema-design` Workflow C and add a **new** `V10__*.sql` (never edit V9 if it's been applied locally — ask the user).

> [!WARNING]
> DB cascade direction: deleting a `scripts_folder` / `shell_script` deletes the `pinned_folder` / `pinned_shell_script` row, but **leaves the parent `pinned_item` orphaned**. Section 3.6 handles this.

## 3. Backend (Kotlin, Spring Boot, `backend-spring/`)

Base package: `com.scriptmanager`. Use the **tag-folder vertical slice** as the reference template:
`controller/TagFolderController.kt`, `common/entity/TagFolder.kt`, `repository/TagFolderRepository.kt`,
`boundedcontext/scriptmanager/{command/tag,commandhandler,event,query,queryhandler}/*TagFolder*`.

### 3.1 Entities — `common/entity/`

Keep FK columns **scalar** (no JPA associations) to stay native-image-safe and simple.

```kotlin
enum class PinnedItemType { FOLDER, SHELL_SCRIPT }

@Entity @GenerateDTO @DynamicInsert
@Table(name = "pinned_item")
class PinnedItem(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) val id: Int? = null,
    @Enumerated(EnumType.STRING) @Column(name = "item_type", nullable = false) var itemType: PinnedItemType,
    @Column(name = "ordering", nullable = false) var ordering: Int = 0,
    @Column(name = "created_at") @Generated val createdAt: Double? = null,
    @Column(name = "created_at_hk") @Generated val createdAtHk: String? = null,
)

@Entity @DynamicInsert @Table(name = "pinned_folder")
class PinnedFolder(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) val id: Int? = null,
    @Column(name = "pinned_item_id", nullable = false) var pinnedItemId: Int,
    @Column(name = "scripts_folder_id", nullable = false) var scriptsFolderId: Int,
)

@Entity @DynamicInsert @Table(name = "pinned_shell_script")
class PinnedShellScript(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) val id: Int? = null,
    @Column(name = "pinned_item_id", nullable = false) var pinnedItemId: Int,
    @Column(name = "shell_script_id", nullable = false) var shellScriptId: Int,
)
```

### 3.2 Repositories — `repository/`

- `PinnedItemRepository : JpaRepository<PinnedItem, Int>`
  - `@Query("select p from PinnedItem p order by p.ordering asc") fun findAllOrderByOrdering(): List<PinnedItem>`
  - `@Modifying @Query(native)` **`deleteOrphans()`**: `DELETE FROM pinned_item WHERE id NOT IN (SELECT pinned_item_id FROM pinned_folder) AND id NOT IN (SELECT pinned_item_id FROM pinned_shell_script)`
- `PinnedFolderRepository`: `findByScriptsFolderId(id)`, `findAllByPinnedItemIdIn(ids)`, `findByPinnedItemId(id)`
- `PinnedShellScriptRepository`: `findByShellScriptId(id)`, `findAllByPinnedItemIdIn(ids)`, `findByPinnedItemId(id)`

### 3.3 Response DTO — `common/dto/dto.kt`

```kotlin
data class PinnedFolderInfo(
    val id: Int,
    val name: String,
    val rootFolderId: Int,          // top-most ancestor (self if root)
    val folderPath: List<Int>,      // ancestor ids root → self (inclusive)
    val pathLabel: String,          // "Root / Sub / Self" for row subtitle
)
data class PinnedScriptInfo(
    val id: Int,
    val name: String,
    val command: String,
    val showShell: Boolean,
    val isMarkdown: Boolean,
    val parentFolderId: Int?,
    val rootFolderId: Int?,
)
data class PinnedItemResponse(
    val id: Int,
    val itemType: PinnedItemType,
    val ordering: Int,
    val folder: PinnedFolderInfo? = null,
    val script: PinnedScriptInfo? = null,
)

data class PinFolderRequest(val folderId: Int)
data class PinScriptRequest(val scriptId: Int)
data class ReorderPinnedItemsRequest(val fromIndex: Int, val toIndex: Int)
```

Compute `rootFolderId` / `folderPath` by walking `ScriptsFolder.parentFolder` (EAGER) upward.

### 3.4 Commands / Handlers / Events — `boundedcontext/scriptmanager/`

Put commands in a new package `command/pinned/`.

| Command (`Command<R>`) | Handler behaviour | Event |
|---|---|---|
| `PinFolderCommand(folderId)` → `PinnedItemResponse` | 404 if folder missing. **Idempotent**: if `pinned_folder` exists for folder, return it. Else insert `PinnedItem(FOLDER, ordering = count)` (append to end) + `PinnedFolder`. | `FolderPinnedEvent(pinnedItemId, folderId)` |
| `PinShellScriptCommand(scriptId)` → `PinnedItemResponse` | Same, for scripts (`SHELL_SCRIPT`). | `ShellScriptPinnedEvent(pinnedItemId, scriptId)` |
| `UnpinItemCommand(pinnedItemId)` → `Unit` | Delete `PinnedItem` (DB cascades child row), then re-index remaining `ordering = index`. | `PinnedItemUnpinnedEvent(pinnedItemId)` |
| `ReorderPinnedItemsCommand(fromIndex, toIndex)` → `Unit` | Copy `ReorderTagFoldersHandler` exactly (removeAt/add, reindex, saveAll, "Invalid indices"). | `PinnedItemsReorderedEvent(fromIndex, toIndex)` |

Optional convenience for context menu: `UnpinFolderCommand(folderId)` / `UnpinShellScriptCommand(scriptId)` — or the frontend resolves `pinnedItemId` from the cached list (preferred, fewer endpoints).

### 3.5 Query — `query/GetAllPinnedItemsQuery` + `queryhandler/GetAllPinnedItemsQueryHandler`

- Load `findAllOrderByOrdering()`, batch-load child rows by `pinnedItemId in ids`, batch-load folders / scripts by ids, map to `PinnedItemResponse`.
- **Skip** any item whose child/target row is missing (defensive; no writes in a query).

### 3.6 Orphan cleanup — Policy

New `policy/PinnedItemCleanupPolicy : Policy`:

```kotlin
@EventListener fun onFolderDeleted(e: FolderDeletedEvent) = cleanup()
@EventListener fun onScriptDeleted(e: ScriptDeletedEvent) = cleanup()
private fun cleanup() {
    pinnedItemRepository.deleteOrphans()
    pinnedItemRepository.findAllOrderByOrdering().forEachIndexed { i, p -> p.ordering = i }.also { saveAll }
}
```

`DeleteFolderHandler` already emits `FolderDeletedEvent` for every subfolder and `ScriptDeletedEvent` for every nested script, so pinned descendants are covered. Verify the policy runs **after** the delete is flushed (same transaction is fine — call `flush()` before `deleteOrphans()` if needed).

### 3.7 Controller — `controller/PinnedItemController.kt` (`@RequestMapping("/pinned-items")`)

| Method | Path | Body | Returns |
|---|---|---|---|
| GET | `/pinned-items` | – | `ApiResponse<List<PinnedItemResponse>>` |
| POST | `/pinned-items/folders` | `PinFolderRequest` | `ApiResponse<PinnedItemResponse>` |
| POST | `/pinned-items/scripts` | `PinScriptRequest` | `ApiResponse<PinnedItemResponse>` |
| DELETE | `/pinned-items/{id}` | – | `ApiResponse<Unit>` |
| PATCH | `/pinned-items/reorder` | `ReorderPinnedItemsRequest` | `ApiResponse<Unit>` |

Add `@Tag` / `@Operation` like `TagFolderController`.

### 3.8 Native image registration — `common/config/NativeHintsRegistrar.kt`

Register **every** new class in the matching lists: 4 commands, 4 events, `PinnedItemDTO` (generated), `PinnedItemResponse`, `PinnedFolderInfo`, `PinnedScriptInfo`, the 3 request DTOs, `PinnedItemType`. Missing entries only fail in the bundled app, not in `bootRun`.

### 3.9 Backend verification

- `./mvnw -q compile` (or the project's Gradle/Maven equivalent) passes.
- Run the backend, exercise endpoints via Swagger: pin folder, pin script, pin same folder twice (idempotent), reorder, unpin, delete a pinned folder that contains a pinned script → both pinned items disappear and orderings are contiguous `0..n-1`.

## 4. Frontend (React + RTK Query + Tailwind, `src/`)

### 4.1 Types + API — new `src/store/api/pinnedItemApi.ts`

- Add `"PinnedItem"` to `tagTypes` in `src/store/api/baseApi.ts`.
- Types mirror §3.3 (`PinnedItemResponse`, `itemType: "FOLDER" | "SHELL_SCRIPT"`).
- Endpoints via `baseApi.injectEndpoints`:
  - `getAllPinnedItems` (query, `providesTags: ["PinnedItem"]`)
  - `pinFolder`, `pinScript`, `unpinItem` (`invalidatesTags: ["PinnedItem"]`)
  - `reorderPinnedItems` — **optimistic** update copied from `tagApi.reorderTagFolders` (`selectCachedArgsForQuery` + `updateQueryData` splice + `patchResult.undo()` on failure), `invalidatesTags: ["PinnedItem"]`.
- Also invalidate `"PinnedItem"` from existing mutations that change names/deletion: `deleteFolder`, `updateFolder` (rename), `deleteScript`, `updateScript` (rename/command/showShell) in `folderApi.ts` / `scriptApi.ts`.
- Consume hooks via `.endpoints.xxx.useQuery()` / `.useMutation()` — never destructure hook names off the api object.

### 4.2 Popover state — `src/store/slices/appSlice.ts`

Extend `export type TitlePopover = "search-by-tags" | "tags" | "pinned";` so opening Pinned closes Tags/Search-by-tags (single-open behaviour comes for free via `toggleOpenPopover`).

### 4.3 `src/app-component/Pinned/PinnedButton.tsx` (new)

Clone the structure of [TagButton.tsx](file:///Users/chingcheonglee/Repos/rust/2025-10-27-shell-script-manager-tauri/src/app-component/Tag/TagButton.tsx):
- `open = useAppSelector(s => s.app.openPopover === "pinned")`, `useFadePresence(open)`, `useLayoutEffect` placement from the button rect (`top: rect.bottom + 8`, **left-aligned** to the button: `left: rect.left`), outside-mousedown closer (same exemptions for menus/dialogs), `onMouseDown={e => e.stopPropagation()}` on the root (titlebar is a drag region).
- Button: ghost `h-8` icon button with `Pin` from `lucide-react`, `title="Pinned items"`, opacity 1 when open / 0.3 otherwise (match neighbours). Optional count badge.
- Panel: `w-80`, **fixed height `h-80`** (320 px), header "Pinned", body uses the project's overlay scrollbar (`src/components/ui/overlay-scrollbar.tsx`) or `overflow-y-auto`. Empty state: "Right-click a folder or script → Pin".
- Renders `<PinnedItemsSortableList />`.

### 4.4 `src/app-component/Pinned/PinnedItemsSortableList.tsx` (new) — dnd-kit

Follow the skill, with the whole-row deviation:

```ts
const sensors = useSensors(
    useSensor(PointerSensor, { activationConstraint: { distance: 5 } }), // whole-row activator
    useSensor(KeyboardSensor, { coordinateGetter: sortableKeyboardCoordinates }),
);
```

- `DndContext` (`collisionDetection={closestCenter}`, `onDragStart` sets `activeId`, `onDragEnd` computes `fromIndex/toIndex` from the cached list and calls `reorderPinnedItems`; **no client-side `arrayMove`** — the optimistic patch handles it). Clear `activeId` in every branch.
- `SortableContext items={items.map(i => i.id)} strategy={verticalListSortingStrategy}`.
- `DragOverlay` renders the real `PinnedItemRow` inside an `opacity-80 cursor-grabbing` shell.

> [!WARNING]
> The popover is `position: fixed` and may have a transform from `fadePopoverClass`. A transformed ancestor offsets `DragOverlay`. If the overlay is misplaced, render `DragOverlay` via `createPortal(…, document.body)` (documented exception to the "no portal" rule) or drop the transform while `visible`.

### 4.5 `src/app-component/Pinned/SortablePinnedItemRow.tsx` (new)

- `useSortable({ id: item.id, data: { type: "pinned-item", item }, animateLayoutChanges })` with the skill's animation-suppression block and style (`transition: transform ? "none" : transition`, `opacity: isDragging ? 0 : 1`, `touchAction: "none"`).
- **Spread `{...attributes} {...listeners}` and `ref={setNodeRef}` on the whole row**; row classes `cursor-grab active:cursor-grabbing`. No `DragHandle`.
- Row content: icon (`Folder` for FOLDER; `Terminal` for script; `FileText` for markdown), name (truncate), subtitle (`pathLabel` for folders / parent path for scripts), a `Loader2` spinner when `state.folder.scripts.executing[script.id]?.loading`.
- **Delete button** (`X` / `Trash2`) on the right, visible on hover: `onPointerDown={e => e.stopPropagation()}` **and** `onClick={e => { e.stopPropagation(); unpinItem(item.id); }}`.
- **Click handler** on the row (`onClick`) — dnd-kit with `distance: 5` will not emit click after a real drag, but also guard with a `wasDraggingRef` set in `onDragStart` / cleared on next tick to be safe.

### 4.6 Click behaviour

Create `src/app-component/Pinned/usePinnedItemActions.ts`:

**Folder**
1. `dispatch(rootFolderSlice.actions.setSelectedRootFolderId(folder.rootFolderId))` and `updateAppState({ ...appState, lastOpenedFolderId: folder.rootFolderId })` — same as `handleGoToRootFolder` in `ScriptItem.tsx` (~L103) / `goToRootFolder` in `SearchResultItem.tsx`.
2. Return to the Home tab if a markdown tab is active (App.tsx has `returnHome()` — expose it or dispatch the same tab action).
3. **Subfolder reveal** (when `folderPath.length > 1`): subfolder expansion is local `useState(false)` in `SortatbleCollapsableFolder.tsx` (L60). Add to `rootFolderSlice`:
   - `revealFolderPath: number[] | null`, actions `setRevealFolderPath`, `clearRevealFolderPath`.
   - In `SortatbleCollapsableFolder`, `useEffect`: if `revealFolderPath?.includes(folder.id)` → `setIsExpanded(true)`; if `folder.id === last(revealFolderPath)` → `ref.current?.scrollIntoView({ block: "center" })`, brief highlight (e.g. ring for 1.2 s), then `clearRevealFolderPath()`.
4. Close the popover (`setOpenPopover(null)`).

**Shell script** (`!isMarkdown`)
- Call `executeScriptWithSpinner({ dispatch, scriptId, command, showShell, notifyExecuted })` from [runScriptWithSpinner.ts](file:///Users/chingcheonglee/Repos/rust/2025-10-27-shell-script-manager-tauri/src/lib/runScriptWithSpinner.ts) with `notifyExecuted = scriptApi.endpoints.notifyScriptExecuted` mutation. **No confirm dialog.** Keep the popover open so the spinner is visible (or close — see Open questions).

**Markdown item** (`isMarkdown`) — cannot be executed: `emit("open-markdown-reference", { scriptId, scriptName })` (same as `SearchResultItem.handleOpenMarkdown`), then close the popover.

### 4.7 Mount the button — `src/App.tsx`

In the right-side controls container (`<div className="flex-1 right-4 z-10 flex items-center gap-2 px-4 justify-end">`, ~L818), insert `<PinnedButton />` **immediately before** the `<div ref={searchFieldRef} …>` search field.

### 4.8 Context-menu "Pin" / "Unpin"

Create a reusable `src/app-component/Pinned/PinContextMenuItem.tsx`:

```tsx
<PinContextMenuItem kind="folder" targetId={folder.id} />
<PinContextMenuItem kind="script" targetId={script.id} />
```

- Reads `getAllPinnedItems` cache; finds existing pin by `folder.id` / `script.id`.
- Not pinned → `Pin` icon + "Pin" → `pinFolder` / `pinScript`. Pinned → `PinOff` + "Unpin" → `unpinItem(pinned.id)`.
- Same `ContextMenuItem` className as siblings (`cursor-pointer dark:text-neutral-200 dark:focus:bg-neutral-700`). Toast on success via `useToast` (optional).

Insert it into every folder / script context menu:

| File | Item kind | Notes |
|---|---|---|
| `src/app-component/FolderColumn/SortableFolderItem.tsx` (~L196) | folder | Left-column root folders (incl. workspace folders if rendered here — check `SortableWorkspace.tsx`). Hide for the virtual Drafts entry (`DRAFT_WORKSPACE_ID = -2`). |
| `src/app-component/ScriptsColumn/SortatbleCollapsableFolder.tsx` (~L269) | folder | Subfolders in the middle column. |
| `src/app-component/ScriptsColumn/ScriptItem.tsx` (both menus: normal ~L459 and `isSearch` ~L415) | script | Only when `script.id != null`. |
| `src/app-component/ScriptsColumn/MarkdownItem.tsx` (~L211) | script | Markdown is a `shell_script` row. |
| `src/app-component/ScriptsColumn/QuickNavDropdown.tsx` (`ScriptContextActions`) | script | Keep consistent. |
| `src/app-component/History/SearchResultItem.tsx` | script | Optional, for consistency. |

### 4.9 Frontend verification

- `yarn check` (`tsc --noEmit`) passes.
- `yarn start:dev` and manually verify every item in §6.

## 5. Suggested task split for delegation

```mermaid
flowchart LR
    A["Agent 1: Backend §3"] --> C["Agent 3: Integration and QA §6"]
    B["Agent 2: Frontend §4 against the agreed API contract §3.3 and §3.7"] --> C
```

- Agents 1 and 2 can run **in parallel** because the API contract (§3.3 + §3.7) is fixed here.
- Agent 2 may stub `getAllPinnedItems` with static data until Agent 1 lands.
- Agent 3 runs the full checklist on `yarn start:dev`, and then once on the bundled build (`yarn bundle`) to catch native-image registration misses.

## 6. Acceptance checklist

- [ ] Pin button is directly left of the search field, matches neighbour button styling in light and dark mode.
- [ ] Clicking it toggles a fixed-height popover; opening Tags Manager closes it and vice versa; outside click closes it.
- [ ] Right-click folder (root and subfolder) → "Pin" adds it at the end; menu then shows "Unpin".
- [ ] Right-click shell script and markdown → "Pin"/"Unpin" works.
- [ ] Pinning the same target twice does not create duplicates.
- [ ] Drag any part of a row reorders; order persists after app restart; no flicker; overlay follows the cursor exactly.
- [ ] A simple click (no drag) on a folder row selects its root folder, expands the ancestor chain, scrolls to and highlights the subfolder.
- [ ] A simple click on a script row executes immediately (spinner shows, run recorded in history); markdown opens instead.
- [ ] Delete button unpins without triggering click or drag.
- [ ] Deleting a pinned folder (with pinned nested scripts) removes those pins; orderings stay contiguous.
- [ ] Renaming a pinned folder/script updates the popover label.
- [ ] `tsc --noEmit` and backend compile pass; bundled native app works for all of the above.

## 7. Open questions (defaults chosen — confirm or override)

| # | Question | Default in this plan |
|---|---|---|
| 1 | New pin goes to top or bottom? | **Bottom** (`ordering = count`). |
| 2 | After executing a script from the popover, close the popover? | **Keep open** (spinner visible). |
| 3 | Pinned markdown click behaviour? | **Open markdown** (cannot execute). |
| 4 | Pinned script click also navigates to its folder? | **No**, execute only. |
| 5 | Allow pinning system-level folders (e.g. Drafts)? | Hide "Pin" on the virtual Drafts entry only. |
