import { emit } from "@tauri-apps/api/event";
import { getCurrentWindow } from "@tauri-apps/api/window";
import { toast } from "@/hooks/use-toast";
import { ALL_TAG_TYPES, baseApi } from "./baseApi";

export interface HistoryStatus {
    /** Label of the step that was applied, e.g. "Create script". */
    label: string;
    canUndo: boolean;
    canRedo: boolean;
}

export type HistoryDirection = "undo" | "redo";

/**
 * Every tag type, stale.
 *
 * A step can be about any row and cannot say which: the stack keeps the command
 * that replays it, not a description of what it touched. Invalidating the
 * collection tags alone would miss the single-entity tags — an open markdown
 * document (`Script[id]`), a `[script:<id>]` card, a pin — so mark the lot and
 * let each subscriber refetch. It is a local backend.
 */
const EVERY_TAG_TYPE = ALL_TAG_TYPES.map((type) => ({ type }));

/** Tell the other windows (main + markdown subwindows) to refresh their caches. */
async function broadcastApplied(direction: HistoryDirection, label: string): Promise<void> {
    try {
        await emit("history-applied", { direction, label, source: currentWindowLabel() });
    } catch (cause) {
        // Not running inside Tauri (plain `vite preview`): nothing to broadcast.
        console.error("[history] Could not emit history-applied", cause);
    }
}

function currentWindowLabel(): string {
    try {
        return getCurrentWindow().label;
    } catch {
        return "";
    }
}

/**
 * `POST /history/undo` and `POST /history/redo`.
 *
 * An empty stack is a 409; `silentStatuses` keeps that from popping an error
 * toast, and the shortcut treats it as a quiet no-op.
 */
export const historyApi = baseApi.injectEndpoints({
    endpoints: (builder) => ({
        undo: builder.mutation<HistoryStatus, void>({
            query: () => ({
                url: "/history/undo",
                method: "POST" as const,
                silentStatuses: [409],
            }),
            invalidatesTags: EVERY_TAG_TYPE,
            async onQueryStarted(_arg, { queryFulfilled }) {
                try {
                    const { data } = await queryFulfilled;
                    void broadcastApplied("undo", data.label);
                    toast({ title: `Undid: ${data.label}` });
                } catch {
                    // 409 (nothing to undo) or a network error: stay quiet.
                }
            },
        }),
        redo: builder.mutation<HistoryStatus, void>({
            query: () => ({
                url: "/history/redo",
                method: "POST" as const,
                silentStatuses: [409],
            }),
            invalidatesTags: EVERY_TAG_TYPE,
            async onQueryStarted(_arg, { queryFulfilled }) {
                try {
                    const { data } = await queryFulfilled;
                    void broadcastApplied("redo", data.label);
                    toast({ title: `Redid: ${data.label}` });
                } catch {
                    // 409 (nothing to redo) or a network error: stay quiet.
                }
            },
        }),
        historyStatus: builder.query<HistoryStatus, void>({
            query: () => ({ url: "/history/status" }),
        }),
    }),
});

export const { useUndoMutation, useRedoMutation, useHistoryStatusQuery } = historyApi;
