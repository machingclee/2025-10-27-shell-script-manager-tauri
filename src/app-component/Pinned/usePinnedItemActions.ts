import { useCallback, useRef } from "react";
import { emit } from "@tauri-apps/api/event";
import { useAppDispatch } from "@/store/hooks";
import { appStateApi } from "@/store/api/appStateApi";
import { scriptApi } from "@/store/api/scriptApi";
import { rootFolderSlice } from "@/store/slices/rootFolderSlice";
import { HOME_TAB_ID, setActiveTab, setOpenPopover } from "@/store/slices/appSlice";
import { executeScriptWithSpinner } from "@/lib/runScriptWithSpinner";
import type { PinnedItemResponse } from "@/store/api/pinnedItemApi";

/**
 * What a click on a pinned row does:
 *
 * - folder → select its root folder, reveal the subfolder chain, close the popover
 * - markdown → open the document tab, close the popover
 * - shell script → run it immediately (no confirmation), keep the popover open so
 *   the row's spinner stays visible
 */
export function usePinnedItemActions() {
    const dispatch = useAppDispatch();
    const [updateAppState] = appStateApi.endpoints.updateAppState.useMutation();
    const [notifyScriptExecuted] = scriptApi.endpoints.notifyScriptExecuted.useMutation();
    const { data: appState } = appStateApi.endpoints.getAppState.useQueryState();
    const revealTimerRef = useRef<number | null>(null);

    const activate = useCallback(
        async (item: PinnedItemResponse) => {
            const folder = item.folder;
            if (folder) {
                dispatch(rootFolderSlice.actions.setSelectedRootFolderId(folder.rootFolderId));
                if (appState) {
                    updateAppState({ ...appState, lastOpenedFolderId: folder.rootFolderId });
                }
                // The folder tree only lives on the Home tab.
                dispatch(setActiveTab(HOME_TAB_ID));
                if (folder.folderPath.length > 1) {
                    dispatch(rootFolderSlice.actions.setRevealFolderPath(folder.folderPath));
                    // Safety net: the deepest folder normally clears this itself, but
                    // a path deeper than the tree actually renders would linger.
                    if (revealTimerRef.current != null) {
                        window.clearTimeout(revealTimerRef.current);
                    }
                    revealTimerRef.current = window.setTimeout(() => {
                        revealTimerRef.current = null;
                        dispatch(rootFolderSlice.actions.clearRevealFolderPath());
                    }, 1500);
                }
                dispatch(setOpenPopover(null));
                return;
            }

            const script = item.script;
            if (!script) return;

            if (script.isMarkdown) {
                await emit("open-markdown-reference", {
                    scriptId: script.id,
                    scriptName: script.name,
                });
                dispatch(setOpenPopover(null));
                return;
            }

            await executeScriptWithSpinner({
                dispatch,
                scriptId: script.id,
                command: script.command,
                showShell: script.showShell,
                notifyExecuted: (args) => notifyScriptExecuted(args),
            });
        },
        [dispatch, appState, updateAppState, notifyScriptExecuted]
    );

    return { activate };
}
