import React, { useEffect, useLayoutEffect, useMemo, useRef, useState } from "react";
import { createPortal } from "react-dom";
import { Folder, FolderPlus, Pin, X } from "lucide-react";
import {
    DndContext,
    DragOverlay,
    KeyboardSensor,
    PointerSensor,
    closestCenter,
    pointerWithin,
    useDroppable,
    useSensor,
    useSensors,
} from "@dnd-kit/core";
import type {
    ClientRect,
    CollisionDetection,
    DragEndEvent,
    DragOverEvent,
    DragStartEvent,
    UniqueIdentifier,
} from "@dnd-kit/core";
import {
    SortableContext,
    sortableKeyboardCoordinates,
    verticalListSortingStrategy,
} from "@dnd-kit/sortable";
import { Button } from "@/components/ui/button";
import OverlayScrollbar from "@/components/ui/overlay-scrollbar";
import { cn } from "@/lib/utils";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import { setOpenPopover, toggleOpenPopover } from "@/store/slices/appSlice";
import {
    pinnedItemApi,
    pinnedItemsInScope,
    pinnedScopeDroppableId,
    pinnedWorkspaceSortableId,
    type PinnedItemResponse,
    type PinnedWorkspaceDTO,
} from "@/store/api/pinnedItemApi";
import { placePinInScope } from "@/lib/pinnedItemsOrder";
import { fadePopoverClass, useFadePresence } from "@/lib/useFadePresence";
import { toast } from "@/hooks/use-toast";
import PinnedCountBadge from "./PinnedCountBadge";
import PinnedItemRow from "./PinnedItemRow";
import PinnedItemsSortableList from "./PinnedItemsSortableList";
import PinnedWorkspaceSection from "./PinnedWorkspaceSection";
import { usePinnedItemActions } from "./usePinnedItemActions";

const PANEL_WIDTH = 448;
const PANEL_HEIGHT = 512;
const GAP = 8;
/** The list's `gap-0.5` plus a little slack, so the midpoint doesn't miss a row between items. */
const ROW_GAP_SLOP = 8;

type DragPayload = {
    type?: string;
    workspaceId?: number;
    item?: PinnedItemResponse;
    scope?: number | null;
};

/**
 * Algorithm collisions wrap the droppable: the pin payload is
 * `droppableContainer.data.current`, not `data.current`.
 */
function payloadOf(data: unknown): DragPayload | undefined {
    const descriptor = data as
        | {
              droppableContainer?: { data?: { current?: DragPayload } };
              current?: DragPayload;
          }
        | undefined;
    return descriptor?.droppableContainer?.data?.current ?? descriptor?.current;
}

/** Vertical distance from `y` to a rect; 0 when `y` is inside it. */
function verticalDistance(y: number, rect: ClientRect) {
    if (y < rect.top) return rect.top - y;
    if (y > rect.bottom) return y - rect.bottom;
    return 0;
}

/** Snapshot of a pin that the local drag copy can mutate freely. */
function clonePin(pin: PinnedItemResponse): PinnedItemResponse {
    return { ...pin, workspace: pin.workspace ? { ...pin.workspace } : null };
}

/**
 * The unfiled list as a drop surface. It must live inside the `DndContext` to
 * register, and it is always rendered while a drag is in flight so a pin can be
 * dragged out of every group.
 */
function PinnedUnfiledZone({
    hasGroups,
    items,
    workspaces,
    isDragging,
    suppressClickRef,
    onActivate,
    onUnpin,
    onSetWorkspace,
}: {
    hasGroups: boolean;
    items: PinnedItemResponse[];
    workspaces: PinnedWorkspaceDTO[];
    isDragging: boolean;
    suppressClickRef: React.MutableRefObject<boolean>;
    onActivate: (item: PinnedItemResponse) => void;
    onUnpin: (item: PinnedItemResponse) => void;
    onSetWorkspace: (item: PinnedItemResponse, workspaceId: number | null) => void;
}) {
    const { setNodeRef, isOver } = useDroppable({
        id: pinnedScopeDroppableId(null),
        data: { type: "pinned-scope", scope: null },
    });

    return (
        <div
            ref={setNodeRef}
            className={cn(
                "rounded-md",
                isDragging &&
                    isOver &&
                    "bg-gray-100 ring-1 ring-gray-300 dark:bg-neutral-700/40 dark:ring-neutral-600"
            )}
        >
            {hasGroups && (
                <div className="px-2 pt-1 pb-0.5 text-[11px] font-medium uppercase tracking-wide text-gray-400 dark:text-neutral-500">
                    Unfiled
                </div>
            )}
            <PinnedItemsSortableList
                scope={null}
                items={items}
                workspaces={workspaces}
                isDragging={isDragging}
                suppressClickRef={suppressClickRef}
                onActivate={onActivate}
                onUnpin={onUnpin}
                onSetWorkspace={onSetWorkspace}
                emptyHint={hasGroups ? "No unfiled pins" : undefined}
                draggingHint="Drop here to unfile"
            />
        </div>
    );
}

export default function PinnedButton() {
    const dispatch = useAppDispatch();
    const open = useAppSelector((s) => s.app.openPopover === "pinned");
    const backendPort = useAppSelector((s) => s.config.backendPort);
    const { mounted, visible } = useFadePresence(open);
    const rootRef = useRef<HTMLDivElement>(null);
    const panelRef = useRef<HTMLDivElement>(null);
    const createInputRef = useRef<HTMLInputElement>(null);
    const suppressClickRef = useRef(false);
    const [panelBox, setPanelBox] = useState({ top: 0, left: 0 });
    const [isCreatingFolder, setIsCreatingFolder] = useState(false);
    const [newFolderName, setNewFolderName] = useState("");
    const [activeDrag, setActiveDrag] = useState<{
        item: PinnedItemResponse;
        scope: number | null;
    } | null>(null);
    /** Scope the dragged pin currently sits in (it is moved live while hovering other groups). */
    const currentScopeRef = useRef<number | null>(null);
    /** The list before the drag started; the origin index is read from it. */
    const [activeFolder, setActiveFolder] = useState<PinnedWorkspaceDTO | null>(null);
    const dragBaseRef = useRef<PinnedItemResponse[] | null>(null);
    /** Cache patches made by cross-group hovering, undone before the real mutation. */
    const dragPatchesRef = useRef<{ undo: () => void }[]>([]);

    // Always subscribed: this also keeps the cache warm for the context-menu
    // "Pin"/"Unpin" item and for undo/redo refetches.
    const { data: pinnedItems = [] } = pinnedItemApi.endpoints.getAllPinnedItems.useQuery(
        undefined,
        { skip: !backendPort }
    );
    const { data: pinnedWorkspaces = [] } = pinnedItemApi.endpoints.getAllPinnedWorkspaces.useQuery(
        undefined,
        {
            skip: !backendPort,
        }
    );
    const [createPinnedWorkspace] = pinnedItemApi.endpoints.createPinnedWorkspace.useMutation();
    const [reorderPinnedItems] = pinnedItemApi.endpoints.reorderPinnedItems.useMutation();
    const [movePinnedItem] = pinnedItemApi.endpoints.movePinnedItem.useMutation();
    const [reorderPinnedWorkspaces] = pinnedItemApi.endpoints.reorderPinnedWorkspaces.useMutation();
    const [unpinItem] = pinnedItemApi.endpoints.unpinItem.useMutation();
    const [setPinnedItemWorkspace] = pinnedItemApi.endpoints.setPinnedItemWorkspace.useMutation();
    const { activate } = usePinnedItemActions();

    const sensors = useSensors(
        // Whole-row activator — require a few pixels so a click stays a click.
        useSensor(PointerSensor, { activationConstraint: { distance: 5 } }),
        useSensor(KeyboardSensor, { coordinateGetter: sortableKeyboardCoordinates })
    );

    const itemsOf = (scope: number | null) => pinnedItemsInScope(pinnedItems, scope);
    const unfiledItems = useMemo(() => pinnedItemsInScope(pinnedItems, null), [pinnedItems]);

    /**
     * Rows win over their surrounding scope. The pointer in the gap between two
     * rows still counts as the nearest row; otherwise the scope (header, empty
     * area, collapsed group) is the target.
     */
    const collisionDetection: CollisionDetection = (args) => {
        // Dragging a folder: only the other folders count, nearest by centre.
        if ((args.active.data.current as DragPayload | undefined)?.type === "pinned-workspace") {
            return closestCenter({
                ...args,
                droppableContainers: args.droppableContainers.filter(
                    (container) =>
                        (container.data.current as DragPayload | undefined)?.type ===
                        "pinned-workspace"
                ),
            });
        }
        const pointer = args.pointerCoordinates;
        if (!pointer) return closestCenter(args);
        const isRow = (data: unknown) => payloadOf(data)?.type === "pinned-item";
        const isScope = (data: unknown) => payloadOf(data)?.type === "pinned-scope";

        const hit = pointerWithin(args);
        const hitRows = hit.filter((collision) => isRow(collision.data));
        if (hitRows.length) return hitRows;

        let nearest: { id: UniqueIdentifier; distance: number } | null = null;
        for (const container of args.droppableContainers) {
            const payload = container.data.current as DragPayload | undefined;
            if (payload?.type !== "pinned-item") continue;
            const rect = args.droppableRects.get(container.id);
            if (!rect) continue;
            const distance = verticalDistance(pointer.y, rect);
            if (!nearest || distance < nearest.distance) nearest = { id: container.id, distance };
        }
        if (nearest && nearest.distance <= ROW_GAP_SLOP) return [{ id: nearest.id }];

        const hitScopes = hit.filter((collision) => isScope(collision.data));
        if (hitScopes.length) return hitScopes;
        return [];
    };

    const releaseClickSuppression = () => {
        // The click that ends a drag fires before this timer, so one click is
        // swallowed and the next real click works.
        window.setTimeout(() => {
            suppressClickRef.current = false;
        }, 0);
    };

    const undoDragPatches = () => {
        const patches = dragPatchesRef.current;
        dragPatchesRef.current = [];
        for (let i = patches.length - 1; i >= 0; i--) patches[i].undo();
    };

    const resetDrag = () => {
        setActiveFolder(null);
        dragBaseRef.current = null;
        setActiveDrag(null);
        releaseClickSuppression();
    };

    const handleDragStart = (event: DragStartEvent) => {
        const data = event.active.data.current as DragPayload | undefined;
        suppressClickRef.current = true;
        dragPatchesRef.current = [];
        if (data?.type === "pinned-workspace") {
            setActiveFolder(pinnedWorkspaces.find((w) => w.id === data.workspaceId) ?? null);
            return;
        }
        if (!data?.item) {
            setActiveDrag(null);
            return;
        }
        const scope = data.scope ?? null;
        currentScopeRef.current = scope;
        dragBaseRef.current = pinnedItems.map(clonePin);
        // The pin stays in the list (its row is dimmed); sortable shifts the rows.
        setActiveDrag({ item: data.item, scope });
    };

    /**
     * Sorting inside one group is pure dnd-kit. Only when the pointer enters
     * another group is the pin moved there (in the cache), so that group's own
     * sortable context takes over.
     */
    const handleDragOver = (event: DragOverEvent) => {
        const { active, over } = event;
        if (!over) return;
        if ((active.data.current as DragPayload | undefined)?.type === "pinned-workspace") return;
        const data = over.data.current as DragPayload | undefined;
        if (data?.type !== "pinned-item" && data?.type !== "pinned-scope") return;
        const overScope = data.scope ?? null;
        if (overScope === currentScopeRef.current) return;

        const activeId = Number(active.id);
        const list = itemsOf(overScope).filter((item) => item.id !== activeId);
        let insertIndex = list.length;
        if (data.type === "pinned-item") {
            const rowIndex = list.findIndex((item) => item.id === Number(over.id));
            if (rowIndex >= 0) {
                const translated = active.rect.current.translated;
                const below =
                    !!translated &&
                    translated.top + translated.height / 2 > over.rect.top + over.rect.height / 2;
                insertIndex = below ? rowIndex + 1 : rowIndex;
            }
        }
        currentScopeRef.current = overScope;
        dragPatchesRef.current.push(
            dispatch(
                pinnedItemApi.util.updateQueryData("getAllPinnedItems", undefined, (draft) => {
                    placePinInScope(draft, activeId, overScope, insertIndex);
                })
            )
        );
    };

    const handleDragEnd = (event: DragEndEvent) => {
        const { active, over } = event;
        if ((active.data.current as DragPayload | undefined)?.type === "pinned-workspace") {
            setActiveFolder(null);
            releaseClickSuppression();
            const fromId = (active.data.current as DragPayload).workspaceId;
            const toId = (over?.data.current as DragPayload | undefined)?.workspaceId;
            if (fromId == null || toId == null || fromId === toId) return;
            const fromIndex = pinnedWorkspaces.findIndex((w) => w.id === fromId);
            const toIndex = pinnedWorkspaces.findIndex((w) => w.id === toId);
            if (fromIndex < 0 || toIndex < 0) return;
            // Only the `ordering` column changes; the optimistic patch re-indexes the cache.
            reorderPinnedWorkspaces({ fromIndex, toIndex });
            return;
        }
        const origin = activeDrag;
        const base = dragBaseRef.current;
        const activeId = Number(active.id);
        const scope = currentScopeRef.current;

        // Position inside the current group, measured before the preview patches are undone.
        const list = itemsOf(scope);
        const activeIndex = list.findIndex((item) => item.id === activeId);
        const overData = over?.data.current as DragPayload | undefined;
        const overIndex =
            over && overData?.type === "pinned-item" && (overData.scope ?? null) === scope
                ? list.findIndex((item) => item.id === Number(over.id))
                : -1;
        const finalIndex = overIndex >= 0 ? overIndex : activeIndex;

        // Restore first, then let the mutation's optimistic patch move the pin —
        // both land in this same tick, so the old position is never rendered.
        undoDragPatches();
        resetDrag();

        if (!origin || !base || finalIndex < 0) return;

        if (origin.scope === scope) {
            const fromIndex = pinnedItemsInScope(base, origin.scope).findIndex(
                (item) => item.id === activeId
            );
            if (fromIndex === -1 || fromIndex === finalIndex) return;
            reorderPinnedItems({ fromIndex, toIndex: finalIndex, pinnedWorkspaceId: origin.scope });
            return;
        }

        movePinnedItem({
            pinnedItemId: activeId,
            fromWorkspaceId: origin.scope,
            toWorkspaceId: scope,
            insertIndex: finalIndex,
        }).then(reportPlacementError);
    };

    const handleDragCancel = () => {
        releaseClickSuppression();
        undoDragPatches();
        resetDrag();
    };

    const handleUnpin = (item: PinnedItemResponse) => {
        unpinItem(item.id);
    };

    /** The placement policy lives in the backend; surface its reason when a drop is rejected. */
    const reportPlacementError = (result: { error?: unknown }) => {
        if (!result.error) return;
        const data = (result.error as { data?: { errorMessage?: string } }).data;
        toast({
            variant: "destructive",
            title: data?.errorMessage ?? "Could not move the pin",
        });
    };

    const handleSetWorkspace = (item: PinnedItemResponse, workspaceId: number | null) => {
        setPinnedItemWorkspace({
            pinnedItemId: item.id,
            pinnedWorkspaceId: workspaceId,
        }).then(reportPlacementError);
    };

    useLayoutEffect(() => {
        if (!open) return;
        function place() {
            const rect = rootRef.current?.getBoundingClientRect();
            if (!rect) return;
            // Aligned to the button, clamped so the panel stays inside the window.
            const left = Math.max(GAP, Math.min(rect.left, window.innerWidth - PANEL_WIDTH - GAP));
            const top = Math.max(
                GAP,
                Math.min(rect.bottom + GAP, window.innerHeight - PANEL_HEIGHT - GAP)
            );
            setPanelBox({ top, left });
        }
        place();
        window.addEventListener("resize", place);
        return () => window.removeEventListener("resize", place);
    }, [open]);

    useEffect(() => {
        if (open) return;
        setIsCreatingFolder(false);
        setNewFolderName("");
    }, [open]);

    useEffect(() => {
        if (isCreatingFolder) createInputRef.current?.focus();
    }, [isCreatingFolder]);

    useEffect(() => {
        if (!open) return;
        function onPointerDown(event: MouseEvent) {
            const target = event.target as HTMLElement;
            if (rootRef.current?.contains(target) || panelRef.current?.contains(target)) return;
            if (
                target.closest(
                    "[role='menu'], [role='menuitem'], [role='dialog'], [role='alertdialog']"
                )
            ) {
                return;
            }
            if (
                document.querySelector(
                    "[role='dialog'][data-state='open'], [role='alertdialog'][data-state='open']"
                )
            ) {
                return;
            }
            dispatch(setOpenPopover(null));
        }
        document.addEventListener("mousedown", onPointerDown, true);
        return () => document.removeEventListener("mousedown", onPointerDown, true);
    }, [open, dispatch]);

    const commitCreateFolder = () => {
        const name = newFolderName.trim();
        setNewFolderName("");
        setIsCreatingFolder(false);
        if (!name) return;
        createPinnedWorkspace({ name });
    };

    const hasGroups = pinnedWorkspaces.length > 0;
    const isDragging = activeDrag != null;
    const totalPins = pinnedItems.length;
    const showUnfiled = hasGroups || unfiledItems.length > 0 || isDragging;

    return (
        <div
            ref={rootRef}
            className="relative"
            style={{ opacity: open ? 1 : 0.3, transition: "opacity 0.2s ease" }}
            onMouseDown={(event) => event.stopPropagation()}
        >
            <Button
                type="button"
                variant="ghost"
                size="sm"
                className="h-8 bg-white p-1 rounded-md border-0 !shadow-none hover:bg-gray-300 focus:ring-0 dark:bg-neutral-700 dark:text-white dark:hover:bg-neutral-600"
                onClick={() => dispatch(toggleOpenPopover("pinned"))}
                title="Pinned items"
                aria-label="Pinned items"
            >
                <Pin className="w-4 h-4" />
            </Button>
            {mounted &&
                createPortal(
                    <div
                        ref={panelRef}
                        // Portals bubble React events to the React parent, i.e. the title bar,
                        // whose double-click handler toggles maximize.
                        onDoubleClick={(event) => event.stopPropagation()}
                        className={`fixed z-[10000] flex flex-col overflow-hidden rounded-lg border border-gray-200 bg-white text-black shadow-lg dark:border-neutral-700 dark:bg-neutral-800 dark:text-white ${fadePopoverClass(visible)}`}
                        style={{
                            top: panelBox.top,
                            left: panelBox.left,
                            width: PANEL_WIDTH,
                            height: PANEL_HEIGHT,
                        }}
                        onMouseDown={(event) => event.stopPropagation()}
                    >
                        <div className="flex flex-shrink-0 items-center justify-between gap-2 border-b border-gray-200 px-3 py-2 dark:border-neutral-700">
                            <div className="flex items-center gap-2">
                                <Pin className="h-4 w-4" />
                                <p className="text-sm font-semibold">Pinned</p>
                                {totalPins > 0 && (
                                    <PinnedCountBadge
                                        count={totalPins}
                                        label={`${totalPins} pinned items`}
                                    />
                                )}
                            </div>
                            <div className="flex items-center gap-1">
                                <button
                                    type="button"
                                    aria-label="New pinned folder"
                                    title="New pinned folder"
                                    onClick={() => {
                                        setNewFolderName("");
                                        setIsCreatingFolder(true);
                                    }}
                                    className="rounded p-1 text-gray-400 hover:text-gray-600 dark:text-neutral-400 dark:hover:text-neutral-200"
                                >
                                    <FolderPlus className="h-4 w-4" />
                                </button>
                                <button
                                    type="button"
                                    aria-label="Close pinned items"
                                    onClick={() => dispatch(setOpenPopover(null))}
                                    className="rounded p-1 text-gray-400 hover:text-gray-600 dark:text-neutral-400 dark:hover:text-neutral-200"
                                >
                                    <X className="h-4 w-4" />
                                </button>
                            </div>
                        </div>

                        <div className="min-h-0 flex-1">
                            <DndContext
                                sensors={sensors}
                                collisionDetection={collisionDetection}
                                onDragStart={handleDragStart}
                                onDragOver={handleDragOver}
                                onDragEnd={handleDragEnd}
                                onDragCancel={handleDragCancel}
                            >
                                <OverlayScrollbar className="h-full">
                                    <div className="flex min-h-full flex-col p-1">
                                        {isCreatingFolder && (
                                            <div className="mb-1 flex items-center gap-2 px-2 py-1.5">
                                                <FolderPlus className="h-4 w-4 flex-shrink-0 text-gray-500 dark:text-neutral-400" />
                                                <input
                                                    ref={createInputRef}
                                                    value={newFolderName}
                                                    placeholder="Folder name"
                                                    onChange={(e) =>
                                                        setNewFolderName(e.target.value)
                                                    }
                                                    onBlur={commitCreateFolder}
                                                    onKeyDown={(e) => {
                                                        if (
                                                            e.key === "Enter" &&
                                                            !e.nativeEvent.isComposing
                                                        ) {
                                                            e.preventDefault();
                                                            commitCreateFolder();
                                                        }
                                                        if (e.key === "Escape") {
                                                            e.preventDefault();
                                                            setNewFolderName("");
                                                            setIsCreatingFolder(false);
                                                        }
                                                    }}
                                                    className="min-w-0 flex-1 rounded border border-gray-300 bg-white px-1.5 py-0.5 text-sm text-black outline-none dark:border-neutral-600 dark:bg-neutral-700 dark:text-white"
                                                />
                                            </div>
                                        )}

                                        {totalPins === 0 &&
                                            !hasGroups &&
                                            !isDragging &&
                                            !isCreatingFolder && (
                                                <div className="flex flex-1 items-center justify-center px-6 text-center text-sm text-gray-500 dark:text-neutral-400">
                                                    Right-click a folder or script → Pin
                                                </div>
                                            )}

                                        {showUnfiled && (
                                            <PinnedUnfiledZone
                                                hasGroups={hasGroups}
                                                items={unfiledItems}
                                                workspaces={pinnedWorkspaces}
                                                isDragging={isDragging}
                                                suppressClickRef={suppressClickRef}
                                                onActivate={activate}
                                                onUnpin={handleUnpin}
                                                onSetWorkspace={handleSetWorkspace}
                                            />
                                        )}

                                        <SortableContext
                                            items={pinnedWorkspaces.map((w) =>
                                                pinnedWorkspaceSortableId(w.id)
                                            )}
                                            strategy={verticalListSortingStrategy}
                                        >
                                            {pinnedWorkspaces.map((workspace, index) => (
                                                <PinnedWorkspaceSection
                                                    key={workspace.id}
                                                    workspace={workspace}
                                                    index={index}
                                                    total={pinnedWorkspaces.length}
                                                    items={itemsOf(workspace.id)}
                                                    workspaces={pinnedWorkspaces}
                                                    dragging={isDragging}
                                                    suppressClickRef={suppressClickRef}
                                                    onActivate={activate}
                                                    onUnpin={handleUnpin}
                                                    onSetWorkspace={handleSetWorkspace}
                                                />
                                            ))}
                                        </SortableContext>
                                    </div>
                                </OverlayScrollbar>
                                {/*
                                 * No drop animation: the drop either reorders the
                                 * list or moves the pin to another group, so by the
                                 * time the overlay would animate, the source node is
                                 * gone — it would fly back to a stale position and
                                 * then vanish. Disappear at the release point.
                                 */}
                                <DragOverlay dropAnimation={null}>
                                    {activeFolder ? (
                                        <div className="flex w-[300px] cursor-grabbing items-center gap-2 rounded-md bg-white px-2 py-1.5 opacity-90 shadow-lg dark:bg-neutral-800">
                                            <Folder
                                                className="h-5 w-5 flex-shrink-0 text-gray-600 dark:text-neutral-300"
                                                fill="currentColor"
                                            />
                                            <span className="min-w-0 flex-1 truncate text-[15px]">
                                                {activeFolder.name}
                                            </span>
                                            <PinnedCountBadge
                                                count={itemsOf(activeFolder.id).length}
                                            />
                                        </div>
                                    ) : activeDrag ? (
                                        <div
                                            className="cursor-grabbing rounded-md bg-white opacity-80 shadow-lg dark:bg-neutral-800"
                                            style={{ width: PANEL_WIDTH - 20 }}
                                        >
                                            <PinnedItemRow item={activeDrag.item} overlay />
                                        </div>
                                    ) : null}
                                </DragOverlay>
                            </DndContext>
                        </div>
                    </div>,
                    document.body
                )}
        </div>
    );
}
