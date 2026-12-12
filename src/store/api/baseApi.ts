import { createApi } from "@reduxjs/toolkit/query/react";
import { httpBaseQuery } from "./baseQuery/httpBaseQuery";

/**
 * Every cache tag this app uses.
 *
 * Exported by name because undo / redo has no way to say *what* it touched —
 * the stack keeps the command that replays a change, not a description of it —
 * so `historyApi` marks all of them stale and lets each subscriber refetch.
 */
export const ALL_TAG_TYPES = [
    "Folder",
    "Script",
    "User",
    "AppState",
    "DarkMode",
    "FolderContent",
    "Workspace",
    "WorkspaceDetail",
    "ScriptHistory",
    "SearchResults",
    "EventLog",
    "Tag",
    "TagFolder",
    "PinnedItem",
    "PinnedWorkspace",
] as const;

export type AllTagType = (typeof ALL_TAG_TYPES)[number];

export const baseApi = createApi({
    reducerPath: "api",
    baseQuery: httpBaseQuery(),
    tagTypes: ALL_TAG_TYPES,
    endpoints: (_builder) => ({}),
});
