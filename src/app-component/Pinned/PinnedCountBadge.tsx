import { cn } from "@/lib/utils";

/**
 * The count pill used by the pinned popover. A count reads as a badge instead of
 * a stray number at the end of a row, and it stays the same width for 1 and 12.
 *
 * Pass `className` to reposition/resize it — e.g. the pinned-folder rows pin it to
 * the upper-right corner of the folder icon.
 */
export default function PinnedCountBadge({
    count,
    label,
    className,
}: {
    count: number;
    /** Accessible/tooltip label; defaults to "<n> items". */
    label?: string;
    className?: string;
}) {
    const text = label ?? `${count} ${count === 1 ? "item" : "items"}`;
    return (
        <span
            aria-label={text}
            title={text}
            className={cn(
                "inline-flex h-4 min-w-[1rem] flex-shrink-0 items-center justify-center rounded-full bg-gray-200 px-1.5 text-[10px] font-semibold leading-none tabular-nums text-gray-600 dark:bg-neutral-600 dark:text-neutral-200",
                className
            )}
        >
            {count}
        </span>
    );
}
