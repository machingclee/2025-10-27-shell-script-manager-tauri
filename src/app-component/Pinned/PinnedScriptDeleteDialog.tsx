import { useEffect, useRef, useState } from "react";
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
import { QuotedScriptMessage } from "./DeleteConfirmMessage";
import { bindPinnedScriptDeletePrompt } from "./deletePinnedScript";

type Pending = {
    scriptName: string;
    message: string;
    resolve: (accepted: boolean) => void;
};

/**
 * Shown when a delete reaches the server and the script still has pins the
 * open dialog did not already warn about. Mounted once at the app root.
 */
export default function PinnedScriptDeleteDialog() {
    const [pending, setPending] = useState<Pending | null>(null);
    const decided = useRef(false);

    useEffect(
        () =>
            bindPinnedScriptDeletePrompt((next) => {
                decided.current = false;
                setPending(next);
            }),
        []
    );

    const settle = (accepted: boolean) => {
        if (decided.current) return;
        decided.current = true;
        pending?.resolve(accepted);
        setPending(null);
    };

    return (
        <AlertDialog
            open={pending != null}
            onOpenChange={(open) => {
                if (!open) settle(false);
            }}
        >
            <AlertDialogContent className="bg-white text-black dark:bg-neutral-800 dark:text-white dark:border-neutral-700">
                <AlertDialogHeader>
                    <AlertDialogTitle>Delete pinned script?</AlertDialogTitle>
                    <AlertDialogDescription>
                        {pending ? (
                            <QuotedScriptMessage
                                message={pending.message}
                                scriptName={pending.scriptName}
                            />
                        ) : null}
                    </AlertDialogDescription>
                </AlertDialogHeader>
                <AlertDialogFooter>
                    <AlertDialogCancel>Cancel</AlertDialogCancel>
                    <AlertDialogAction onClick={() => settle(true)}>Delete</AlertDialogAction>
                </AlertDialogFooter>
            </AlertDialogContent>
        </AlertDialog>
    );
}
