import { createSlice, PayloadAction } from "@reduxjs/toolkit";

/** Sentinel ID for the virtual Drafts folder — never sent to the backend. */
export const DRAFT_WORKSPACE_ID = -2;

interface RootFolderState {
    selectedRootFolderId: number | null;
    isReorderingFolder: boolean;
    /**
     * Ancestor chain (root → target, inclusive) the middle column should expand,
     * scroll to and briefly highlight. Set by the pinned-items popover; cleared by
     * the deepest folder once it has revealed itself.
     */
    revealFolderPath: number[] | null;
    scripts: {
        executing: { [scriptId: number]: { loading: boolean } };
    };
}

const initialState: RootFolderState = {
    selectedRootFolderId: null,
    isReorderingFolder: false,
    revealFolderPath: null,
    scripts: {
        executing: {},
    },
};

export const rootFolderSlice = createSlice({
    name: "folder",
    initialState,
    reducers: {
        setExecutingScript: (
            state,
            action: PayloadAction<{ script_id: number; loading: boolean }>
        ) => {
            state.scripts.executing[action.payload.script_id] = { loading: action.payload.loading };
        },
        setSelectedRootFolderId: (state, action: PayloadAction<number>) => {
            state.selectedRootFolderId = action.payload;
        },
        clearSelectedFolderId: (state) => {
            state.selectedRootFolderId = null;
        },
        setIsReorderingFolder: (state, action: PayloadAction<boolean>) => {
            state.isReorderingFolder = action.payload;
        },
        setRevealFolderPath: (state, action: PayloadAction<number[] | null>) => {
            state.revealFolderPath = action.payload;
        },
        clearRevealFolderPath: (state) => {
            state.revealFolderPath = null;
        },
    },
});

export const {
    setSelectedRootFolderId: setSelectedFolderId,
    clearSelectedFolderId,
    setIsReorderingFolder,
    setRevealFolderPath,
    clearRevealFolderPath,
} = rootFolderSlice.actions;

export default rootFolderSlice;
