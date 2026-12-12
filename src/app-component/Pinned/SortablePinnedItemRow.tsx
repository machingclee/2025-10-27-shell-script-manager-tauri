import React from "react";
import { defaultAnimateLayoutChanges, useSortable } from "@dnd-kit/sortable";
import { CSS } from "@dnd-kit/utilities";
import type { PinnedItemResponse, PinnedWorkspaceDTO } from "@/store/api/pinnedItemApi";
import PinnedItemRow from "./PinnedItemRow";

/**
 * A pinned row that is draggable by its whole surface (no GripVertical handle).
 *
 * A single click does nothing on purpose: dragging and clicking share the same
 * surface, so the action (run the script / open the markdown / go to the folder)
 * is bound to a double click.
 *
 * The sortable id is the pin id itself, not `scope + id`: a pin is filed into at
 * most one group, so it only ever appears in one list and the same id keeps
 * working when the row is moved into another group mid-drag.
 */
export default function SortablePinnedItemRow({
    item,
    scope,
    workspaces,
    onActivate,
    onUnpin,
    onSetWorkspace,
    suppressClickRef,
}: {
    item: PinnedItemResponse;
    scope: number | null;
    workspaces: PinnedWorkspaceDTO[];
    onActivate: (item: PinnedItemResponse) => void;
    onUnpin: (item: PinnedItemResponse) => void;
    onSetWorkspace: (item: PinnedItemResponse, workspaceId: number | null) => void;
    suppressClickRef: React.MutableRefObject<boolean>;
}) {
    const { attributes, listeners, setNodeRef, transform, transition, isDragging, isSorting } = useSortable({
        id: item.id,
        data: { type: "pinned-item", item, scope },
        animateLayoutChanges: (args) => {
            const { isSorting, wasDragging } = args;
            // No animation while sorting or right after a drop — kills the flicker.
            if (isSorting || wasDragging) return false;
            return defaultAnimateLayoutChanges(args);
        },
    });

    const style: React.CSSProperties = {
        transform: CSS.Transform.toString(transform),
        transition: isSorting ? transition : undefined,
        opacity: isDragging ? 0.35 : 1,
        width: "100%",
        touchAction: "none",
    };

    return (
        <div
            ref={setNodeRef}
            style={style}
            {...attributes}
            {...listeners}
            className="relative w-full cursor-grab active:cursor-grabbing"
            onDoubleClick={() => {
                // A drag ends with a click that dnd-kit swallows; ignore a double
                // click that arrives right after one.
                if (suppressClickRef.current) return;
                onActivate(item);
            }}
        >
            <div className="w-full">
                <PinnedItemRow
                    item={item}
                    workspaces={workspaces}
                    onUnpin={onUnpin}
                    onSetWorkspace={onSetWorkspace}
                />
            </div>
        </div>
    );
}
