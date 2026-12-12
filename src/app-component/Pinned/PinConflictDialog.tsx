import { useEffect, useState } from "react";
import {
    AlertDialog,
    AlertDialogAction,
    AlertDialogCancel,
    AlertDialogContent,
    AlertDialogDescription,
    AlertDialogFooter,
    AlertDialogHeader,
    AlertDialogTitle,
} from "@/components/ui/alert-dialog";
import { pinnedItemApi } from "@/store/api/pinnedItemApi";
import { onPinConflict, type PinConflictRequest } from "./pinConflictPrompt";

/**
 * Asks whether a second pin should be created when "Pin" is used on a folder or
 * script that already has one. Mounted once at the app root so it outlives the
 * context menu that triggers it.
 */
export default function PinConflictDialog() {
    const [request, setRequest] = useState<PinConflictRequest | null>(null);
    const [pinFolder] = pinnedItemApi.endpoints.pinFolder.useMutation();
    const [pinScript] = pinnedItemApi.endpoints.pinScript.useMutation();

    useEffect(() => onPinConflict(setRequest), []);

    const addAnotherPin = () => {
        if (!request) return;
        if (request.kind === "folder") {
            pinFolder({ folderId: request.targetId });
        } else {
            pinScript({ scriptId: request.targetId });
        }
        setRequest(null);
    };

    return (
        <AlertDialog
            open={request != null}
            onOpenChange={(open) => {
                if (!open) setRequest(null);
            }}
        >
            <AlertDialogContent>
                <AlertDialogHeader>
                    <AlertDialogTitle>Already pinned</AlertDialogTitle>
                    <AlertDialogDescription>
                        {request && request.workspaces.length > 0
                            ? `Pinned in ${request.workspaces.join(", ")}. Add another pin?`
                            : "It is already pinned. Add another pin?"}
                    </AlertDialogDescription>
                </AlertDialogHeader>
                <AlertDialogFooter>
                    <AlertDialogCancel>Cancel</AlertDialogCancel>
                    <AlertDialogAction onClick={addAnotherPin}>Add</AlertDialogAction>
                </AlertDialogFooter>
            </AlertDialogContent>
        </AlertDialog>
    );
}
