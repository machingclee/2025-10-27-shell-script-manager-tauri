import { Button } from "@/components/ui/button";
import {
    Edit,
    Loader2,
    Play,
    Trash,
    Lock,
    LockOpen,
    Terminal,
    Link,
    FolderOpen,
    Copy,
    Tag,
} from "lucide-react";
import { invoke } from "@tauri-apps/api/core";
import {
    ContextMenu,
    ContextMenuContent,
    ContextMenuItem,
    ContextMenuSeparator,
    ContextMenuTrigger,
} from "@/components/ui/context-menu";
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
import {
    Dialog,
    DialogContent,
    DialogDescription,
    DialogFooter,
    DialogHeader,
    DialogTitle,
} from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Textarea } from "@/components/ui/textarea";
import { Switch } from "@/components/ui/switch";
import { useState, useEffect } from "react";
import { ScriptsFolderDTO, ShellScriptDTO } from "@/types/dto";
import { scriptApi } from "@/store/api/scriptApi";
import { appStateApi } from "@/store/api/appStateApi";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import { rootFolderSlice } from "@/store/slices/rootFolderSlice";
import MoveToFolderMenu from "./MoveToFolderMenu";
import NameTagDisplay from "@/lib/NameTagDisplay";
import AssignedTagBadge from "@/lib/AssignedTagBadge";
import AssignTagDialog from "./AssignTagDialog";
import ScriptTagClipboardItems from "./ScriptTagClipboardItems";
import PinContextMenuItem from "../Pinned/PinContextMenuItem";
import { deleteScriptResolvingPins, useScriptPinWarning } from "../Pinned/deletePinnedScript";
import DeleteConfirmMessage, { QuotedScriptMessage } from "../Pinned/DeleteConfirmMessage";
import type { ScriptItemVariant } from "./GenericScriptItem";

export default function ScriptItem({
    script,
    parentFolderId,
    liteVersionDisplay,
    parentFolderPath = "",
    variant = "default",
    triggerOverride,
    extraMenuItems,
    hideDelete = false,
    hideDuplicate = false,
    hidePin = false,
}: {
    script: ShellScriptDTO;
    parentFolderId: number;
    liteVersionDisplay?: React.ReactNode;
    parentFolderPath?: string;
    variant?: ScriptItemVariant;
    /** Replaces the card as the context-menu trigger (e.g. the pinned popover row). */
    triggerOverride?: React.ReactElement;
    /** Extra entries shown at the top of the context menu, followed by a separator. */
    extraMenuItems?: React.ReactNode;
    /** Omit the Delete entry (pinned rows). */
    hideDelete?: boolean;
    /** Omit the Duplicate entry (pinned and history rows). */
    hideDuplicate?: boolean;
    /** Omit the Pin entry (pinned and history rows). */
    hidePin?: boolean;
}) {
    const isSearch = variant === "search";
    const isHistory = variant === "history";
    const dispatch = useAppDispatch();
    const [deleteScript] = scriptApi.endpoints.deleteScript.useMutation();
    const [updateScript] = scriptApi.endpoints.updateScript.useMutation();
    const [duplicateScript] = scriptApi.endpoints.duplicateScript.useMutation();
    const [notifyScriptExecuted] = scriptApi.endpoints.notifyScriptExecuted.useMutation();
    const [updateAppState] = appStateApi.endpoints.updateAppState.useMutation();
    const { data: appState } = appStateApi.endpoints.getAppState.useQueryState();

    const [isDeleteOpen, setIsDeleteOpen] = useState(false);
    const [pinConfirm, setPinConfirm] = useState<string | null>(null);
    const { pinCount, pins } = useScriptPinWarning(isDeleteOpen ? script.id : null);
    const [isEditOpen, setIsEditOpen] = useState(false);
    const [isAssignTagOpen, setIsAssignTagOpen] = useState(false);
    const [editName, setEditName] = useState(script.name);
    const [editCommand, setEditCommand] = useState(script.command);
    const [isSelected, setIsSelected] = useState(false);
    const [showShell, setShowShell] = useState(false);
    const [locked, setLocked] = useState(false);
    const [isFlipping, setIsFlipping] = useState(false);
    const executingScript = useAppSelector(
        (state) => (state.folder.scripts.executing?.[script.id ?? 0] ?? { loading: false }).loading
    );

    // Reset form when dialog opens
    useEffect(() => {
        if (isEditOpen) {
            setEditName(script.name);
            setEditCommand(script.command);
        }
    }, [isEditOpen, script.name, script.command]);

    /** Navigate to workspace-level root folder (direct child of workspace). */
    const handleGoToRootFolder = () => {
        if (!parentFolderId) return;
        dispatch(rootFolderSlice.actions.setSelectedRootFolderId(parentFolderId));
        if (appState) {
            updateAppState({ ...appState, lastOpenedFolderId: parentFolderId });
        }
    };

    const handleRun = async (e?: React.MouseEvent) => {
        if (e) e.stopPropagation();
        try {
            console.log("Running script:", script.command);
            dispatch(
                rootFolderSlice.actions.setExecutingScript({
                    script_id: script.id ?? 0,
                    loading: true,
                })
            );

            if (script.showShell) {
                await invoke("execute_command_in_shell", { command: script.command });
            } else {
                await invoke("execute_command", { command: script.command });
            }
            await notifyScriptExecuted({ scriptId: script.id! });
        } catch (error) {
            console.error("Failed to run script:", error);
        } finally {
            dispatch(
                rootFolderSlice.actions.setExecutingScript({
                    script_id: script.id ?? 0,
                    loading: false,
                })
            );
        }
    };

    const handleDelete = async () => {
        if (script.id == null) return;
        const result = await deleteScriptResolvingPins(
            (confirmPinnedDeletion) =>
                deleteScript({
                    id: script.id!,
                    folderId: parentFolderId,
                    confirmPinnedDeletion,
                }).unwrap(),
            { pinCount, confirmed: pinConfirm != null }
        );
        if (result?.ok) {
            setPinConfirm(null);
            setIsDeleteOpen(false);
            return;
        }
        if (result && !result.ok) setPinConfirm(result.message);
    };

    const handleDeleteClick = (e: React.MouseEvent) => {
        e.stopPropagation();
        setIsDeleteOpen(true);
    };

    const handleEditClick = (e: React.MouseEvent) => {
        e.stopPropagation();
        setIsEditOpen(true);
    };

    const handleExecuteClick = (e: React.MouseEvent) => {
        e.stopPropagation();
        handleRun(e);
    };

    const handleDuplicate = (e: React.MouseEvent) => {
        e.stopPropagation();
        if (!script.id) return;
        duplicateScript({ scriptId: script.id });
    };

    const handleUpdate = async () => {
        const finalScriptDTO: ShellScriptDTO = {
            ...(script as unknown as ScriptsFolderDTO),
            id: script.id,
            name: editName,
            command: editCommand,
            showShell: showShell,
            locked: locked,
            isMarkdown: script.isMarkdown,
        };
        await updateScript(finalScriptDTO);
        setIsEditOpen(false);
    };

    const onShowShellChange = async (checked: boolean) => {
        await updateScript({
            ...script,
            showShell: checked,
        });
        setShowShell(checked);
    };

    const onLockedToggle = async () => {
        const newLockedState = !locked;
        setIsFlipping(true);
        await updateScript({
            ...script,
            locked: newLockedState,
        });
        setLocked(newLockedState);

        // Reset flip animation after it completes
        setTimeout(() => setIsFlipping(false), 600);
    };

    useEffect(() => {
        setShowShell(script.showShell);
    }, [script.showShell]);

    useEffect(() => {
        setLocked(script.locked);
    }, [script.locked]);

    const scriptCard = (
        <div
            className={`px-3 py-2 rounded-md border transition-colors cursor-pointer w-full overflow-hidden select-none ${
                isSelected
                    ? "bg-gray-200 border-gray-400 dark:bg-[rgba(0,0,0,0.2)] dark:border-neutral-500"
                    : "bg-white border-gray-200 hover:bg-gray-50 dark:bg-[rgba(255,255,255,0.05)] dark:border-neutral-600 dark:hover:bg-[rgba(255,255,255,0.2)]"
            }`}
            onMouseDown={() => setIsSelected(true)}
            onMouseUp={() => setIsSelected(false)}
            onMouseLeave={() => setIsSelected(false)}
            onDoubleClick={(e) => {
                if (isSearch) {
                    e.stopPropagation();
                    handleGoToRootFolder();
                    return;
                }
                handleRun(e);
            }}
        >
            {parentFolderPath && (
                <div className="text-xs text-gray-600 dark:text-[rgba(255,255,255,0.23)] flex flex-row justify-start truncate">
                    {parentFolderPath}
                </div>
            )}
            <div
                className={`flex items-center gap-2 justify-between min-w-0 pt-2 ${
                    (script.assignedTags ?? []).length > 0 ? "" : "mb-4"
                }`}
            >
                <div className="flex items-center gap-2 min-w-0 flex-1">
                    <div className="min-w-0 flex-1">
                        <div className="font-bold text-lg break-words select-none flex items-center gap-2 flex-wrap">
                            <Terminal className="w-7 h-7 flex-shrink-0 text-green-500 dark:text-green-400" />
                            <NameTagDisplay name={script.name} />
                            {import.meta.env.DEV && (
                                <span className="text-sm font-normal" style={{ opacity: 0.3 }}>
                                    (id: {script.id})
                                </span>
                            )}
                        </div>
                    </div>

                    {executingScript && <Loader2 className="w-5 h-5 animate-spin flex-shrink-0" />}
                </div>

                <div
                    className="flex items-center gap-2 flex-shrink-0"
                    onClick={(e) => e.stopPropagation()}
                    onMouseDown={(e) => e.stopPropagation()}
                    onMouseUp={(e) => e.stopPropagation()}
                    onDoubleClick={(e) => e.stopPropagation()}
                >
                    {!liteVersionDisplay && !isHistory && !isSearch && script.id != null && (
                        <>
                            {/* <button
                                type="button"
                                onClick={() => setIsAssignTagOpen(true)}
                                className="p-1 rounded hover:bg-gray-200 dark:hover:bg-neutral-700 transition-all duration-200 active:scale-95 border-0 outline-none shadow-none focus:outline-none focus:ring-0"
                                title="Assign tag"
                                aria-label="Assign tag"
                            >
                                <Tag className="w-5 h-5 text-green-600 dark:text-green-400" />
                            </button> */}
                            <div className="flex items-center gap-2 mr-2">
                                <button
                                    onClick={onLockedToggle}
                                    className="p-1 rounded hover:bg-gray-200 dark:hover:bg-neutral-700 transition-all duration-200 active:scale-95 border-0 outline-none shadow-none focus:outline-none focus:ring-0"
                                    style={{ boxShadow: "none" }}
                                    title={
                                        locked
                                            ? "Locked - Click to unlock"
                                            : "Unlocked - Click to lock"
                                    }
                                >
                                    <div
                                        className={`transition-transform duration-500 ${
                                            isFlipping ? "animate-[spin_0.6s_ease-in-out]" : ""
                                        }`}
                                    >
                                        {locked ? (
                                            <Lock className="w-5 h-5 text-red-600 dark:text-red-400" />
                                        ) : (
                                            <LockOpen className="w-5 h-5 text-green-600 dark:text-green-400" />
                                        )}
                                    </div>
                                </button>
                            </div>
                            <div className="flex items-center gap-2 mr-2">
                                <span className="text-xs font-medium">Show Shell</span>
                                <Switch
                                    checked={showShell}
                                    onCheckedChange={onShowShellChange}
                                    className="data-[state=checked]:bg-blue-600 data-[state=unchecked]:bg-gray-300 dark:data-[state=unchecked]:bg-neutral-600"
                                />
                            </div>
                        </>
                    )}
                </div>
            </div>
            {(script.assignedTags ?? []).length > 0 && (
                <div className="flex flex-wrap items-center gap-1.5 mt-2 mb-4">
                    {(script.assignedTags ?? []).map((tag) => (
                        <AssignedTagBadge key={tag.assignedTagId} name={tag.name} />
                    ))}
                </div>
            )}
            {!liteVersionDisplay && (
                <div className="border border-[rgba(0,0,0,0.1)] text-xs text-gray-600 mt-1 font-mono bg-gray-100 p-2 rounded-md dark:text-neutral-300 dark:bg-[rgba(0,0,0,0.1)] dark:border dark:border-[rgba(255,255,255,0.1)] max-h-16 overflow-y-auto overflow-x-hidden break-all whitespace-pre-wrap w-full">
                    {script.command}
                </div>
            )}
            {liteVersionDisplay && liteVersionDisplay}
        </div>
    );

    const dialogs = (
        // Portaled dialogs bubble React events to the trigger (e.g. a draggable pinned row).
        <div
            style={{ display: "contents" }}
            onClick={(e) => e.stopPropagation()}
            onDoubleClick={(e) => e.stopPropagation()}
            onMouseDown={(e) => e.stopPropagation()}
            onPointerDown={(e) => e.stopPropagation()}
            onKeyDown={(e) => e.stopPropagation()}
        >
            <AlertDialog
                open={isDeleteOpen}
                onOpenChange={(open) => {
                    setIsDeleteOpen(open);
                    if (!open) setPinConfirm(null);
                }}
            >
                <AlertDialogContent className="bg-white text-black dark:bg-neutral-800 dark:text-white dark:border-neutral-700">
                    <AlertDialogHeader>
                        <AlertDialogTitle>
                            {pinConfirm ? "Delete pinned script?" : "Delete Script?"}
                        </AlertDialogTitle>
                        <AlertDialogDescription asChild>
                            <div>
                                {pinConfirm ? (
                                    <QuotedScriptMessage
                                        message={pinConfirm}
                                        scriptName={script.name}
                                    />
                                ) : (
                                    <DeleteConfirmMessage name={script.name} pins={pins} />
                                )}
                            </div>
                        </AlertDialogDescription>
                    </AlertDialogHeader>
                    <AlertDialogFooter>
                        <AlertDialogCancel>Cancel</AlertDialogCancel>
                        <AlertDialogAction
                            onClick={(event) => {
                                event.preventDefault();
                                void handleDelete();
                            }}
                        >
                            Delete
                        </AlertDialogAction>
                    </AlertDialogFooter>
                </AlertDialogContent>
            </AlertDialog>

            <Dialog open={isEditOpen} onOpenChange={setIsEditOpen}>
                <DialogContent
                    onClick={(e) => e.stopPropagation()}
                    onDoubleClick={(e) => e.stopPropagation()}
                    onKeyDown={(e) => {
                        if ((e.metaKey || e.ctrlKey) && e.key === "w") {
                            e.preventDefault();
                            setIsEditOpen(false);
                        }
                    }}
                    className="bg-white text-black dark:bg-neutral-800 dark:text-white dark:border-neutral-700 max-w-5xl"
                >
                    <DialogHeader>
                        <DialogTitle>Edit Script</DialogTitle>
                        <DialogDescription>
                            Update the name and command for your script.
                        </DialogDescription>
                    </DialogHeader>
                    <div className="grid gap-4 py-4">
                        <div className="grid gap-2">
                            <Label htmlFor="edit-name">Name</Label>
                            <Input
                                className="bg-[rgba(0,0,0,0.05)] border-[rgba(0,0,0,0.1)] dark:bg-[rgba(255,255,255,0.05)] dark:border-[rgba(255,255,255,0.1)] dark:text-white"
                                id="edit-name"
                                value={editName}
                                onChange={(e) => setEditName(e.target.value)}
                                placeholder="Script name"
                                autoFocus
                                onKeyDown={(e) => {
                                    if (e.key === "Enter") {
                                        handleUpdate();
                                    }
                                }}
                            />
                        </div>
                        <div className="grid gap-2">
                            <Label htmlFor="edit-command">Command</Label>
                            <Textarea
                                id="edit-command"
                                value={editCommand}
                                onChange={(e) => setEditCommand(e.target.value)}
                                placeholder="Command to execute"
                                rows={18}
                                className="font-mono text-sm bg-[rgba(0,0,0,0.05)] border-[rgba(0,0,0,0.1)] dark:bg-[rgba(255,255,255,0.05)] dark:border-[rgba(255,255,255,0.1)] dark:text-white resize-none"
                                onKeyDown={(e) => {
                                    if ((e.metaKey || e.ctrlKey) && e.key === "Enter") {
                                        handleUpdate();
                                    }
                                }}
                            />
                        </div>
                    </div>
                    <DialogFooter>
                        <Button
                            variant="outline"
                            onClick={() => setIsEditOpen(false)}
                            className="dark:bg-neutral-700 dark:hover:bg-neutral-600 dark:text-white"
                        >
                            Cancel
                        </Button>
                        <Button
                            onClick={handleUpdate}
                            className="dark:bg-neutral-700 dark:hover:bg-neutral-600 dark:text-white"
                        >
                            Save Changes
                        </Button>
                    </DialogFooter>
                </DialogContent>
            </Dialog>
        </div>
    );

    // Search results: only navigate to workspace root folder
    if (isSearch) {
        return (
            <>
                <ContextMenu>
                    <ContextMenuTrigger asChild>{triggerOverride ?? scriptCard}</ContextMenuTrigger>
                    <ContextMenuContent className="bg-white dark:bg-neutral-800 dark:text-white dark:border-neutral-700">
                        <ContextMenuItem
                            onClick={handleGoToRootFolder}
                            disabled={!parentFolderId}
                            className="cursor-pointer hover:bg-gray-100 dark:hover:bg-neutral-700"
                        >
                            <FolderOpen className="w-4 h-4 mr-2" />
                            Go to root folder
                        </ContextMenuItem>
                        {script.id != null && (
                            <>
                                <ContextMenuSeparator className="dark:bg-neutral-700" />
                                <ContextMenuItem
                                    onClick={() => setIsAssignTagOpen(true)}
                                    className="cursor-pointer hover:bg-gray-100 dark:hover:bg-neutral-700"
                                >
                                    <Tag className="w-4 h-4 mr-2" />
                                    Tag Assignment
                                </ContextMenuItem>
                                <ScriptTagClipboardItems
                                    scriptId={script.id}
                                    assignedTags={script.assignedTags}
                                />
                                {!hidePin && (
                                    <PinContextMenuItem kind="script" targetId={script.id} />
                                )}
                            </>
                        )}
                    </ContextMenuContent>
                </ContextMenu>
                {dialogs}
                {script.id != null && (
                    <AssignTagDialog
                        open={isAssignTagOpen}
                        onOpenChange={setIsAssignTagOpen}
                        scriptId={script.id}
                        scriptName={script.name}
                        assignedTags={script.assignedTags}
                    />
                )}
            </>
        );
    }

    return (
        <>
            <ContextMenu>
                <ContextMenuTrigger asChild>{triggerOverride ?? scriptCard}</ContextMenuTrigger>
                <ContextMenuContent className="bg-white dark:bg-neutral-800 dark:text-white dark:border-neutral-700">
                    {extraMenuItems && (
                        <>
                            {extraMenuItems}
                            <ContextMenuSeparator className="dark:bg-neutral-700" />
                        </>
                    )}
                    <ContextMenuItem
                        onClick={handleExecuteClick}
                        className="cursor-pointer hover:bg-gray-100 dark:hover:bg-neutral-700"
                    >
                        <Play className="w-4 h-4 mr-2" />
                        Execute
                    </ContextMenuItem>

                    {!isHistory && !locked && (
                        <ContextMenuItem
                            onClick={handleEditClick}
                            className="cursor-pointer hover:bg-gray-100 dark:hover:bg-neutral-700"
                        >
                            <Edit className="w-4 h-4 mr-2" />
                            Edit
                        </ContextMenuItem>
                    )}

                    {!isHistory && !hideDuplicate && (
                        <ContextMenuItem
                            onClick={handleDuplicate}
                            className="cursor-pointer hover:bg-gray-100 dark:hover:bg-neutral-700"
                        >
                            <Copy className="w-4 h-4 mr-2" />
                            Duplicate
                        </ContextMenuItem>
                    )}
                    {script.id != null && (
                        <>
                            <ContextMenuSeparator className="dark:bg-neutral-700" />
                            <ContextMenuItem
                                onClick={() => setIsAssignTagOpen(true)}
                                className="cursor-pointer hover:bg-gray-100 dark:hover:bg-neutral-700"
                            >
                                <Tag className="w-4 h-4 mr-2" />
                                Tag Assignment
                            </ContextMenuItem>
                            <ScriptTagClipboardItems
                                scriptId={script.id}
                                assignedTags={script.assignedTags}
                            />
                            {!hidePin && (
                                <PinContextMenuItem kind="script" targetId={script.id} />
                            )}
                        </>
                    )}

                    {!isHistory && !locked && (
                        <>
                            <ContextMenuSeparator className="dark:bg-neutral-700" />
                            <MoveToFolderMenu
                                scriptId={script.id!}
                                currentFolderId={parentFolderId}
                            />
                            <ContextMenuItem
                                onClick={() => navigator.clipboard.writeText(`[item#${script.id}]`)}
                                className="cursor-pointer hover:bg-gray-100 dark:hover:bg-neutral-700 pr-4"
                            >
                                <Link className="w-4 h-4 mr-2" />
                                Copy as Markdown Reference
                            </ContextMenuItem>
                            {!hideDelete && (
                                <>
                                    <ContextMenuSeparator className="dark:bg-neutral-700" />
                                    <ContextMenuItem
                                        onClick={handleDeleteClick}
                                        className="cursor-pointer hover:bg-red-100 dark:hover:bg-red-900/20 text-red-600 dark:text-red-400"
                                    >
                                        <Trash className="w-4 h-4 mr-2" />
                                        Delete
                                    </ContextMenuItem>
                                </>
                            )}
                        </>
                    )}
                </ContextMenuContent>
            </ContextMenu>
            {dialogs}
            {script.id != null && (
                <AssignTagDialog
                    open={isAssignTagOpen}
                    onOpenChange={setIsAssignTagOpen}
                    scriptId={script.id}
                    scriptName={script.name}
                    assignedTags={script.assignedTags}
                />
            )}
        </>
    );
}
