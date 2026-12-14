import { unified } from "unified";
import rehypeMathjax from "rehype-mathjax";
import rehypeStringify from "rehype-stringify";

export type InlineLatexSegment =
    | { type: "text"; value: string }
    | { type: "math"; value: string; raw: string };

const MAX_CACHE_SIZE = 500;
const svgHtmlCache = new Map<string, string>();

let mathjaxProcessor: ReturnType<typeof createMathjaxProcessor> | null = null;

function createMathjaxProcessor() {
    return unified().use(rehypeMathjax).use(rehypeStringify);
}

function getMathjaxProcessor() {
    if (!mathjaxProcessor) {
        mathjaxProcessor = createMathjaxProcessor();
    }
    return mathjaxProcessor;
}

export function escapeHtml(text: string): string {
    return text
        .replace(/&/g, "&amp;")
        .replace(/</g, "&lt;")
        .replace(/>/g, "&gt;")
        .replace(/"/g, "&quot;")
        .replace(/'/g, "&#039;");
}

function isEscaped(text: string, index: number): boolean {
    let backslashes = 0;
    for (let i = index - 1; i >= 0 && text[i] === "\\"; i--) {
        backslashes++;
    }
    return backslashes % 2 === 1;
}

/**
 * Splits a single-line title/label into plain-text and inline-LaTeX segments.
 * Supports `$...$` and `$$...$$` (both rendered inline for titles).
 * Non-math text is left completely untouched so markdown punctuation like `_`
 * or `*` is never misinterpreted.
 */
export function parseInlineLatexSegments(text: string): InlineLatexSegment[] {
    if (!text || !text.includes("$")) {
        return text ? [{ type: "text", value: text }] : [];
    }

    const segments: InlineLatexSegment[] = [];
    let textBuffer = "";
    let i = 0;

    const flushText = () => {
        if (textBuffer) {
            segments.push({ type: "text", value: textBuffer });
            textBuffer = "";
        }
    };

    while (i < text.length) {
        // Escaped dollar sign outside math: render literal `$`
        if (text[i] === "\\" && i + 1 < text.length && text[i + 1] === "$") {
            textBuffer += "$";
            i += 2;
            continue;
        }

        if (text[i] === "$") {
            const isDouble = i + 1 < text.length && text[i + 1] === "$";
            const delimiter = isDouble ? "$$" : "$";
            const contentStart = i + delimiter.length;

            // Find matching unescaped closing delimiter
            let closeIdx = -1;
            let searchFrom = contentStart;
            while (searchFrom < text.length) {
                const candidate = text.indexOf(delimiter, searchFrom);
                if (candidate === -1) break;
                if (!isEscaped(text, candidate)) {
                    closeIdx = candidate;
                    break;
                }
                searchFrom = candidate + 1;
            }

            if (closeIdx !== -1) {
                const inner = text.slice(contentStart, closeIdx);
                const trimmed = inner.trim();
                if (trimmed.length > 0 && !inner.includes("\n")) {
                    flushText();
                    const raw = text.slice(i, closeIdx + delimiter.length);
                    segments.push({ type: "math", value: trimmed, raw });
                    i = closeIdx + delimiter.length;
                    continue;
                }
            }
        }

        textBuffer += text[i];
        i++;
    }

    flushText();
    return segments;
}

/**
 * Renders a single inline LaTeX expression to `<mjx-container ...><svg ...>...</svg></mjx-container>` HTML.
 * Results are cached in memory for fast re-renders.
 */
export function renderLatexToSvgHtml(latex: string): string | null {
    const cached = svgHtmlCache.get(latex);
    if (cached !== undefined) return cached;

    try {
        const processor = getMathjaxProcessor();
        const tree: any = {
            type: "root",
            children: [
                {
                    type: "element",
                    tagName: "span",
                    properties: { className: ["math-inline"] },
                    children: [{ type: "text", value: latex }],
                },
            ],
        };
        const transformed: any = processor.runSync(tree);
        const mjxNode = transformed?.children?.find(
            (child: any) => child?.type === "element" && child.tagName === "mjx-container"
        );
        if (!mjxNode) return null;

        const html = String(
            processor.stringify({ type: "root", children: [mjxNode] } as any)
        );
        if (svgHtmlCache.size >= MAX_CACHE_SIZE) {
            const oldestKey = svgHtmlCache.keys().next().value;
            if (oldestKey !== undefined) svgHtmlCache.delete(oldestKey);
        }
        svgHtmlCache.set(latex, html);
        return html;
    } catch {
        return null;
    }
}

/**
 * Converts a string containing optional inline LaTeX (`$...$` / `$$...$$`) into safe HTML.
 * Plain text segments are HTML-escaped; math segments become MathJax SVGs.
 */
export function renderInlineLatexToHtml(text: string): string {
    if (!text) return "";
    if (!text.includes("$")) return escapeHtml(text);

    const segments = parseInlineLatexSegments(text);
    return segments
        .map((seg) => {
            if (seg.type === "text") return escapeHtml(seg.value);
            const svgHtml = renderLatexToSvgHtml(seg.value);
            return svgHtml ?? escapeHtml(seg.raw);
        })
        .join("");
}
