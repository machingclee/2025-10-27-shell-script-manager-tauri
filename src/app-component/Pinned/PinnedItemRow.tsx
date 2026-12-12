import { FileText, Folder, FolderInput, Loader2, Terminal, X } from "lucide-react";
import {
    ContextMenu,
    ContextMenuContent,
    ContextMenuItem,
    ContextMenuLabel,
    ContextMenuRadioGroup,
    ContextMenuRadioItem,
    ContextMenuSeparator,
    ContextMenuSub,
    ContextMenuSubContent,
    ContextMenuSubTrigger,
    ContextMenuTrigger,
} from "@/components/ui/context-menu";
import { useAppSelector } from "@/store/hooks";
import { cn } from "@/lib/utils";
import NameTagDisplay from "@/lib/NameTagDisplay";
import type { PinnedItemResponse, PinnedWorkspaceDTO } from "@/store/api/pinnedItemApi";

const NO_WORKSPACE = "none";

/** Compact [tag] badge for the muted subtitle line. */
const SUBTITLE_BADGE_CLASS =
    "text-[10px] font-semibold px-1 py-0 rounded-sm bg-gray-200 text-gray-700 dark:bg-neutral-600 dark:text-neutral-200 flex-shrink-0";

export function pinnedItemName(item: PinnedItemResponse): string {
    return item.folder?.name ?? item.script?.name ?? "Untitled";
}

export function pinnedItemSubtitle(item: PinnedItemResponse): string {
    return item.folder?.pathLabel ?? item.script?.parentFolderPath ?? "";
}

function PinnedItemIcon({ item }: { item: PinnedItemResponse }) {
    if (item.folder) {
        return <Folder className="h-4 w-4 flex-shrink-0" fill="currentColor" />;
    }
    if (item.script?.isMarkdown) {
        return <FileText className="h-4 w-4 flex-shrink-0 text-blue-500 dark:text-blue-400" />;
    }
    return <Terminal className="h-4 w-4 flex-shrink-0 text-green-500 dark:text-green-400" />;
}

/**
 * One popover row.
 *
 * The click / drag behaviour lives on the sortable wrapper; this component owns
 * the markup, the hover unpin button and the right-click "Organize" submenu that
 * adds or removes the pin from a pinned folder (the membership is many-to-many).
 */
export default function PinnedItemRow({
    item,
    workspaces = [],
    onUnpin,
    onSetWorkspace,
    overlay = false,
    className,
}: {
    item: PinnedItemResponse;
    workspaces?: PinnedWorkspaceDTO[];
    onUnpin?: (item: PinnedItemResponse) => void;
    onSetWorkspace?: (item: PinnedItemResponse, workspaceId: number | null) => void;
    overlay?: boolean;
    className?: string;
}) {
    const executing = useAppSelector((state) => {
        const scriptId = item.script?.id;
        if (scriptId == null) return false;
        return (state.folder.scripts.executing?.[scriptId] ?? { loading: false }).loading;
    });

    const currentWorkspaceId = item.workspace?.pinnedWorkspaceId ?? null;
    const selectWorkspace = (value: string) => {
        const workspaceId = value === NO_WORKSPACE ? null : Number(value);
        if (workspaceId === currentWorkspaceId) return;
        onSetWorkspace?.(item, workspaceId);
    };

    const row = (
        <div
            className={cn(
                "group flex w-full items-center gap-2 rounded-md px-2 py-1.5 text-left transition-colors",
                !overlay &&
                    "cursor-pointer hover:bg-gray-100 active:bg-gray-200 dark:hover:bg-neutral-700 dark:active:bg-neutral-600",
                className
            )}
        >
            <PinnedItemIcon item={item} />
            <div className="min-w-0 flex-1">
                <div className="flex items-center gap-1.5 overflow-hidden text-sm">
                    <NameTagDisplay name={pinnedItemName(item)} restClassName="truncate" />
                </div>
                {pinnedItemSubtitle(item) && (
                    <div className="flex items-center gap-1 overflow-hidden text-xs text-gray-500 dark:text-neutral-400">
                        <NameTagDisplay
                            name={pinnedItemSubtitle(item)}
                            restClassName="truncate"
                            badgeClassName={SUBTITLE_BADGE_CLASS}
                        />
                    </div>
                )}
            </div>
            {executing && <Loader2 className="h-3.5 w-3.5 flex-shrink-0 animate-spin" />}
            {!overlay && onUnpin && (
                <button
                    type="button"
                    aria-label={`Unpin ${pinnedItemName(item)}`}
                    title="Unpin"
                    onPointerDown={(e) => e.stopPropagation()}
                    onClick={(e) => {
                        e.stopPropagation();
                        onUnpin(item);
                    }}
                    className="flex-shrink-0 rounded p-0.5 text-gray-400 opacity-0 transition-opacity hover:text-red-600 focus:opacity-100 group-hover:opacity-100 dark:text-neutral-400 dark:hover:text-red-400"
                >
                    <X className="h-3.5 w-3.5" />
                </button>
            )}
        </div>
    );

    if (overlay) return row;

    return (
        <ContextMenu>
            <ContextMenuTrigger asChild>{row}</ContextMenuTrigger>
            <ContextMenuContent className="w-56 bg-white dark:border-neutral-700 dark:bg-neutral-800">
                <ContextMenuLabel className="truncate text-xs text-gray-500 dark:text-neutral-400">
                    {pinnedItemName(item)}
                </ContextMenuLabel>
                <ContextMenuSeparator className="dark:bg-neutral-700" />
                {workspaces.length > 0 && (
                    <ContextMenuSub>
                        <ContextMenuSubTrigger className="cursor-pointer dark:text-neutral-200 dark:focus:bg-neutral-700">
                            <FolderInput className="mr-2 h-4 w-4" />
                            Move to folder
                        </ContextMenuSubTrigger>
                        <ContextMenuSubContent className="w-48 bg-white dark:border-neutral-700 dark:bg-neutral-800">
                            <ContextMenuRadioGroup
                                value={
                                    currentWorkspaceId == null
                                        ? NO_WORKSPACE
                                        : String(currentWorkspaceId)
                                }
                                onValueChange={selectWorkspace}
                            >
                                <ContextMenuRadioItem
                                    value={NO_WORKSPACE}
                                    className="cursor-pointer dark:text-neutral-200 dark:focus:bg-neutral-700"
                                >
                                    Unfiled
                                </ContextMenuRadioItem>
                                {workspaces.map((workspace) => (
                                    <ContextMenuRadioItem
                                        key={workspace.id}
                                        value={String(workspace.id)}
                                        className="cursor-pointer dark:text-neutral-200 dark:focus:bg-neutral-700"
                                    >
                                        <span className="truncate">{workspace.name}</span>
                                    </ContextMenuRadioItem>
                                ))}
                            </ContextMenuRadioGroup>
                        </ContextMenuSubContent>
                    </ContextMenuSub>
                )}
                <ContextMenuSeparator className="dark:bg-neutral-700" />
                <ContextMenuItem
                    onClick={() => onUnpin?.(item)}
                    className="cursor-pointer text-red-600 focus:text-red-600 dark:text-red-400 dark:focus:bg-neutral-700 dark:focus:text-red-400"
                >
                    <X className="mr-2 h-4 w-4" />
                    Unpin
                </ContextMenuItem>
            </ContextMenuContent>
        </ContextMenu>
    );
}
