import React from "react";
import { SortableContext, verticalListSortingStrategy } from "@dnd-kit/sortable";
import type { PinnedItemResponse, PinnedWorkspaceDTO } from "@/store/api/pinnedItemApi";
import SortablePinnedItemRow from "./SortablePinnedItemRow";

/**
 * The sortable rows of one scope (the unfiled list or one pinned workspace). The
 * shared `DndContext` lives in `PinnedButton`; this component only owns the
 * `SortableContext` for its scope. The dragged pin stays in its list.
 */
export default function PinnedItemsSortableList({
    scope,
    items,
    workspaces,
    isDragging,
    suppressClickRef,
    onActivate,
    onUnpin,
    onSetWorkspace,
    emptyHint,
    draggingHint,
}: {
    scope: number | null;
    items: PinnedItemResponse[];
    workspaces: PinnedWorkspaceDTO[];
    isDragging: boolean;
    suppressClickRef: React.MutableRefObject<boolean>;
    onActivate: (item: PinnedItemResponse) => void;
    onUnpin: (item: PinnedItemResponse) => void;
    onSetWorkspace: (item: PinnedItemResponse, workspaceId: number | null) => void;
    emptyHint?: string;
    draggingHint?: string;
}) {
    if (items.length === 0) {
        const hint = isDragging ? (draggingHint ?? emptyHint) : emptyHint;
        if (!hint) return null;
        return (
            <div className="px-2 py-1.5 text-xs text-gray-500 dark:text-neutral-400">{hint}</div>
        );
    }

    return (
        <SortableContext
            items={items.map((item) => item.id)}
            strategy={verticalListSortingStrategy}
        >
            <div className="flex flex-col gap-0.5">
                {items.map((item) => (
                    <SortablePinnedItemRow
                        key={item.id}
                        item={item}
                        scope={scope}
                        workspaces={workspaces}
                        onActivate={onActivate}
                        onUnpin={onUnpin}
                        onSetWorkspace={onSetWorkspace}
                        suppressClickRef={suppressClickRef}
                    />
                ))}
            </div>
        </SortableContext>
    );
}
