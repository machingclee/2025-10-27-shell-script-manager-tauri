import { invoke } from "@tauri-apps/api/core";
import { rootFolderSlice } from "@/store/slices/rootFolderSlice";
import type { AppDispatch } from "@/store/store";

export interface ExecuteScriptWithSpinnerArgs {
    dispatch: AppDispatch;
    scriptId: number;
    command: string;
    showShell: boolean;
    /** Records the run in history; every caller that owns a script id passes it. */
    notifyExecuted?: (args: { scriptId: number }) => unknown;
}

/**
 * Run one stored script while keeping the shared `folder.scripts.executing`
 * spinner state in step with it — the same state every script item reads for
 * its Loader2.
 *
 * The returned promise settles only once the command has been handed to the
 * shell, so a confirmation dialog can stay open (spinner running) and close
 * itself when the run is really done.
 */
export async function executeScriptWithSpinner({
    dispatch,
    scriptId,
    command,
    showShell,
    notifyExecuted,
}: ExecuteScriptWithSpinnerArgs): Promise<void> {
    dispatch(
        rootFolderSlice.actions.setExecutingScript({
            script_id: scriptId,
            loading: true,
        })
    );
    try {
        if (showShell) {
            await invoke("execute_command_in_shell", { command });
        } else {
            await invoke("execute_command", { command });
        }
        if (notifyExecuted) {
            await notifyExecuted({ scriptId });
        }
    } finally {
        dispatch(
            rootFolderSlice.actions.setExecutingScript({
                script_id: scriptId,
                loading: false,
            })
        );
    }
}
