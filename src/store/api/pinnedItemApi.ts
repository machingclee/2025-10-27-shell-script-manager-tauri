import type { RootState } from "../store";
import { baseApi } from "./baseApi";
import {
    isPinInScope,
    pinOrdering,
    pinsInScope,
    placePinInScope,
    reindexPinScope,
    removePinFromScope,
} from "@/lib/pinnedItemsOrder";

export type PinnedItemType = "FOLDER" | "SHELL_SCRIPT";

export type PinnedFolderInfo = {
    id: number;
    name: string;
    /** Top-most ancestor (self when the folder is a root folder). */
    rootFolderId: number;
    /** Ancestor ids root → self (inclusive), used to reveal the folder tree. */
    folderPath: number[];
    /** "Root / Sub / Self" subtitle. */
    pathLabel: string;
};

export type PinnedScriptInfo = {
    id: number;
    name: string;
    command: string;
    showShell: boolean;
    isMarkdown: boolean;
    parentFolderId: number | null;
    rootFolderId: number | null;
    /** "Root / Sub" subtitle. */
    parentFolderPath: string;
};

/** One membership: the group a pin sits in, and its position inside it. */
export type PinnedItemWorkspaceRef = {
    pinnedWorkspaceId: number;
    ordering: number;
};

export type PinnedItemResponse = {
    id: number;
    itemType: PinnedItemType;
    /** Order among pins that belong to no pinned folder. */
    ordering: number;
    /** The single group this pin is filed into; null means unfiled. */
    workspace: PinnedItemWorkspaceRef | null;
    folder: PinnedFolderInfo | null;
    script: PinnedScriptInfo | null;
};

/** A user-created group of pins (rendered as a folder section in the popover). */
export type PinnedWorkspaceDTO = {
    id: number;
    name: string;
    ordering: number;
    createdAt?: number | null;
    createdAtHk?: string | null;
};

export type ReorderPinnedItemsArgs = {
    fromIndex: number;
    toIndex: number;
    /** null (or omitted) reorders the unfiled pins. */
    pinnedWorkspaceId?: number | null;
};

/** Effective position of a pin inside one scope (unfiled or a pinned workspace). */
export function pinnedItemOrdering(
    item: PinnedItemResponse,
    pinnedWorkspaceId: number | null
): number {
    return pinOrdering(item, pinnedWorkspaceId);
}

export function isPinnedItemInWorkspace(
    item: PinnedItemResponse,
    pinnedWorkspaceId: number | null
): boolean {
    return isPinInScope(item, pinnedWorkspaceId);
}

/** All pins of one scope (unfiled when `scope` is null), in display order. */
export function pinnedItemsInScope(
    items: PinnedItemResponse[],
    scope: number | null
): PinnedItemResponse[] {
    return pinsInScope(items, scope);
}

/** Stable key for a drag scope: the unfiled list or one pinned workspace. */
export function pinnedScopeKey(scope: number | null): string {
    return scope == null ? "unfiled" : `ws-${scope}`;
}

/** Sortable id of a pinned folder among its sibling folders. */
export function pinnedWorkspaceSortableId(workspaceId: number): string {
    return `pinned-workspace:${workspaceId}`;
}

/** Droppable id of a scope (the group surface a pin can be dropped onto). */
export function pinnedScopeDroppableId(scope: number | null): string {
    return `pinned-scope:${pinnedScopeKey(scope)}`;
}

/**
 * A resolved drop position: which scope, and the insertion point inside it.
 * `index` is relative to that scope's list **without** the dragged pin (0..length
 * of the remaining rows), which is also what the backend expects.
 */
export type PinnedDropTarget = {
    scope: number | null;
    index: number;
};

export type MovePinnedItemArgs = {
    pinnedItemId: number;
    fromWorkspaceId: number | null;
    toWorkspaceId: number | null;
    insertIndex: number;
};

export const pinnedItemApi = baseApi.injectEndpoints({
    endpoints: (builder) => ({
        getAllPinnedItems: builder.query<PinnedItemResponse[], void>({
            query: () => ({ url: "/pinned-items", method: "GET" }),
            providesTags: ["PinnedItem"],
        }),
        pinFolder: builder.mutation<PinnedItemResponse, { folderId: number }>({
            query: (body) => ({ url: "/pinned-items/folders", method: "POST", body }),
            invalidatesTags: ["PinnedItem"],
        }),
        pinScript: builder.mutation<PinnedItemResponse, { scriptId: number }>({
            query: (body) => ({ url: "/pinned-items/scripts", method: "POST", body }),
            // The history payload carries the pin state of each script.
            invalidatesTags: ["PinnedItem", "ScriptHistory"],
        }),
        unpinItem: builder.mutation<void, number>({
            query: (id) => ({ url: `/pinned-items/${id}`, method: "DELETE" }),
            // No PinnedItem invalidation: this patch is the update, and it is
            // undone if the delete fails. Undo/redo and the other window replay
            // their own full-tag invalidation.
            invalidatesTags: ["ScriptHistory"],
            onQueryStarted: async (id, { dispatch, getState, queryFulfilled }) => {
                const cachedArgs = pinnedItemApi.util.selectCachedArgsForQuery(
                    getState() as RootState,
                    "getAllPinnedItems"
                );
                const queryArgs = cachedArgs.length > 0 ? cachedArgs : [undefined];
                const patches = queryArgs.map((queryArg) =>
                    dispatch(
                        pinnedItemApi.util.updateQueryData(
                            "getAllPinnedItems",
                            queryArg,
                            (draft) => {
                                removePinFromScope(draft, id);
                            }
                        )
                    )
                );
                try {
                    await queryFulfilled;
                } catch {
                    patches.forEach((patch) => patch.undo());
                }
            },
        }),
        reorderPinnedItems: builder.mutation<void, ReorderPinnedItemsArgs>({
            query: ({ fromIndex, toIndex, pinnedWorkspaceId }) => ({
                url: "/pinned-items/reorder",
                method: "PATCH",
                body: { fromIndex, toIndex, pinnedWorkspaceId: pinnedWorkspaceId ?? null },
            }),
            onQueryStarted: async (
                { fromIndex, toIndex, pinnedWorkspaceId },
                { dispatch, getState, queryFulfilled }
            ) => {
                const scope = pinnedWorkspaceId ?? null;
                const cachedArgs = pinnedItemApi.util.selectCachedArgsForQuery(
                    getState() as RootState,
                    "getAllPinnedItems"
                );
                const queryArgs = cachedArgs.length > 0 ? cachedArgs : [undefined];
                const patches = queryArgs.map((queryArg) =>
                    dispatch(
                        pinnedItemApi.util.updateQueryData(
                            "getAllPinnedItems",
                            queryArg,
                            (draft) => {
                                // Only the dragged surface moves; every other group
                                // keeps its own order.
                                const scoped = draft
                                    .filter((item) => isPinnedItemInWorkspace(item, scope))
                                    .sort(
                                        (a, b) =>
                                            pinnedItemOrdering(a, scope) -
                                            pinnedItemOrdering(b, scope)
                                    );
                                if (
                                    fromIndex < 0 ||
                                    fromIndex >= scoped.length ||
                                    toIndex < 0 ||
                                    toIndex >= scoped.length
                                ) {
                                    return;
                                }
                                const [moved] = scoped.splice(fromIndex, 1);
                                if (!moved) return;
                                scoped.splice(toIndex, 0, moved);
                                scoped.forEach((item, index) => {
                                    if (scope == null) {
                                        item.ordering = index;
                                        return;
                                    }
                                    if (item.workspace?.pinnedWorkspaceId === scope) {
                                        item.workspace.ordering = index;
                                    }
                                });
                            }
                        )
                    )
                );
                try {
                    await queryFulfilled;
                } catch {
                    patches.forEach((patch) => patch.undo());
                }
            },
        }),
        movePinnedItem: builder.mutation<void, MovePinnedItemArgs>({
            query: ({ pinnedItemId, fromWorkspaceId, toWorkspaceId, insertIndex }) => ({
                url: `/pinned-items/${pinnedItemId}/placement`,
                method: "PUT",
                body: { fromWorkspaceId, toWorkspaceId, insertIndex },
            }),
            // The patch below is the update; invalidating PinnedItem would refetch
            // and re-render the whole list right after the drop, re-laying it out.
            invalidatesTags: ["ScriptHistory"],
            onQueryStarted: async (
                { pinnedItemId, fromWorkspaceId, toWorkspaceId, insertIndex },
                { dispatch, getState, queryFulfilled }
            ) => {
                const fromScope = fromWorkspaceId ?? null;
                const toScope = toWorkspaceId ?? null;
                const cachedArgs = pinnedItemApi.util.selectCachedArgsForQuery(
                    getState() as RootState,
                    "getAllPinnedItems"
                );
                const queryArgs = cachedArgs.length > 0 ? cachedArgs : [undefined];
                const patches = queryArgs.map((queryArg) =>
                    dispatch(
                        pinnedItemApi.util.updateQueryData(
                            "getAllPinnedItems",
                            queryArg,
                            (draft) => {
                                placePinInScope(draft, pinnedItemId, toScope, insertIndex);
                                // The group the pin left keeps contiguous positions.
                                if (fromScope != null && fromScope !== toScope) {
                                    reindexPinScope(draft, fromScope);
                                }
                            }
                        )
                    )
                );
                try {
                    await queryFulfilled;
                } catch {
                    patches.forEach((patch) => patch.undo());
                }
            },
        }),
        setPinnedItemWorkspace: builder.mutation<
            void,
            { pinnedItemId: number; pinnedWorkspaceId: number | null }
        >({
            query: ({ pinnedItemId, pinnedWorkspaceId }) => ({
                url: `/pinned-items/${pinnedItemId}/workspace`,
                method: "PUT",
                body: { pinnedWorkspaceId },
            }),
            invalidatesTags: ["ScriptHistory"],
            onQueryStarted: async (
                { pinnedItemId, pinnedWorkspaceId },
                { dispatch, getState, queryFulfilled }
            ) => {
                const toScope = pinnedWorkspaceId ?? null;
                const cachedArgs = pinnedItemApi.util.selectCachedArgsForQuery(
                    getState() as RootState,
                    "getAllPinnedItems"
                );
                const queryArgs = cachedArgs.length > 0 ? cachedArgs : [undefined];
                const patches = queryArgs.map((queryArg) =>
                    dispatch(
                        pinnedItemApi.util.updateQueryData(
                            "getAllPinnedItems",
                            queryArg,
                            (draft) => {
                                // The handler appends to the end of the target group.
                                placePinInScope(
                                    draft,
                                    pinnedItemId,
                                    toScope,
                                    Number.MAX_SAFE_INTEGER
                                );
                            }
                        )
                    )
                );
                try {
                    await queryFulfilled;
                } catch {
                    patches.forEach((patch) => patch.undo());
                }
            },
        }),

        // ------------------------------------------------------------------
        // Pinned workspaces (the groups)
        // ------------------------------------------------------------------
        getAllPinnedWorkspaces: builder.query<PinnedWorkspaceDTO[], void>({
            query: () => ({ url: "/pinned-workspaces", method: "GET" }),
            providesTags: ["PinnedWorkspace"],
        }),
        createPinnedWorkspace: builder.mutation<PinnedWorkspaceDTO, { name: string }>({
            query: (body) => ({ url: "/pinned-workspaces", method: "POST", body }),
            invalidatesTags: ["PinnedWorkspace"],
        }),
        updatePinnedWorkspace: builder.mutation<PinnedWorkspaceDTO, { id: number; name: string }>({
            query: ({ id, name }) => ({
                url: `/pinned-workspaces/${id}`,
                method: "PUT",
                body: { name },
            }),
            invalidatesTags: ["PinnedWorkspace", "ScriptHistory"],
        }),
        deletePinnedWorkspace: builder.mutation<void, number>({
            query: (id) => ({ url: `/pinned-workspaces/${id}`, method: "DELETE" }),
            // The pins survive and become unfiled, so the item list changes too.
            invalidatesTags: ["PinnedWorkspace", "PinnedItem", "ScriptHistory"],
        }),
        reorderPinnedWorkspaces: builder.mutation<void, { fromIndex: number; toIndex: number }>({
            query: (body) => ({ url: "/pinned-workspaces/reorder", method: "PATCH", body }),
            onQueryStarted: async (
                { fromIndex, toIndex },
                { dispatch, getState, queryFulfilled }
            ) => {
                const cachedArgs = pinnedItemApi.util.selectCachedArgsForQuery(
                    getState() as RootState,
                    "getAllPinnedWorkspaces"
                );
                const queryArgs = cachedArgs.length > 0 ? cachedArgs : [undefined];
                const patches = queryArgs.map((queryArg) =>
                    dispatch(
                        pinnedItemApi.util.updateQueryData(
                            "getAllPinnedWorkspaces",
                            queryArg,
                            (draft) => {
                                if (
                                    fromIndex < 0 ||
                                    fromIndex >= draft.length ||
                                    toIndex < 0 ||
                                    toIndex >= draft.length
                                ) {
                                    return;
                                }
                                const [moved] = draft.splice(fromIndex, 1);
                                if (!moved) return;
                                draft.splice(toIndex, 0, moved);
                                draft.forEach((workspace, index) => {
                                    workspace.ordering = index;
                                });
                            }
                        )
                    )
                );
                try {
                    await queryFulfilled;
                } catch {
                    patches.forEach((patch) => patch.undo());
                }
            },
        }),
    }),
});
