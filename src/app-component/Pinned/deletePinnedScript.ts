import { useMemo } from "react";
import { useAppSelector } from "@/store/hooks";
import { pinnedItemApi } from "@/store/api/pinnedItemApi";

/**
 * Pins of one script, from the list the pinned popover already keeps warm.
 * `pinCount === 0` means the cache shows no pins; the server is still the
 * authority and answers 428 when a pin exists that this cache missed.
 */
export type ScriptPinPlacement = {
    id: number;
    /** Pinned folder this pin is filed in. Null when it sits in the unfiled list. */
    workspaceName: string | null;
};

export function useScriptPinWarning(scriptId: number | null | undefined): {
    pinCount: number;
    pins: ScriptPinPlacement[];
} {
    const backendPort = useAppSelector((s) => s.config.backendPort);
    const { data: pinnedItems = [] } = pinnedItemApi.endpoints.getAllPinnedItems.useQuery(
        undefined,
        { skip: !backendPort }
    );
    const { data: pinnedWorkspaces = [] } =
        pinnedItemApi.endpoints.getAllPinnedWorkspaces.useQuery(undefined, {
            skip: !backendPort,
        });

    return useMemo(() => {
        if (scriptId == null) return { pinCount: 0, pins: [] };
        const pins = pinnedItems
            .filter(
                (item) => item.script?.id != null && Number(item.script.id) === Number(scriptId)
            )
            .map((item) => {
                const workspaceId = item.workspace?.pinnedWorkspaceId;
                const workspaceName =
                    workspaceId == null
                        ? null
                        : (pinnedWorkspaces.find((workspace) => workspace.id === workspaceId)
                              ?.name ?? null);
                return { id: item.id, workspaceName };
            });
        return { pinCount: pins.length, pins };
    }, [pinnedItems, pinnedWorkspaces, scriptId]);
}

type Prompt = {
    scriptName: string;
    message: string;
    resolve: (accepted: boolean) => void;
};

let promptHandler: ((prompt: Prompt) => void) | null = null;

/** Subscribes the confirmation dialog. Returns the unsubscribe function. */
export function bindPinnedScriptDeletePrompt(handler: (prompt: Prompt) => void): () => void {
    promptHandler = handler;
    return () => {
        if (promptHandler === handler) promptHandler = null;
    };
}

/** Body of a 428 from PinningPolicy, or null when this error is something else. */
export function pinnedDeleteConfirmationMessage(error: unknown): string | null {
    if (!error || typeof error !== "object") return null;
    const body = error as { status?: number; data?: { errorMessage?: string } };
    if (body.status !== 428) return null;
    return (
        body.data?.errorMessage ??
        "This script is pinned. Deleting it also removes those pins."
    );
}

export type PinnedDeleteResult = { ok: true } | { ok: false; message: string };

/**
 * Deletes a script. When the cache already shows pins, or the caller is
 * retrying after the server asked, the request is sent confirmed. A 428
 * comes back here so the same dialog can ask, instead of opening a second
 * one on top (that second Delete click never reached the server).
 */
export async function deleteScriptResolvingPins(
    run: (confirmPinnedDeletion: boolean) => Promise<unknown>,
    options: { pinCount: number; confirmed?: boolean }
): Promise<PinnedDeleteResult | null> {
    const confirmed = options.confirmed === true || options.pinCount > 0;
    try {
        await run(confirmed);
        return { ok: true };
    } catch (error) {
        const message = pinnedDeleteConfirmationMessage(error);
        if (!message) return null;
        // The delete dialog was already confirmed. A 428 only means the cache
        // missed the pins, so the same click sends the confirmation and finishes.
        if (!confirmed) {
            try {
                await run(true);
                return { ok: true };
            } catch (retryError) {
                const retryMessage = pinnedDeleteConfirmationMessage(retryError);
                if (!retryMessage) return null;
                return { ok: false, message: retryMessage };
            }
        }
        return { ok: false, message };
    }
}
