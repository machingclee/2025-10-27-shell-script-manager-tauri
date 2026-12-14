import type React from "react";
import { FileText, Folder, FolderOpen, Loader2, Terminal, X } from "lucide-react";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import { cn } from "@/lib/utils";
import NameTagDisplay from "@/lib/NameTagDisplay";
import { ContextMenuItem } from "@/components/ui/context-menu";
import { appStateApi } from "@/store/api/appStateApi";
import { scriptApi } from "@/store/api/scriptApi";
import { folderApi } from "@/store/api/folderApi";
import { rootFolderSlice } from "@/store/slices/rootFolderSlice";
import { HOME_TAB_ID, setActiveTab, setOpenPopover } from "@/store/slices/appSlice";
import ScriptItem from "../ScriptsColumn/ScriptItem";
import MarkdownItem from "../ScriptsColumn/MarkdownItem";
import ScriptFolderContextMenu from "../ScriptsColumn/ScriptFolderContextMenu";
import type { PinnedItemResponse } from "@/store/api/pinnedItemApi";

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
 * "Go to root folder" entry for pinned rows, matching the one on a script
 * execution history row. It also leaves the popover and switches to Home, where
 * the folder tree lives.
 */
function PinnedGoToRootFolderItem({ rootFolderId }: { rootFolderId: number | null }) {
    const dispatch = useAppDispatch();
    const [updateAppState] = appStateApi.endpoints.updateAppState.useMutation();
    const { data: appState } = appStateApi.endpoints.getAppState.useQueryState();

    return (
        <ContextMenuItem
            onClick={() => {
                if (rootFolderId == null) return;
                dispatch(rootFolderSlice.actions.setSelectedRootFolderId(rootFolderId));
                if (appState) {
                    updateAppState({ ...appState, lastOpenedFolderId: rootFolderId });
                }
                dispatch(setActiveTab(HOME_TAB_ID));
                dispatch(setOpenPopover(null));
            }}
            disabled={rootFolderId == null}
            className="cursor-pointer hover:bg-gray-100 dark:hover:bg-neutral-700"
        >
            <FolderOpen className="w-4 h-4 mr-2" />
            Go to root folder
        </ContextMenuItem>
    );
}

/**
 * A pinned script gets the same context menu as its card in the main app.
 * The card component owns the menu and its dialogs; the pinned row is only the
 * trigger. Delete, Duplicate and Pin are omitted. Until the full script has
 * loaded the plain row is shown.
 *
 * The script comes from `getScriptById`, whose response must embed
 * `assignedTags`: the "Tag Assignment" dialog starts from that list, so a
 * detail without tags would open with every tag unchecked and never remove one.
 */
function PinnedScriptMenu({ item, row }: { item: PinnedItemResponse; row: React.ReactElement }) {
    const scriptId = item.script!.id;
    const { data: script } = scriptApi.endpoints.getScriptById.useQuery(scriptId);
    if (!script) return row;
    const parentFolderId = item.script!.parentFolderId ?? 0;
    const goToRootFolder = (
        <PinnedGoToRootFolderItem rootFolderId={item.script!.rootFolderId} />
    );
    if (script.isMarkdown) {
        return (
            <MarkdownItem
                script={script}
                parentFolderId={parentFolderId}
                triggerOverride={row}
                extraMenuItems={goToRootFolder}
                hideDelete
                hideDuplicate
                hidePin
            />
        );
    }
    return (
        <ScriptItem
            script={script}
            parentFolderId={parentFolderId}
            triggerOverride={row}
            extraMenuItems={goToRootFolder}
            hideDelete
            hideDuplicate
            hidePin
        />
    );
}

/**
 * A pinned folder gets the same context menu as the script folder it points at,
 * without Delete or Pin. Until the folder has loaded the plain row is shown.
 */
function PinnedFolderMenu({ item, row }: { item: PinnedItemResponse; row: React.ReactElement }) {
    const folderId = item.folder!.id;
    const { data: folder } = folderApi.endpoints.getFolderById.useQuery(folderId);
    if (!folder) return row;
    return (
        <ScriptFolderContextMenu
            folder={folder}
            extraMenuItems={
                <PinnedGoToRootFolderItem rootFolderId={item.folder!.rootFolderId} />
            }
            hideDelete
            hidePin
        >
            {row}
        </ScriptFolderContextMenu>
    );
}

/**
 * One popover row.
 *
 * The click / drag behaviour lives on the sortable wrapper; this component owns
 * the markup and the hover unpin button. The right-click menu is the same one
 * the source script or folder uses, without Delete, Duplicate or Pin.
 */
export default function PinnedItemRow({
    item,
    onUnpin,
    overlay = false,
    className,
}: {
    item: PinnedItemResponse;
    onUnpin?: (item: PinnedItemResponse) => void;
    overlay?: boolean;
    className?: string;
}) {
    const executing = useAppSelector((state) => {
        const scriptId = item.script?.id;
        if (scriptId == null) return false;
        return (state.folder.scripts.executing?.[scriptId] ?? { loading: false }).loading;
    });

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
                    <NameTagDisplay
                        name={pinnedItemName(item)}
                        restClassName="truncate"
                        parseLatex={Boolean(item.script?.isMarkdown)}
                    />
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
    if (item.folder) return <PinnedFolderMenu item={item} row={row} />;
    if (item.script) return <PinnedScriptMenu item={item} row={row} />;
    return row;
}
