import { useCallback, useEffect, useRef } from "react";
import { listen } from "@tauri-apps/api/event";
import { getCurrentWindow } from "@tauri-apps/api/window";
import { historyShortcut, isEditableShortcutTarget } from "@/lib/historyShortcut";
import { ALL_TAG_TYPES, baseApi } from "@/store/api/baseApi";
import { historyApi, type HistoryDirection } from "@/store/api/historyApi";
import { useAppDispatch } from "@/store/hooks";

/**
 * One lock for the keyboard and the macOS Edit menu: both can fire for the same
 * chord (the menu item has no accelerator, so AppKit lets the key through, but a
 * fast repeat or a menu click during a slow undo must still apply one step).
 */
let locked = false;

const EVERY_TAG_TYPE = ALL_TAG_TYPES.map((type) => ({ type }));

/**
 * Cmd+Z undoes the latest library change. Cmd+Y and Cmd+Shift+Z redo it.
 *
 * A press that starts in a text field or the Monaco editor is left alone: native
 * text undo/redo owns those. The same hook is mounted in the main window and in
 * every markdown subwindow, and it listens for `history-applied` so a change
 * undone in one window refreshes the caches of the others.
 */
export function useHistoryShortcuts() {
    const dispatch = useAppDispatch();
    const [undoMutation] = historyApi.endpoints.undo.useMutation();
    const [redoMutation] = historyApi.endpoints.redo.useMutation();
    const undoRef = useRef(undoMutation);
    const redoRef = useRef(redoMutation);
    undoRef.current = undoMutation;
    redoRef.current = redoMutation;

    const run = useCallback((direction: HistoryDirection) => {
        if (locked) return;
        locked = true;
        const request = direction === "undo" ? undoRef.current() : redoRef.current();
        void request
            .unwrap()
            .catch((cause: unknown) => {
                // 409 = nothing left on the stack; that is a quiet no-op.
                const status =
                    cause && typeof cause === "object" && "status" in cause
                        ? (cause as { status?: number }).status
                        : undefined;
                if (status === 409) return;
                console.error(`[history] ${direction} failed`, cause);
            })
            .finally(() => {
                locked = false;
            });
    }, []);

    const undo = useCallback(() => run("undo"), [run]);
    const redo = useCallback(() => run("redo"), [run]);

    // Cmd+Z / Cmd+Y / Cmd+Shift+Z, captured before anything else can swallow it.
    useEffect(() => {
        const onKeyDown = (event: KeyboardEvent) => {
            const shortcut = historyShortcut(event);
            if (!shortcut) return;
            if (isEditableShortcutTarget(event.target)) return;
            event.preventDefault();
            event.stopPropagation();
            if (shortcut === "undo") undo();
            else redo();
        };
        window.addEventListener("keydown", onKeyDown, true);
        return () => window.removeEventListener("keydown", onKeyDown, true);
    }, [redo, undo]);

    // Edit -> Undo / Redo from the macOS menu bar.
    useEffect(() => {
        const cleanups: Array<() => void> = [];
        const subscribe = (eventName: string, direction: HistoryDirection) => {
            void listen(eventName, () => {
                // The menu item has no accelerator, so a click while typing in a
                // field must still undo the *text*, exactly like Cmd+Z would.
                if (isEditableShortcutTarget(document.activeElement)) {
                    document.execCommand(direction);
                    return;
                }
                run(direction);
            }).then((unlisten) => cleanups.push(unlisten));
        };
        subscribe("history-undo", "undo");
        subscribe("history-redo", "redo");
        return () => cleanups.forEach((unlisten) => unlisten());
    }, [run]);

    // Another window applied a step: our caches are stale.
    useEffect(() => {
        const unlisten = listen<{ direction: HistoryDirection; label: string; source?: string }>(
            "history-applied",
            ({ payload }) => {
                if (payload.source && payload.source === currentWindowLabel()) return;
                dispatch(baseApi.util.invalidateTags(EVERY_TAG_TYPE));
            }
        );
        return () => {
            void unlisten.then((fn) => fn());
        };
    }, [dispatch]);

    return { undo, redo };
}

/** The Tauri window label, or "" outside the Tauri runtime (`vite preview`). */
function currentWindowLabel(): string {
    try {
        return getCurrentWindow().label;
    } catch {
        return "";
    }
}
