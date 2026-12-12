import NameTagDisplay from "@/lib/NameTagDisplay";
import type { ScriptPinPlacement } from "./deletePinnedScript";

/** A script name in running text, with a leading `[tag]` drawn as a badge. */
export function ScriptNameInSentence({ name }: { name: string }) {
    return (
        <span className="inline-flex items-center gap-2 align-middle">
            <NameTagDisplay name={name} />
        </span>
    );
}

/**
 * The script name is rendered the same way as a script row title: a leading
 * `[tag]` becomes a badge, and the rest of the name stays plain text.
 */
function pinLine(pin: ScriptPinPlacement): string {
    return pin.workspaceName ? `${pin.workspaceName} - Current Pin` : "Current Pin";
}

export default function DeleteConfirmMessage({
    name,
    pins,
}: {
    name: string;
    pins: ScriptPinPlacement[];
}) {
    const heading = pins.length === 1 ? "It has the following pin:" : "It has the following pins:";
    return (
        <>
            <span>
                Are you sure you want to delete &quot;
                <ScriptNameInSentence name={name} />
                &quot;?
            </span>
            {pins.length > 0 && (
                <>
                    <span className="mt-2 block">{heading}</span>
                    <ul className="mt-1 list-disc pl-5">
                        {pins.map((pin) => (
                            <li key={pin.id}>{pinLine(pin)}</li>
                        ))}
                    </ul>
                </>
            )}
        </>
    );
}

/** The server message quotes the raw script name. Draw that name as a title. */
export function QuotedScriptMessage({
    message,
    scriptName,
}: {
    message: string;
    scriptName: string;
}) {
    const quoted = `"${scriptName}"`;
    if (!message.startsWith(quoted)) return <>{message}</>;
    return (
        <>
            &quot;
            <ScriptNameInSentence name={scriptName} />
            &quot;
            {message.slice(quoted.length)}
        </>
    );
}
