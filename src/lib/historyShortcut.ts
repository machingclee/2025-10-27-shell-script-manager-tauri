/**
 * Library undo and redo, kept apart from the hook so the matching can be tested
 * on its own.
 *
 * Matched on `event.code`, the physical key. Cmd+Z undoes. Cmd+Y and
 * Cmd+Shift+Z redo. Text fields and the markdown editor keep those chords.
 */

export type HistoryShortcut = "undo" | "redo";

export interface ShortcutKey {
    code: string;
    metaKey: boolean;
    ctrlKey: boolean;
    altKey: boolean;
    shiftKey: boolean;
}

/**
 * Which history chord this keystroke is, or null.
 *
 * Option is left alone so this cannot collide with an editor chord.
 */
export function historyShortcut(event: ShortcutKey): HistoryShortcut | null {
    const meta = event.metaKey || event.ctrlKey;
    if (!meta || event.altKey) return null;
    if (event.code === "KeyZ" && !event.shiftKey) return "undo";
    if (event.code === "KeyY" && !event.shiftKey) return "redo";
    if (event.code === "KeyZ" && event.shiftKey) return "redo";
    return null;
}

/**
 * A field or the Monaco editor that is actually on screen.
 *
 * A markdown editor kept mounted but hidden would otherwise swallow Ctrl+Z and
 * undo nothing the user can see. Native text undo/redo must stay native inside
 * these targets — the library stack only owns changes outside them.
 */
export function isEditableShortcutTarget(target: EventTarget | null): boolean {
    if (typeof Element === "undefined") return false;
    if (!(target instanceof Element)) return false;
    const field = target.closest("input, textarea, select, [contenteditable='true'], .monaco-editor");
    if (!field) return false;
    if (field.closest(".is-hidden")) return false;
    if (typeof field.getClientRects === "function" && field.getClientRects().length === 0) return false;
    return true;
}
