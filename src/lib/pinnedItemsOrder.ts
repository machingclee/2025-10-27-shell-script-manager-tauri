/**
 * Pure cache-patch helpers for the pinned list, kept free of RTK imports so they
 * can be exercised directly.
 *
 * A pin is filed into at most one pinned folder (1:1 membership), so "moving" it
 * means: remove it from the old group's list, insert it into the target list at
 * the drop index, and re-index the target. These mirror
 * `MovePinnedItemHandler` / `SetPinnedItemWorkspaceHandler`.
 */

export type PinScopeRef = {
    pinnedWorkspaceId: number;
    ordering: number;
};

/** The minimal shape of `PinnedItemResponse` these helpers touch. */
export type OrderablePin = {
    id: number;
    /** Order among unfiled pins. */
    ordering: number;
    /** The single group this pin is filed into; null = unfiled. */
    workspace: PinScopeRef | null;
};

export function isPinInScope(pin: OrderablePin, scope: number | null): boolean {
    if (scope == null) return pin.workspace == null;
    return pin.workspace?.pinnedWorkspaceId === scope;
}

export function pinOrdering(pin: OrderablePin, scope: number | null): number {
    if (scope == null) return pin.ordering;
    return pin.workspace?.pinnedWorkspaceId === scope
        ? pin.workspace.ordering
        : Number.MAX_SAFE_INTEGER;
}

/** The pins of one scope in display order (unfiled when `scope` is null). */
export function pinsInScope<T extends OrderablePin>(pins: T[], scope: number | null): T[] {
    return pins
        .filter((pin) => isPinInScope(pin, scope))
        .sort((a, b) => pinOrdering(a, scope) - pinOrdering(b, scope));
}

/**
 * Files [pinnedItemId] into [toScope] at [insertIndex] (0..length), re-indexing
 * that scope. Works on an Immer draft as well as on plain arrays.
 */
export function placePinInScope<T extends OrderablePin>(
    pins: T[],
    pinnedItemId: number,
    toScope: number | null,
    insertIndex: number
): boolean {
    const moved = pins.find((pin) => pin.id === pinnedItemId);
    if (!moved) return false;

    const target = pinsInScope(pins, toScope).filter((pin) => pin.id !== pinnedItemId);
    const index = Math.max(0, Math.min(insertIndex, target.length));

    if (toScope == null) {
        moved.workspace = null;
    } else {
        moved.workspace = { pinnedWorkspaceId: toScope, ordering: index };
    }

    target.splice(index, 0, moved);
    target.forEach((pin, position) => {
        if (toScope == null) {
            pin.ordering = position;
            return;
        }
        if (pin.workspace?.pinnedWorkspaceId === toScope) pin.workspace.ordering = position;
    });
    return true;
}

/** Closes the ordering holes left behind in a scope after a pin left it. */
export function reindexPinScope<T extends OrderablePin>(pins: T[], scope: number | null): void {
    pinsInScope(pins, scope).forEach((pin, position) => {
        if (scope == null) {
            pin.ordering = position;
            return;
        }
        if (pin.workspace?.pinnedWorkspaceId === scope) pin.workspace.ordering = position;
    });
}

/**
 * Removes a pin from the list and closes the ordering holes in the scope it was
 * in. Mirrors `UnpinItemHandler` (delete row, re-index the remaining pins).
 */
export function removePinFromScope<T extends OrderablePin>(
    pins: T[],
    pinnedItemId: number
): boolean {
    const index = pins.findIndex((pin) => pin.id === pinnedItemId);
    if (index === -1) return false;

    const scope = pins[index].workspace?.pinnedWorkspaceId ?? null;
    pins.splice(index, 1);
    reindexPinScope(pins, scope);
    return true;
}
