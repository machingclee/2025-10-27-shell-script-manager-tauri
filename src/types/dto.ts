export enum CollisionType {
    ROOT_FOLDER = "ROOT_FOLDER",
    WORKSPACE_NESTED_FOLDER = "WORKSPACE_NESTED_FOLDER",
    WORKSPACE = "WORKSPACE",
    ROOT_FOLDERS_AREA = "ROOT_FOLDERS_AREA",
}

export type ScriptsFolderDTO = {
    id: number;
    name: string;
    ordering: number;
    createdAt: number;
    createdAtHk: string;
    systemLevel: string;
};

export type ScriptAssignedTag = {
    assignedTagId: number;
    tagId: number;
    name: string;
};

export type ShellScriptDTO = {
    id?: number;
    name: string;
    command: string;
    locked: boolean;
    ordering: number;
    showShell: boolean;
    createdAt?: number;
    createdAtHk?: string;
    isMarkdown: boolean;
    useMathFont?: boolean;
    assignedTags?: ScriptAssignedTag[];
};

export type ScriptsFolderResponse = {
    id: number;
    name: string;
    ordering: number;
    createdAt?: number;
    createdAtHk?: string;
    systemLevel: string | null;
    shellScripts: ShellScriptResponse[];
    parentFolder: ScriptsFolderDTO | null;
    parentWorkspace: WorkspaceDTO | null;
    subfolders: ScriptsFolderResponse[];
};

export type ShellScriptResponse = {
    id: number;
    name: string;
    command: string;
    ordering: number;
    showShell: boolean;
    locked: boolean;
    createdAt: number;
    createdAtHk: string;
    parentFolderId: number | null;
    isMarkdown: boolean;
    useMathFont?: boolean;
    assignedTags?: ScriptAssignedTag[];
};

export type AppStateDTO = {
    id: number;
    lastOpenedFolderId: number;
    /** Pixel width of the home-screen folder column. Values ≤ 50 are legacy percents. */
    folderColumnWidth?: number;
    /** Shared pixel width of the history, log, and search column. */
    rightColumnWidth?: number;
    createdAt: number;
    createdAtHk: string;
};

export interface CreateScriptRequest {
    name: string;
    content: string;
    folderId: number;
}

export interface UpdateScriptRequest {
    id: number;
    name?: string;
    content?: string;
}

export type WorkspaceDTO = {
    id: number;
    name: string;
    ordering: number;
    createdAt: number;
    createdAtHk: string;
};

export type WorkspaceResponse = {
    id: number;
    name: string;
    ordering: number;
    folders: ScriptsFolderResponse[];
    createdAt: number;
    createdAtHk: string;
    statuses: WorkspaceStatusName[];
};

export type ReorderFoldersRequest = {
    parentWortspaceId?: number;
    parentFolderId?: number;
    fromIndex: number;
    toIndex: number;
    rootFolderId?: number;
};

export type WorkspaceWithFoldersDTO = {
    id: number;
    name: string;
    ordering: number;
    createdAt: number;
    createdAtHk: string;
    folders: ScriptsFolderResponse[];
};

export interface CreateWorkspaceRequest {
    name: string;
}

export interface AddFolderToWorkspaceRequest {
    folderId: number;
}

export interface ReorderWorkspacesRequest {
    fromIndex: number;
    toIndex: number;
}

export interface ReorderWorkspaceFoldersRequest {
    fromIndex: number;
    toIndex: number;
}

export type WorkspaceStatusName = "ACTIVE" | "ARCHIVED";

export interface UpdateWorkspaceStatusRequest {
    statusName: WorkspaceStatusName;
}

export interface SearchScriptRequest {
    search: string;
    /** Combined with search as AND. Omit for a text-only search. */
    tagId?: number;
    page?: number;
    size?: number;
}

export type ScriptsWithTotal = {
    scripts: ShellScriptResponse[];
    total: number;
};

export type HistoricalShellScriptDTO = {
    id?: number;
    shellScriptId: number;
    executionTime: number;
    createdAt?: number;
    createdAtHk?: string;
};

/** Just enough of a pinned folder to label a menu entry. */
export type PinnedWorkspaceBrief = {
    id: number;
    name: string;
};

/** Where a script is pinned: the pin handle plus the folder it was filed into. */
export type ScriptPinInfo = {
    /** `pinned_item.id`, i.e. what `DELETE /pinned-items/{id}` expects. */
    pinnedItemId: number;
    /** Null when the pin is unfiled. */
    workspace: PinnedWorkspaceBrief | null;
};

export type HistoricalShellScriptResponse = {
    parentFolderPath: string;
    /** Workspace-level root folder id (direct child of workspace) */
    rootFolderId?: number | null;
    history: HistoricalShellScriptDTO;
    shellScript: ShellScriptDTO;
    /** One entry per pin of this script; empty when it is not pinned. */
    pins?: ScriptPinInfo[];
};
