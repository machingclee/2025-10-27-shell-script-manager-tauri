/**
 * Remark plugin: treat `$$…$$` written on a single line as display math.
 *
 * `remark-math` only emits a display `math` node for the fenced form, where the
 * opening `$$` is alone on its line:
 *
 *     $$
 *     E = mc^2
 *     $$
 *
 * The single-line form people actually type — `$$E = mc^2$$` — parses as
 * *inline* math, so `rehype-mathjax` emits an `mjx-container` without
 * `display="true"`. Both pipelines style that container `inline-block`, so the
 * equation sits wherever the text flow drops it instead of being centered.
 *
 * This plugin rewrites those inline nodes into the same `math` nodes
 * `remark-math` builds for fenced display math (a `<pre>` holding
 * `<code class="language-math math-display">`, which `rehype-mathjax` then
 * replaces with a centered `<mjx-container display="true">`).
 *
 * Only a run that is the whole content of its paragraph is promoted: the
 * paragraph is unwrapped so the equation becomes a real block, the same shape
 * fenced math produces. A run that shares its line with text stays inline math
 * (a display block inside a `<p>` is invalid HTML and re-splits the paragraph).
 */

/** Source text the node was parsed from; `position` carries the offsets. */
function rawSource(node: any, source: string): string | null {
    const start = node?.position?.start?.offset;
    const end = node?.position?.end?.offset;
    if (typeof start !== "number" || typeof end !== "number") return null;
    return source.slice(start, end);
}

/** True for `$$…$$` — remark-math drops the delimiters when it builds the node. */
function isDoubleDollarMath(node: any, source: string): boolean {
    if (node?.type !== "inlineMath") return false;
    const raw = rawSource(node, source);
    return raw !== null && raw.length >= 4 && raw.startsWith("$$") && raw.endsWith("$$");
}

/** The mdast node `remark-math` produces for fenced (display) math. */
function displayMathNode(value: string, position: any): any {
    return {
        type: "math",
        meta: null,
        value,
        // Keep the source range so preview→editor navigation and line mapping
        // still work for the equation.
        position,
        data: {
            hName: "pre",
            hChildren: [
                {
                    type: "element",
                    tagName: "code",
                    properties: { className: ["language-math", "math-display"] },
                    children: [{ type: "text", value }],
                },
            ],
        },
    };
}

function isBlank(node: any): boolean {
    return node?.type === "text" && String(node.value ?? "").trim() === "";
}

function transformChildren(parent: any, source: string): void {
    if (!Array.isArray(parent.children)) return;

    parent.children = parent.children.flatMap((child: any) => {
        // A paragraph holding only display equations: drop the wrapper so the
        // equations are block-level siblings, matching the fenced form. Runs
        // that share a line with text are left alone — promoting those to a
        // block inside a <p> is invalid HTML and rehype-raw would re-split it.
        if (child?.type === "paragraph" && Array.isArray(child.children)) {
            const content = child.children.filter((node: any) => !isBlank(node));
            if (
                content.length > 0 &&
                content.every((node: any) => isDoubleDollarMath(node, source))
            ) {
                return content.map((node: any) =>
                    displayMathNode(node.value ?? "", node.position)
                );
            }
        }

        transformChildren(child, source);
        return [child];
    });
}

export function remarkDisplayMath() {
    return (tree: any, file: any) => {
        const source = typeof file?.value === "string" ? file.value : "";
        // Cheap bail-out: most notes contain no math at all.
        if (!source.includes("$$")) return;
        transformChildren(tree, source);
    };
}
