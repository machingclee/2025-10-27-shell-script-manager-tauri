import { useState } from "react";
import type React from "react";
import { FolderPlus, Pencil, Plus, Trash2 } from "lucide-react";
import {
    ContextMenu,
    ContextMenuContent,
    ContextMenuItem,
    ContextMenuSeparator,
    ContextMenuTrigger,
} from "@/components/ui/context-menu";
import {
    Dialog,
    DialogContent,
    DialogHeader,
    DialogTitle,
    DialogDescription,
    DialogFooter,
} from "@/components/ui/dialog";
import { Label } from "@/components/ui/label";
import { Input } from "@/components/ui/input";
import { Button } from "@/components/ui/button";
import { Textarea } from "@/components/ui/textarea";
import {
    AlertDialog,
    AlertDialogContent,
    AlertDialogHeader,
    AlertDialogTitle,
    AlertDialogDescription,
    AlertDialogFooter,
    AlertDialogCancel,
    AlertDialogAction,
} from "@/components/ui/alert-dialog";
import { ScriptsFolderResponse } from "@/types/dto";
import { folderApi } from "@/store/api/folderApi";
import { scriptApi } from "@/store/api/scriptApi";
import { AddMarkdownDialog } from "../FolderColumn/Dialog/AddMarkdownDialog";
import PinContextMenuItem from "../Pinned/PinContextMenuItem";

/**
 * Right-click menu of a script folder (add markdown, add script, create
 * subfolder, pin, rename, delete) plus the dialogs those actions open.
 *
 * The pinned popover reuses this with `hideDelete` and `hidePin` so a pinned
 * folder has the same menu without a way to delete or re-pin the folder itself.
 */
export default function ScriptFolderContextMenu({
    folder,
    children,
    extraMenuItems,
    hideDelete = false,
    hidePin = false,
}: {
    folder: ScriptsFolderResponse;
    children: React.ReactElement;
    /** Extra entries shown at the top of the menu, followed by a separator. */
    extraMenuItems?: React.ReactNode;
    hideDelete?: boolean;
    /** Omit the Pin entry (the pinned popover already shows the folder). */
    hidePin?: boolean;
}) {
    const [deleteFolder] = folderApi.endpoints.deleteFolder.useMutation();
    const [updateFolder] = folderApi.endpoints.updateFolder.useMutation();
    const [createSubfolder] = folderApi.endpoints.createSubfolder.useMutation();
    const [createScript] = scriptApi.endpoints.createScript.useMutation();
    const [createMarkdownScript] = scriptApi.endpoints.createMarkdownScript.useMutation();

    const [isRenameOpen, setIsRenameOpen] = useState(false);
    const [isDeleteOpen, setIsDeleteOpen] = useState(false);
    const [isCreateSubfolderOpen, setIsCreateSubfolderOpen] = useState(false);
    const [isAddScriptOpen, setIsAddScriptOpen] = useState(false);
    const [isAddMarkdownOpen, setIsAddMarkdownOpen] = useState(false);
    const [markdownName, setMarkdownName] = useState("");
    const [markdownContent, setMarkdownContent] = useState("");
    const [newName, setNewName] = useState(folder.name);
    const [subfolderName, setSubfolderName] = useState("");
    const [scriptName, setScriptName] = useState("");
    const [scriptCommand, setScriptCommand] = useState("");

    const handleRename = () => {
        updateFolder({
            id: folder.id,
            ordering: folder.ordering,
            createdAt: folder.createdAt!,
            createdAtHk: folder.createdAtHk!,
            systemLevel: folder.systemLevel ?? "USER",
            name: newName,
        });
        setIsRenameOpen(false);
    };

    const handleDelete = () => {
        deleteFolder(folder.id);
        setIsDeleteOpen(false);
    };

    const handleCreateSubfolder = async () => {
        if (!subfolderName.trim()) return;
        await createSubfolder({ parentFolderId: folder.id, name: subfolderName });
        setSubfolderName("");
        setIsCreateSubfolderOpen(false);
    };

    const handleAddScript = async () => {
        if (!scriptName.trim() || !scriptCommand.trim()) return;
        await createScript({
            name: scriptName,
            content: scriptCommand,
            folderId: folder.id,
        });
        setScriptName("");
        setScriptCommand("");
        setIsAddScriptOpen(false);
    };

    const handleAddMarkdown = async () => {
        if (!markdownName.trim()) return;
        await createMarkdownScript({
            name: markdownName,
            content: markdownContent,
            folderId: folder.id,
        });
        setMarkdownName("");
        setMarkdownContent("");
        setIsAddMarkdownOpen(false);
    };

    return (
        <>
            <ContextMenu>
                <ContextMenuTrigger asChild>{children}</ContextMenuTrigger>
                <ContextMenuContent className="bg-white dark:bg-neutral-800 dark:border-neutral-700">
                    {extraMenuItems && (
                        <>
                            {extraMenuItems}
                            <ContextMenuSeparator className="dark:bg-neutral-700" />
                        </>
                    )}
                    <ContextMenuItem
                        className="dark:hover:bg-neutral-700 dark:focus:bg-neutral-700"
                        onClick={() => {
                            setMarkdownName("");
                            setMarkdownContent("");
                            setIsAddMarkdownOpen(true);
                        }}
                    >
                        <Plus className="w-4 h-4 mr-2" />
                        Add Markdown
                    </ContextMenuItem>
                    <ContextMenuItem
                        className="dark:hover:bg-neutral-700 dark:focus:bg-neutral-700"
                        onClick={() => {
                            setScriptName("");
                            setScriptCommand("");
                            setIsAddScriptOpen(true);
                        }}
                    >
                        <Plus className="w-4 h-4 mr-2" />
                        Add Script
                    </ContextMenuItem>
                    {!folder.parentFolder && (
                        <ContextMenuItem
                            className="dark:hover:bg-neutral-700 dark:focus:bg-neutral-700"
                            onClick={(e) => {
                                e.stopPropagation();
                                setSubfolderName("");
                                setIsCreateSubfolderOpen(true);
                            }}
                        >
                            <FolderPlus className="w-4 h-4 mr-2" />
                            Create Subfolder
                        </ContextMenuItem>
                    )}
                    {!hidePin && (
                        <PinContextMenuItem kind="folder" targetId={folder.id} />
                    )}
                    <ContextMenuItem
                        className="dark:hover:bg-neutral-700 dark:focus:bg-neutral-700"
                        onClick={() => {
                            setNewName(folder.name);
                            setIsRenameOpen(true);
                        }}
                    >
                        <Pencil className="w-4 h-4 mr-2" />
                        Rename
                    </ContextMenuItem>
                    {!hideDelete && (
                        <ContextMenuItem
                            onClick={() => setIsDeleteOpen(true)}
                            className="text-red-600 focus:text-red-600 dark:text-red-400 dark:focus:text-red-400 dark:hover:bg-neutral-700 dark:focus:bg-neutral-700"
                        >
                            <Trash2 className="w-4 h-4 mr-2" />
                            Delete
                        </ContextMenuItem>
                    )}
                </ContextMenuContent>
            </ContextMenu>

            <Dialog open={isRenameOpen} onOpenChange={setIsRenameOpen}>
                <DialogContent className="bg-white text-black dark:bg-neutral-800 dark:text-white dark:border-neutral-700">
                    <DialogHeader>
                        <DialogTitle>Rename Folder</DialogTitle>
                        <DialogDescription>Enter a new name for "{folder.name}".</DialogDescription>
                    </DialogHeader>
                    <div className="grid gap-4 py-4">
                        <div className="grid gap-2">
                            <Label htmlFor="folder-name">Folder Name</Label>
                            <Input
                                id="folder-name"
                                value={newName}
                                onChange={(e) => setNewName(e.target.value)}
                                placeholder="Folder name"
                                autoFocus
                                onKeyDown={(e) => {
                                    if (e.key === "Enter" && newName.trim()) {
                                        handleRename();
                                    }
                                }}
                            />
                        </div>
                    </div>
                    <DialogFooter>
                        <Button variant="outline" onClick={() => setIsRenameOpen(false)}>
                            Cancel
                        </Button>
                        <Button onClick={handleRename} disabled={!newName}>
                            Rename
                        </Button>
                    </DialogFooter>
                </DialogContent>
            </Dialog>

            {!hideDelete && (
                <AlertDialog open={isDeleteOpen} onOpenChange={setIsDeleteOpen}>
                    <AlertDialogContent className="bg-white text-black dark:bg-neutral-800 dark:text-white dark:border-neutral-700">
                        <AlertDialogHeader>
                            <AlertDialogTitle>Delete Folder?</AlertDialogTitle>
                            <AlertDialogDescription>
                                Are you sure you want to delete "{folder.name}"? This will also
                                delete all scripts in this folder.
                            </AlertDialogDescription>
                        </AlertDialogHeader>
                        <AlertDialogFooter>
                            <AlertDialogCancel>Cancel</AlertDialogCancel>
                            <AlertDialogAction
                                onClick={handleDelete}
                                className="bg-red-600 hover:bg-red-700"
                            >
                                Delete
                            </AlertDialogAction>
                        </AlertDialogFooter>
                    </AlertDialogContent>
                </AlertDialog>
            )}

            <Dialog open={isCreateSubfolderOpen} onOpenChange={setIsCreateSubfolderOpen}>
                <DialogContent className="bg-white text-black dark:bg-neutral-800 dark:text-white dark:border-neutral-700">
                    <DialogHeader>
                        <DialogTitle>Create Subfolder</DialogTitle>
                        <DialogDescription>
                            Create a new subfolder inside "{folder.name}".
                        </DialogDescription>
                    </DialogHeader>
                    <div className="grid gap-4 py-4">
                        <div className="grid gap-2">
                            <Label htmlFor="subfolder-name">Subfolder Name</Label>
                            <Input
                                id="subfolder-name"
                                value={subfolderName}
                                onChange={(e) => setSubfolderName(e.target.value)}
                                placeholder="Subfolder name"
                                autoFocus
                                onKeyDown={(e) => {
                                    if (e.key === "Enter") {
                                        e.preventDefault();
                                        if (subfolderName.trim()) {
                                            handleCreateSubfolder();
                                        }
                                    }
                                }}
                            />
                        </div>
                    </div>
                    <DialogFooter>
                        <Button variant="outline" onClick={() => setIsCreateSubfolderOpen(false)}>
                            Cancel
                        </Button>
                        <Button onClick={handleCreateSubfolder} disabled={!subfolderName.trim()}>
                            Create
                        </Button>
                    </DialogFooter>
                </DialogContent>
            </Dialog>

            <AddMarkdownDialog
                isAddMarkdownOpen={isAddMarkdownOpen}
                setIsAddMarkdownOpen={setIsAddMarkdownOpen}
                folder={folder}
                markdownName={markdownName}
                setMarkdownName={setMarkdownName}
                markdownContent={markdownContent}
                setMarkdownContent={setMarkdownContent}
                handleAddMarkdown={handleAddMarkdown}
            />

            <Dialog open={isAddScriptOpen} onOpenChange={setIsAddScriptOpen}>
                <DialogContent className="bg-white text-black dark:bg-neutral-800 dark:text-white dark:border-neutral-700 max-w-5xl">
                    <DialogHeader>
                        <DialogTitle>Add Script to "{folder.name}"</DialogTitle>
                        <DialogDescription>
                            Create a new script inside this folder.
                        </DialogDescription>
                    </DialogHeader>
                    <div className="grid gap-4 py-4">
                        <div className="grid gap-2">
                            <Label htmlFor="script-name">Name</Label>
                            <Input
                                className="bg-[rgba(0,0,0,0.05)] border-[rgba(0,0,0,0.1)] dark:bg-[rgba(255,255,255,0.05)] dark:border-[rgba(255,255,255,0.1)] dark:text-white"
                                id="script-name"
                                value={scriptName}
                                onChange={(e) => setScriptName(e.target.value)}
                                placeholder="Script name"
                            />
                        </div>
                        <div className="grid gap-2">
                            <Label htmlFor="script-command">Command</Label>
                            <Textarea
                                id="script-command"
                                value={scriptCommand}
                                onChange={(e) => setScriptCommand(e.target.value)}
                                placeholder="Command to execute"
                                rows={18}
                                className="font-mono text-sm bg-[rgba(0,0,0,0.05)] border-[rgba(0,0,0,0.1)] dark:bg-[rgba(255,255,255,0.05)] dark:border-[rgba(255,255,255,0.1)] dark:text-white resize-none"
                            />
                        </div>
                    </div>
                    <DialogFooter>
                        <Button variant="outline" onClick={() => setIsAddScriptOpen(false)}>
                            Cancel
                        </Button>
                        <Button
                            onClick={handleAddScript}
                            disabled={!scriptName.trim() || !scriptCommand.trim()}
                        >
                            Create Script
                        </Button>
                    </DialogFooter>
                </DialogContent>
            </Dialog>
        </>
    );
}
