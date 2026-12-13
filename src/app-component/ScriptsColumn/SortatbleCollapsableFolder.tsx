import React from "react";
import { useRef } from "react";
import { useSortable, SortableContext, verticalListSortingStrategy } from "@dnd-kit/sortable";
import { defaultAnimateLayoutChanges } from "@dnd-kit/sortable";
import { useState, useEffect } from "react";
import { CSS } from "@dnd-kit/utilities";
import { useDroppable, useDndContext } from "@dnd-kit/core";
import { cn } from "@/lib/utils";
import { GripVertical, Folder, ChevronRight, ChevronDown } from "lucide-react";
import { ScriptsFolderResponse } from "@/types/dto";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import { clearRevealFolderPath } from "@/store/slices/rootFolderSlice";
import clsx from "clsx";
import SortableScriptItem from "./SortableScriptItem";
import NameTagDisplay from "@/lib/NameTagDisplay";
import ScriptFolderContextMenu from "./ScriptFolderContextMenu";

export default function ({
    folder: folder,
    closeAllFoldersTrigger,
}: {
    folder: ScriptsFolderResponse;
    closeAllFoldersTrigger: number;
}) {
    const dispatch = useAppDispatch();
    const isReordering = useAppSelector((s) => s.folder.isReorderingFolder);
    const revealFolderPath = useAppSelector((s) => s.folder.revealFolderPath);
    const rowRef = useRef<HTMLElement | null>(null);
    const [isRevealed, setIsRevealed] = useState(false);
    const [isExpanded, setIsExpanded] = useState(false);

    // Close folder when closeAllFoldersTrigger changes
    useEffect(() => {
        if (closeAllFoldersTrigger > 0) {
            setIsExpanded(false);
        }
    }, [closeAllFoldersTrigger]);

    // Reveal requested by the pinned-items popover: expand every ancestor in the
    // chain, then scroll to and briefly highlight the deepest folder.
    useEffect(() => {
        if (!revealFolderPath || !revealFolderPath.includes(folder.id)) return;
        setIsExpanded(true);

        const isLeaf = revealFolderPath[revealFolderPath.length - 1] === folder.id;
        if (!isLeaf) return;

        rowRef.current?.scrollIntoView({ block: "center", behavior: "smooth" });
        setIsRevealed(true);

        const clearPathTimer = window.setTimeout(() => dispatch(clearRevealFolderPath()), 400);
        return () => window.clearTimeout(clearPathTimer);
    }, [revealFolderPath, folder.id, dispatch]);

    // The ring is timed separately so clearing the path (which re-runs the effect
    // above) cannot cancel the highlight fade.
    useEffect(() => {
        if (!isRevealed) return;
        const timer = window.setTimeout(() => setIsRevealed(false), 1600);
        return () => window.clearTimeout(timer);
    }, [isRevealed]);

    const onClick = () => {
        setIsExpanded(!isExpanded);
    };
    const isSelected = false;

    const {
        attributes,
        listeners,
        setNodeRef: setSortableNodeRef,
        transform,
        transition,
        isDragging,
        setActivatorNodeRef,
    } = useSortable({
        id: folder.id!!,
        data: {
            type: "folder",
            folderId: folder.id,
            folder: folder,
        },
        animateLayoutChanges: (args) => {
            const { isSorting, wasDragging } = args;
            // Disable all animations when actively sorting or just finished dragging
            if (isSorting || wasDragging) return false;
            return defaultAnimateLayoutChanges(args);
        },
    });

    // Make folder also a droppable target for scripts
    const { setNodeRef: setDroppableNodeRef } = useDroppable({
        id: `folder-droppable-${folder.id}`,
        data: {
            type: "folder",
            folderId: folder.id,
            folder: folder,
        },
    });

    // Get the active dragging item to check if it's a script
    const { active, over } = useDndContext();
    const isDraggingScript = active?.data.current?.type === "script";

    // Check if this folder's droppable OR sortable is the "over" target
    // The folder has both IDs: the sortable ID (folder.id) and droppable ID (folder-droppable-${folder.id})
    const isFolderOver = over?.id === `folder-droppable-${folder.id}` || over?.id === folder.id;

    // Only show highlight when dragging a script over this folder
    const showHighlight = isFolderOver && isDraggingScript;

    // Close folder when dragging starts
    useEffect(() => {
        if (isDragging && isExpanded) {
            setIsExpanded(false);
        }
    }, [isDragging]);

    const style: React.CSSProperties = {
        transform: CSS.Transform.toString(transform),
        transition: transform ? "none" : transition, // Disable transition while transforming
        opacity: isDragging ? 0 : 1,
        width: "100%",
        height: "auto",
        minHeight: "fit-content",
        touchAction: "none",
    };

    const combinedRef = (node: HTMLElement | null) => {
        rowRef.current = node;
        setSortableNodeRef(node);
        setDroppableNodeRef(node);
    };

    return (
        <>
            <div style={style} {...attributes} className="w-full flex-shrink-0" ref={combinedRef}>
                <ScriptFolderContextMenu folder={folder}>
                        <div
                            onClick={onClick}
                            className={clsx({
                                "flex items-center gap-3 pl-5 py-3 rounded-md transition-colors duration-200 w-full flex-shrink-0 cursor-pointer": true,
                                "hover:bg-gray-100 active:bg-gray-200 dark:hover:bg-neutral-700 dark:active:bg-neutral-600":
                                    !showHighlight,
                                "bg-gray-600 text-white hover:bg-gray-700 active:bg-gray-800 dark:bg-neutral-500 dark:hover:bg-neutral-600 dark:active:bg-neutral-700":
                                    isSelected && !showHighlight,
                                "bg-transparent": isReordering && !showHighlight,
                                "hover:bg-transparent": isReordering && !showHighlight,
                                "active:bg-transparent": isReordering && !showHighlight,
                                "dark:hover:bg-transparent": isReordering && !showHighlight,
                                "dark:active:bg-transparent": isReordering && !showHighlight,
                                "bg-gray-400 dark:bg-neutral-600": showHighlight,
                                "ring-2 ring-blue-400 dark:ring-blue-500": isRevealed,
                            })}
                        >
                            <div
                                ref={setActivatorNodeRef}
                                {...listeners}
                                className={cn(
                                    "cursor-grab active:cursor-grabbing p-0.5 rounded hover:bg-gray-200 flex-shrink-0 dark:hover:bg-neutral-600",
                                    isSelected && "hover:bg-gray-800 dark:hover:bg-neutral-700"
                                )}
                                onClick={(e) => e.stopPropagation()}
                            >
                                <GripVertical className="w-4 h-4" />
                            </div>
                            <div className="flex-1 cursor-pointer overflow-hidden flex items-center gap-2 flex-wrap">
                                {folder.shellScripts.length > 0 ? (
                                    isExpanded ? (
                                        <ChevronDown className="w-4 h-4 flex-shrink-0" />
                                    ) : (
                                        <ChevronRight className="w-4 h-4 flex-shrink-0" />
                                    )
                                ) : (
                                    <div className="w-4 h-4 flex-shrink-0" />
                                )}
                                <Folder className="w-4 h-4 flex-shrink-0" fill="currentColor" />
                                <NameTagDisplay
                                    name={folder.name}
                                    restClassName="whitespace-nowrap overflow-hidden text-ellipsis"
                                />
                                {folder.shellScripts.length > 0 && (
                                    <span className="text-xs text-gray-500 dark:text-gray-400">
                                        ({folder.shellScripts.length})
                                    </span>
                                )}
                            </div>
                        </div>
                </ScriptFolderContextMenu>

                {/* Scripts list - shown when expanded */}
                {isExpanded && folder.shellScripts.length > 0 && (
                    <SortableContext
                        items={folder.shellScripts.map((s) => s.id || 0)}
                        strategy={verticalListSortingStrategy}
                    >
                        <div className="ml-12 mt-2 space-y-2">
                            {folder.shellScripts.map((script) => (
                                <SortableScriptItem
                                    key={script.id}
                                    script={script}
                                    parentFolderId={folder.id}
                                />
                            ))}
                        </div>
                    </SortableContext>
                )}
            </div>

        </>
    );
}
