import {
    CreateScriptRequest,
    HistoricalShellScriptResponse,
    ScriptsFolderResponse,
    ScriptsWithTotal,
    SearchScriptRequest,
    ShellScriptDTO,
    ShellScriptResponse,
} from "@/types/dto";
import { baseApi } from "./baseApi";
import { folderApi } from "./folderApi";
import { forceCloseTab } from "../slices/appSlice";

const getSubfolder = (
    folderResponse: ScriptsFolderResponse,
    folderId: number
): ScriptsFolderResponse | null => {
    // First check if the current folder is the target
    if (folderResponse.id === folderId) {
        return folderResponse;
    }

    // Then search in subfolders
    const targetFolder = folderResponse.subfolders.find((subfolder) => subfolder.id === folderId);
    if (targetFolder) {
        return targetFolder;
    }

    // Recursively search in nested subfolders
    for (const subfolder of folderResponse.subfolders) {
        const result = getSubfolder(subfolder, folderId);
        if (result) {
            return result;
        }
    }
    return null;
};

export const scriptApi = baseApi.injectEndpoints({
    endpoints: (builder) => ({
        getScriptById: builder.query<ShellScriptDTO, number | undefined>({
            query: (id) => ({
                url: `/scripts/${id}`,
                method: "GET",
            }),
            providesTags: (_result, _error, id) => [{ type: "Script", id }],
        }),
        duplicateScript: builder.mutation<ShellScriptResponse, { scriptId: number }>({
            query: ({ scriptId }) => ({
                url: `/scripts/${scriptId}/duplicate`,
                method: "POST",
            }),
            invalidatesTags: ["FolderContent", "Folder"],
        }),
        createScript: builder.mutation<ShellScriptResponse, CreateScriptRequest>({
            query: (request) => ({
                url: "/scripts",
                method: "POST",
                body: request,
            }),

            invalidatesTags: ["FolderContent", "Folder"],
        }),
        createMarkdownScript: builder.mutation<ShellScriptResponse, CreateScriptRequest>({
            query: (request) => ({
                url: "/scripts/markdowns",
                method: "POST",
                body: request,
            }),
            invalidatesTags: ["FolderContent", "Folder"],
        }),
        moveScriptIntoFolder: builder.mutation<
            ShellScriptDTO,
            { scriptId: number; folderId: number; rootFolderId: number }
        >({
            query: ({ scriptId, folderId }) => ({
                url: `/scripts/${scriptId}/folder/${folderId}/move`,
                method: "PUT",
            }),
            onQueryStarted: async (
                { scriptId, folderId, rootFolderId },
                { dispatch, queryFulfilled }
            ) => {
                const patchResult = dispatch(
                    folderApi.util.updateQueryData("getFolderById", rootFolderId, (draft) => {
                        // Helper to find script recursively
                        const findAndRemoveScript = (
                            folder: ScriptsFolderResponse
                        ): ShellScriptResponse | null => {
                            const scriptIndex = folder.shellScripts.findIndex(
                                (s) => s.id === scriptId
                            );
                            if (scriptIndex !== -1) {
                                const [removed] = folder.shellScripts.splice(scriptIndex, 1);
                                return removed;
                            }
                            for (const subfolder of folder.subfolders) {
                                const found = findAndRemoveScript(subfolder);
                                if (found) return found;
                            }
                            return null;
                        };

                        // Find and remove script from its current location
                        const script = findAndRemoveScript(draft);
                        if (!script) {
                            return;
                        }

                        // Find destination folder and add script to it
                        const destinationFolder = getSubfolder(draft, folderId);
                        if (!destinationFolder) {
                            return;
                        }

                        // Update script properties and add to destination
                        script.parentFolderId = folderId;
                        script.ordering = 0;
                        destinationFolder.shellScripts.unshift(script);
                    })
                );
                try {
                    await queryFulfilled;
                } catch {
                    patchResult.undo();
                }
            },
            invalidatesTags: ["FolderContent", "ScriptHistory", "PinnedItem"],
        }),
        updateScript: builder.mutation<ShellScriptDTO, ShellScriptDTO>({
            query: (request) => ({
                url: `/scripts/${request.id}`,
                method: "PUT",
                body: request,
            }),
            invalidatesTags: (_result, _error, { id }) => [
                { type: "Script", id },
                "Script",
                "FolderContent",
                "ScriptHistory",
                "SearchResults",
                "PinnedItem",
            ],
        }),
        updateMarkdownScript: builder.mutation<ShellScriptDTO, ShellScriptDTO>({
            query: (request) => ({
                url: `/scripts/markdowns/${request.id}`,
                method: "PUT",
                body: request,
            }),
            invalidatesTags: (_result, _error, { id }) => [
                { type: "Script", id },
                "Script",
                "FolderContent",
                "ScriptHistory",
                "SearchResults",
                "PinnedItem",
            ],
        }),
        deleteScript: builder.mutation<
            void,
            { id: number; folderId: number; confirmPinnedDeletion?: boolean }
        >({
            query: ({ id, folderId, confirmPinnedDeletion }) => ({
                url: `/scripts/${id}?folderId=${folderId}&confirmPinnedDeletion=${confirmPinnedDeletion === true}`,
                method: "DELETE",
                // 428 means the script is pinned. The caller shows a dialog
                // instead of a destructive toast.
                silentStatuses: [428],
            }),
            invalidatesTags: [
                { type: "FolderContent" },
                "ScriptHistory",
                "SearchResults",
                "PinnedItem",
            ],
            async onQueryStarted({ id, folderId }, { dispatch, queryFulfilled }) {
                // Optimistically update the cache
                const patchResult = dispatch(
                    folderApi.util.updateQueryData("getFolderById", folderId, (draft) => {
                        const folder = getSubfolder(draft, folderId);
                        if (!folder) {
                            return;
                        }
                        const index = folder.shellScripts.findIndex((s) => s.id === id);
                        if (index !== -1) {
                            folder.shellScripts.splice(index, 1);
                        }
                    })
                );

                try {
                    await queryFulfilled;
                    // Close any open tab for the deleted script (also prevents any subscribed
                    // getScriptById query from refetching a now-deleted script)
                    dispatch(forceCloseTab(id));
                } catch {
                    // Rollback on error
                    patchResult.undo();
                }
            },
        }),

        reorderScripts: builder.mutation<
            void,
            { folderId: number; fromIndex: number; toIndex: number; rootFolderId?: number }
        >({
            query: ({ folderId, fromIndex, toIndex }) => ({
                url: "/scripts/reorder",
                method: "POST",
                body: { folderId, fromIndex, toIndex },
            }),
            async onQueryStarted(
                { folderId, fromIndex, toIndex, rootFolderId: rootFolderId },
                { dispatch, queryFulfilled }
            ) {
                const action = dispatch(
                    folderApi.util.updateQueryData("getFolderById", rootFolderId || 0, (draft) => {
                        const folder = getSubfolder(draft, folderId);
                        if (!folder) {
                            return;
                        }
                        const [movedItem] = folder.shellScripts.splice(fromIndex, 1);
                        folder.shellScripts.splice(toIndex, 0, movedItem);
                    })
                );
                try {
                    await queryFulfilled;
                } catch {
                    action.undo();
                }
            },
            // Removed invalidatesTags - optimistic update handles the UI update
        }),
        getScriptHistories: builder.query<HistoricalShellScriptResponse[], void>({
            query: () => ({
                url: `/scripts/history`,
                method: "GET",
            }),
            providesTags: ["ScriptHistory"],
        }),
        searchScript: builder.query<ScriptsWithTotal, SearchScriptRequest>({
            query: (request) => ({
                url: "/scripts/search",
                method: "POST",
                body: request,
            }),
            providesTags: ["SearchResults"],
        }),
        searchScriptsByTags: builder.query<
            ScriptsWithTotal,
            { tagIds: number[]; page?: number; size?: number }
        >({
            query: (request) => ({
                url: "/scripts/search/by-tags",
                method: "POST",
                body: request,
            }),
            providesTags: ["SearchResults"],
        }),
        assignTagToScript: builder.mutation<void, { scriptId: number; tagIds: number[] }>({
            query: ({ scriptId, tagIds }) => ({
                url: `/scripts/${scriptId}/tags`,
                method: "POST",
                body: { tagIds },
            }),
            invalidatesTags: ["FolderContent", "Script", "SearchResults", "ScriptHistory"],
        }),
        unassignTagFromScript: builder.mutation<void, { scriptId: number; tagIds: number[] }>({
            query: ({ scriptId, tagIds }) => ({
                url: `/scripts/${scriptId}/tags`,
                method: "DELETE",
                body: { tagIds },
            }),
            invalidatesTags: ["FolderContent", "Script", "SearchResults", "ScriptHistory"],
        }),
        notifyScriptExecuted: builder.mutation<void, { scriptId: number }>({
            query: ({ scriptId }) => ({
                url: `/scripts/events/script-executed/${scriptId}`,
                method: "POST",
            }),
            invalidatesTags: ["ScriptHistory", "SearchResults"],
        }),
        getDraftScripts: builder.query<ShellScriptResponse[], void>({
            query: () => ({
                url: "/scripts/drafts",
                method: "GET",
            }),
            providesTags: ["FolderContent"],
        }),
        reorderDraftScripts: builder.mutation<
            void,
            { folderId: number; fromIndex: number; toIndex: number }
        >({
            query: ({ folderId, fromIndex, toIndex }) => ({
                url: "/scripts/reorder",
                method: "POST",
                body: { folderId, fromIndex, toIndex },
            }),
            async onQueryStarted({ fromIndex, toIndex }, { dispatch, queryFulfilled }) {
                const patchResult = dispatch(
                    scriptApi.util.updateQueryData("getDraftScripts", undefined, (draft) => {
                        const [moved] = draft.splice(fromIndex, 1);
                        draft.splice(toIndex, 0, moved);
                    })
                );
                try {
                    await queryFulfilled;
                } catch {
                    patchResult.undo();
                }
            },
        }),
    }),
});
