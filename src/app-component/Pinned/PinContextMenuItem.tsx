import { Pin } from "lucide-react";
import { ContextMenuItem, ContextMenuLabel } from "@/components/ui/context-menu";
import { promptPinAgain } from "./pinConflictPrompt";
import { useAppSelector } from "@/store/hooks";
import { pinnedItemApi } from "@/store/api/pinnedItemApi";
import type { ScriptPinInfo } from "@/types/dto";

/**
 * "Pin" entry shared by every folder / script context menu.
 *
 * Pinning is the only action here: a pin is removed in the pinned popover, where
 * the pinned row (and its hover "X" / context menu) is visible. The muted line
 * underneath still says where the target is already pinned.
 *
 * Menus whose payload already carries the pins — the history API returns them
 * per script — pass `pins`; otherwise the cached pin list is used.
 */
export default function PinContextMenuItem({
    kind,
    targetId,
    pins,
}: {
    kind: "folder" | "script";
    targetId: number;
    /**
     * Pins from the parent payload. `[]` means "known to be unpinned"; `undefined`
     * (the default) means "ask the cache".
     */
    pins?: ScriptPinInfo[];
}) {
    const backendPort = useAppSelector((s) => s.config.backendPort);
    const { data: pinnedItems = [] } = pinnedItemApi.endpoints.getAllPinnedItems.useQuery(
        undefined,
        { skip: !backendPort }
    );
    // Warm from `PinnedButton`; needed to name the folder of a cached pin.
    const { data: pinnedWorkspaces = [] } =
        pinnedItemApi.endpoints.getAllPinnedWorkspaces.useQuery(undefined, {
            skip: !backendPort,
        });
    const [pinFolder] = pinnedItemApi.endpoints.pinFolder.useMutation();
    const [pinScript] = pinnedItemApi.endpoints.pinScript.useMutation();

    const fromPayload = pins !== undefined;

    const workspaceNameOf = (pinnedWorkspaceId: number): string | null =>
        pinnedWorkspaces.find((workspace) => workspace.id === pinnedWorkspaceId)?.name ?? null;

    const workspaceNames: (string | null)[] = fromPayload
        ? pins.map((pin) => pin.workspace?.name ?? null)
        : pinnedItems
              .filter((item) =>
                  kind === "folder"
                      ? item.folder?.id === targetId
                      : item.script?.id === targetId
              )
              .map((item) =>
                  item.workspace == null
                      ? null
                      : workspaceNameOf(item.workspace.pinnedWorkspaceId)
              );

    const namedWorkspaces = workspaceNames.filter((name): name is string => name != null);

    const handlePin = () => {
        // Already pinned: ask before stacking another pin (the dialog lists where).
        if (workspaceNames.length > 0) {
            promptPinAgain({ kind, targetId, workspaces: namedWorkspaces });
            return;
        }
        if (kind === "folder") {
            pinFolder({ folderId: targetId });
        } else {
            pinScript({ scriptId: targetId });
        }
    };

    const locationLabel =
        workspaceNames.length === 0
            ? null
            : workspaceNames.every((name) => name == null)
              ? "Pinned · unfiled"
              : `Pinned in ${workspaceNames.map((name) => name ?? "Unfiled").join(", ")}`;

    return (
        <>
            <ContextMenuItem
                onClick={handlePin}
                className="cursor-pointer dark:text-neutral-200 dark:focus:bg-neutral-700"
            >
                <Pin className="w-4 h-4 mr-2" />
                Pin
            </ContextMenuItem>
            {locationLabel && (
                <ContextMenuLabel className="pl-8 pt-0 pb-1 text-[11px] font-normal leading-4 text-gray-500 dark:text-neutral-400">
                    {locationLabel}
                </ContextMenuLabel>
            )}
        </>
    );
}
