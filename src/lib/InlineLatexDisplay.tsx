import { useMemo } from "react";
import { parseInlineLatexSegments, renderLatexToSvgHtml } from "./inlineLatex";

/**
 * Renders a single-line text label with inline LaTeX (`$...$` / `$$...$$`)
 * converted to MathJax SVGs. Always wraps output in a single `<span>` so parent
 * flex containers with `gap` never split text and math into separate flex items.
 */
export default function InlineLatex({
    text,
    className,
}: {
    text: string;
    className?: string;
}) {
    const rendered = useMemo(() => {
        if (!text || !text.includes("$")) return null;
        const segments = parseInlineLatexSegments(text);
        if (!segments.some((s) => s.type === "math")) return null;

        return segments.map((seg, idx) => {
            if (seg.type === "text") {
                return <span key={idx}>{seg.value}</span>;
            }
            const svgHtml = renderLatexToSvgHtml(seg.value);
            if (!svgHtml) {
                return <span key={idx}>{seg.raw}</span>;
            }
            return <span key={idx} dangerouslySetInnerHTML={{ __html: svgHtml }} />;
        });
    }, [text]);

    if (!rendered) {
        return className ? <span className={className}>{text}</span> : <>{text}</>;
    }

    return <span className={className}>{rendered}</span>;
}
