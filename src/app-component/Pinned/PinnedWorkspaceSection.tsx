import React, { useEffect, useRef, useState } from "react";
import { ChevronDown, ChevronRight, Folder, Pencil, Trash2 } from "lucide-react";
import {
    ContextMenu,
    ContextMenuContent,
    ContextMenuItem,
    ContextMenuSeparator,
    ContextMenuTrigger,
} from "@/components/ui/context-menu";
import { useDroppable } from "@dnd-kit/core";
import { useSortable } from "@dnd-kit/sortable";
import { CSS } from "@dnd-kit/utilities";
import { cn } from "@/lib/utils";
import {
    pinnedItemApi,
    pinnedScopeDroppableId,
    pinnedWorkspaceSortableId,
} from "@/store/api/pinnedItemApi";
import type { PinnedItemResponse, PinnedWorkspaceDTO } from "@/store/api/pinnedItemApi";
import PinnedCountBadge from "./PinnedCountBadge";
import PinnedItemsSortableList from "./PinnedItemsSortableList";

/**
 * One pinned folder: collapsible header (rename inline, reorder, delete) plus its
 * own drag surface. Deleting keeps the pins — they fall back to the unfiled list.
 */
export default function PinnedWorkspaceSection({
    workspace,
    index,
    total,
    items,
    workspaces,
    dragging,
    suppressClickRef,
    onActivate,
    onUnpin,
    onSetWorkspace,
}: {
    workspace: PinnedWorkspaceDTO;
    index: number;
    total: number;
    items: PinnedItemResponse[];
    workspaces: PinnedWorkspaceDTO[];
    /** True while any pin is being dragged. */
    dragging: boolean;
    suppressClickRef: React.MutableRefObject<boolean>;
    onActivate: (item: PinnedItemResponse) => void;
    onUnpin: (item: PinnedItemResponse) => void;
    onSetWorkspace: (item: PinnedItemResponse, workspaceId: number | null) => void;
}) {
    const [updatePinnedWorkspace] = pinnedItemApi.endpoints.updatePinnedWorkspace.useMutation();
    const [deletePinnedWorkspace] = pinnedItemApi.endpoints.deletePinnedWorkspace.useMutation();
    const [reorderPinnedWorkspaces] = pinnedItemApi.endpoints.reorderPinnedWorkspaces.useMutation();

    const [isExpanded, setIsExpanded] = useState(false);
    const [isRenaming, setIsRenaming] = useState(false);
    const [draftName, setDraftName] = useState(workspace.name);
    const inputRef = useRef<HTMLInputElement>(null);
    /** When the edit began — the menu's focus hand-off must not end it. */
    const renameStartedAt = useRef(0);

    // A rename from another window / undo must not leave a stale draft behind.
    useEffect(() => {
        if (!isRenaming) setDraftName(workspace.name);
    }, [workspace.name, isRenaming]);

    const startRenaming = () => {
        setDraftName(workspace.name);
        renameStartedAt.current = Date.now();
        setIsRenaming(true);
    };

    // The context menu moves focus back to its trigger when it closes, which drops
    // focus to <body> right after the input mounts. `autoFocus` loses that race, so
    // grab focus on the next frame instead.
    useEffect(() => {
        if (!isRenaming) return;
        const frame = requestAnimationFrame(() => {
            const input = inputRef.current;
            if (!input) return;
            input.focus();
            input.select();
        });
        return () => cancelAnimationFrame(frame);
    }, [isRenaming]);

    const commitRename = () => {
        const name = draftName.trim();
        setIsRenaming(false);
        if (!name || name === workspace.name) {
            setDraftName(workspace.name);
            return;
        }
        updatePinnedWorkspace({ id: workspace.id, name });
    };

    // A blur where focus simply fell away (no element took it) is the menu closing,
    // not the user leaving the field: take focus back instead of cancelling.
    const handleBlur = () => {
        const focusDropped = !document.activeElement || document.activeElement === document.body;
        const withinMenuHandoff = Date.now() - renameStartedAt.current < 250;
        if (focusDropped || withinMenuHandoff) {
            requestAnimationFrame(() => inputRef.current?.focus());
            return;
        }
        commitRename();
    };

    // The whole section is a drop surface, so a pin can be dragged onto a collapsed
    // group (append at the end) as well as between its rows.
    const { setNodeRef: setDropRef, isOver } = useDroppable({
        id: pinnedScopeDroppableId(workspace.id),
        data: { type: "pinned-scope", scope: workspace.id },
    });
    const isDropTarget = dragging && isOver;

    // The whole folder is sortable among folders; only the header starts the drag.
    const {
        setNodeRef: setSortRef,
        listeners,
        transform,
        transition,
        isDragging: isFolderDragging,
        isSorting,
    } = useSortable({
        id: pinnedWorkspaceSortableId(workspace.id),
        data: { type: "pinned-workspace", workspaceId: workspace.id },
    });

    // Hovering a collapsed group while dragging opens it, so the pin can be
    // inserted at an exact position.
    useEffect(() => {
        if (isDropTarget && !isExpanded) setIsExpanded(true);
    }, [isDropTarget, isExpanded]);

    const Chevron = isExpanded ? ChevronDown : ChevronRight;

    return (
        <div
            ref={setSortRef}
            className="mt-1 first:mt-0"
            style={{
                transform: CSS.Transform.toString(transform),
                transition: isSorting ? transition : undefined,
                opacity: isFolderDragging ? 0.35 : 1,
                position: "relative",
                zIndex: isFolderDragging ? 1 : undefined,
            }}
        >
            <div
                ref={setDropRef}
                className={cn(
                    "rounded-md",
                    isDropTarget &&
                        "bg-gray-100 ring-1 ring-gray-300 dark:bg-neutral-700/40 dark:ring-neutral-600"
                )}
            >
                <ContextMenu>
                    <ContextMenuTrigger asChild>
                        <div
                            {...(isRenaming ? {} : listeners)}
                            style={{ touchAction: "none" }}
                            onClick={() => {
                                // The click that ends a drag is swallowed; renaming owns its clicks.
                                if (isRenaming || suppressClickRef.current) return;
                                setIsExpanded((value) => !value);
                            }}
                            className={cn(
                                "flex w-full select-none items-center gap-2 rounded-md px-2 py-1.5 text-left transition-colors hover:bg-gray-100 dark:hover:bg-neutral-700",
                                !isRenaming && "cursor-grab active:cursor-grabbing"
                            )}
                            onDoubleClick={() => {
                                // Double-clicking inside the open input is text selection,
                                // not "start renaming again".
                                if (!isRenaming) startRenaming();
                            }}
                        >
                            <button
                                type="button"
                                aria-label={isExpanded ? "Collapse" : "Expand"}
                                className="flex-shrink-0 text-gray-500 hover:text-gray-700 dark:text-neutral-400 dark:hover:text-neutral-200"
                            >
                                <Chevron className="h-4 w-4" />
                            </button>
                            <span className="relative flex h-6 w-6 flex-shrink-0 items-center justify-center">
                                <Folder
                                    className="h-5 w-5 text-gray-600 dark:text-neutral-300"
                                    fill="currentColor"
                                />
                                <PinnedCountBadge
                                    count={items.length}
                                    className="pointer-events-none absolute -right-1.5 -top-1 h-3.5 min-w-[0.875rem] px-1 text-[9px] ring-2 ring-white dark:ring-neutral-800"
                                />
                            </span>
                            {isRenaming ? (
                                <input
                                    ref={inputRef}
                                    value={draftName}
                                    onChange={(e) => setDraftName(e.target.value)}
                                    onBlur={handleBlur}
                                    onKeyDown={(e) => {
                                        if (e.key === "Enter" && !e.nativeEvent.isComposing) {
                                            e.preventDefault();
                                            commitRename();
                                        }
                                        if (e.key === "Escape") {
                                            e.preventDefault();
                                            setDraftName(workspace.name);
                                            setIsRenaming(false);
                                        }
                                    }}
                                    className="min-w-0 flex-1 rounded border border-gray-300 bg-white px-1 text-[15px] font-normal text-black outline-none dark:border-neutral-600 dark:bg-neutral-700 dark:text-white"
                                />
                            ) : (
                                <span className="min-w-0 flex-1 truncate text-[15px] font-normal leading-6">
                                    {workspace.name}
                                </span>
                            )}
                        </div>
                    </ContextMenuTrigger>
                    <ContextMenuContent
                        className="bg-white dark:border-neutral-700 dark:bg-neutral-800"
                        // "Rename" opens an input in place. Radix would otherwise move
                        // focus back to the trigger when the menu closes, which blurs —
                        // and closes — the fresh input. Keep focus where it is; the
                        // input grabs it on the next frame.
                        onCloseAutoFocus={(event) => event.preventDefault()}
                    >
                        <ContextMenuItem
                            onClick={startRenaming}
                            className="cursor-pointer dark:text-neutral-200 dark:focus:bg-neutral-700"
                        >
                            <Pencil className="mr-2 h-4 w-4" />
                            Rename
                        </ContextMenuItem>
                        <ContextMenuSeparator className="dark:bg-neutral-700" />
                        <ContextMenuItem
                            disabled={index === 0}
                            onClick={() =>
                                reorderPinnedWorkspaces({ fromIndex: index, toIndex: index - 1 })
                            }
                            className="cursor-pointer dark:text-neutral-200 dark:focus:bg-neutral-700"
                        >
                            <ChevronRight className="mr-2 h-4 w-4 -rotate-90" />
                            Move up
                        </ContextMenuItem>
                        <ContextMenuItem
                            disabled={index === total - 1}
                            onClick={() =>
                                reorderPinnedWorkspaces({ fromIndex: index, toIndex: index + 1 })
                            }
                            className="cursor-pointer dark:text-neutral-200 dark:focus:bg-neutral-700"
                        >
                            <ChevronRight className="mr-2 h-4 w-4 rotate-90" />
                            Move down
                        </ContextMenuItem>
                        <ContextMenuSeparator className="dark:bg-neutral-700" />
                        <ContextMenuItem
                            onClick={() => deletePinnedWorkspace(workspace.id)}
                            className="cursor-pointer text-red-600 focus:text-red-600 dark:text-red-400 dark:focus:bg-neutral-700 dark:focus:text-red-400"
                        >
                            <Trash2 className="mr-2 h-4 w-4" />
                            Delete folder
                        </ContextMenuItem>
                    </ContextMenuContent>
                </ContextMenu>

                {isExpanded && (
                    // Align the item icons with the folder icon of the header above:
                    // header px-2 (8) + chevron (16) + gap-2 (8) puts the 20px folder
                    // icon at 34px, so the list starts at 26px (rows add their own px-2).
                    <div className="ml-[26px] mt-0.5 pb-1">
                        <PinnedItemsSortableList
                            scope={workspace.id}
                            items={items}
                            workspaces={workspaces}
                            isDragging={dragging}
                            suppressClickRef={suppressClickRef}
                            onActivate={onActivate}
                            onUnpin={onUnpin}
                            onSetWorkspace={onSetWorkspace}
                            emptyHint="Empty — right-click a pin → Organize"
                            draggingHint="Drop here to add"
                        />
                    </div>
                )}
            </div>
        </div>
    );
}
