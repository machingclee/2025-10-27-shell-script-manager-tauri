/**
 * "Pin" on something that is already pinned must ask before creating a second
 * pin. The prompt is a dialog mounted once at the app root, so it survives the
 * context menu closing; this tiny module is the channel between the menu item
 * and that dialog.
 */

export type PinConflictRequest = {
    kind: "folder" | "script";
    targetId: number;
    /** Pinned folders the target already sits in (unfiled pins are omitted). */
    workspaces: string[];
};

const PIN_CONFLICT_EVENT = "pinned:pin-conflict";

/** Opens the "already pinned" dialog. */
export function promptPinAgain(request: PinConflictRequest) {
    window.dispatchEvent(
        new CustomEvent<PinConflictRequest>(PIN_CONFLICT_EVENT, { detail: request })
    );
}

/** Subscribes the dialog; returns the unsubscribe function. */
export function onPinConflict(handler: (request: PinConflictRequest) => void): () => void {
    const listener = (event: Event) => {
        handler((event as CustomEvent<PinConflictRequest>).detail);
    };
    window.addEventListener(PIN_CONFLICT_EVENT, listener);
    return () => window.removeEventListener(PIN_CONFLICT_EVENT, listener);
}
