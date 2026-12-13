import React, { useCallback } from "react";
import { defaultAnimateLayoutChanges, useSortable } from "@dnd-kit/sortable";
import { CSS } from "@dnd-kit/utilities";
import type { PinnedItemResponse } from "@/store/api/pinnedItemApi";
import PinnedItemRow from "./PinnedItemRow";

/**
 * Menus/dialogs opened from a row are portaled to <body>, but React still
 * bubbles their events through this draggable row. Ignoring presses that start
 * inside them keeps typing (e.g. a space in a rename input) and text selection
 * from starting a row drag.
 */
function isInsidePortaledOverlay(target: EventTarget | null): boolean {
    return (
        target instanceof Element &&
        target.closest("[role='dialog'], [role='alertdialog'], [role='menu'], [role='listbox']") !=
            null
    );
}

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
    onActivate,
    onUnpin,
    suppressClickRef,
}: {
    item: PinnedItemResponse;
    scope: number | null;
    onActivate: (item: PinnedItemResponse) => void;
    onUnpin: (item: PinnedItemResponse) => void;
    suppressClickRef: React.MutableRefObject<boolean>;
}) {
    const {
        attributes,
        listeners,
        setNodeRef,
        setActivatorNodeRef,
        transform,
        transition,
        isDragging,
        isSorting,
    } = useSortable({
        id: item.id,
        data: { type: "pinned-item", item, scope },
        animateLayoutChanges: (args) => {
            const { isSorting, wasDragging } = args;
            // No animation while sorting or right after a drop — kills the flicker.
            if (isSorting || wasDragging) return false;
            return defaultAnimateLayoutChanges(args);
        },
    });

    // Same node for both refs: the whole row is the drag activator, so keyboard
    // drags only start when the row itself (not a portaled dialog input) is focused.
    const setRefs = useCallback(
        (node: HTMLDivElement | null) => {
            setNodeRef(node);
            setActivatorNodeRef(node);
        },
        [setNodeRef, setActivatorNodeRef]
    );

    const rowListeners = listeners
        ? {
              ...listeners,
              onPointerDown: (event: React.PointerEvent<HTMLDivElement>) => {
                  if (isInsidePortaledOverlay(event.target)) return;
                  listeners.onPointerDown?.(event);
              },
              onKeyDown: (event: React.KeyboardEvent<HTMLDivElement>) => {
                  if (isInsidePortaledOverlay(event.target)) return;
                  listeners.onKeyDown?.(event);
              },
          }
        : undefined;

    const style: React.CSSProperties = {
        transform: CSS.Transform.toString(transform),
        transition: isSorting ? transition : undefined,
        opacity: isDragging ? 0.35 : 1,
        width: "100%",
        touchAction: "none",
    };

    return (
        <div
            ref={setRefs}
            style={style}
            {...attributes}
            {...rowListeners}
            className="relative w-full cursor-grab active:cursor-grabbing"
            onDoubleClick={(event) => {
                // Menus/dialogs are portaled children of this row in the React tree.
                if (isInsidePortaledOverlay(event.target)) return;
                // A drag ends with a click that dnd-kit swallows; ignore a double
                // click that arrives right after one.
                if (suppressClickRef.current) return;
                onActivate(item);
            }}
        >
            <div className="w-full">
                <PinnedItemRow item={item} onUnpin={onUnpin} />
            </div>
        </div>
    );
}
