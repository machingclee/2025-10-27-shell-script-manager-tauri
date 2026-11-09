import { invoke } from "@tauri-apps/api/core";
import { toast } from "@/hooks/use-toast";

function errorMessage(error: unknown): string {
    if (typeof error === "string") return error;
    if (error instanceof Error && error.message) return error.message;
    return "Command failed";
}

/** Run a fenced shell block with the existing execute commands. */
export async function runShellBlock(command: string, inShell: boolean): Promise<void> {
    if (!command.trim()) {
        toast({ variant: "destructive", title: "Nothing to execute" });
        return;
    }
    try {
        if (inShell) {
            await invoke("execute_command_in_shell", { command });
            toast({ variant: "success", title: "Opened in a new shell", duration: 1800 });
            return;
        }
        const output = await invoke<string>("execute_command", { command });
        const description = output.trim();
        toast({
            variant: "success",
            title: "Executed",
            description: description
                ? description.length > 400
                    ? `${description.slice(0, 400)}…`
                    : description
                : undefined,
            duration: description ? 4000 : 1800,
        });
    } catch (error) {
        const message = errorMessage(error);
        toast({
            variant: "destructive",
            title: "Command failed",
            description: message.length > 500 ? `${message.slice(0, 500)}…` : message,
        });
    }
}
