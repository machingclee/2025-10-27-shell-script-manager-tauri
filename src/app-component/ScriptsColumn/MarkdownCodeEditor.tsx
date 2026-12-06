import { useRef, useCallback, useEffect, useMemo } from "react";
import Editor, { loader } from "@monaco-editor/react";
import type { editor as MonacoEditorNS } from "monaco-editor";
import * as monaco from "monaco-editor";
import { registerMarkdownEditorBehaviors } from "@/lib/registerMonacoPasteHandler";

// Use the locally-installed monaco-editor (offline / Tauri)
loader.config({ monaco });

export interface MarkdownCodeEditorProps {
    editContent: string;
    fontSize: number;
    /** Saved scroll position to restore when the editor first mounts. */
    savedScrollTop: number;
    /** Ref to be populated with the Monaco editor instance after mount. */
    editorRef: React.MutableRefObject<MonacoEditorNS.IStandaloneCodeEditor | null>;
    /** Whether the editor pane is currently visible (not hidden via display:none). */
    isVisible?: boolean;
    onChange: (value: string) => void;
    /** Called when the user double-clicks a line; triggers preview scroll+flash. */
    onScrollPreviewToLine: (lineNum: number, flash: boolean) => void;
}

export default function MarkdownCodeEditor({
    editContent,
    fontSize,
    savedScrollTop,
    editorRef,
    isVisible = true,
    onChange,
    onScrollPreviewToLine,
}: MarkdownCodeEditorProps) {
    const wrapperRef = useRef<HTMLDivElement>(null);
    // Keep a stable ref so handleEditorMount (which captures on first mount)
    // always calls the latest version of onScrollPreviewToLine.
    const onScrollRef = useRef(onScrollPreviewToLine);
    onScrollRef.current = onScrollPreviewToLine;

    const layoutEditor = useCallback(() => {
        const editor = editorRef.current;
        const wrapper = wrapperRef.current;
        if (!editor || !wrapper) return;
        const width = wrapper.clientWidth;
        const height = wrapper.clientHeight;
        if (width > 0 && height > 0) {
            editor.layout({ width, height });
        }
    }, [editorRef]);

    // Observe the outer wrapper so split-pane drags, window resizes, and
    // display:none -> visible transitions in WKWebView always re-layout Monaco
    // with exact non-zero dimensions.
    useEffect(() => {
        const wrapper = wrapperRef.current;
        if (!wrapper) return;
        const observer = new ResizeObserver(() => {
            layoutEditor();
        });
        observer.observe(wrapper);
        return () => observer.disconnect();
    }, [layoutEditor]);

    // When the editor transitions from hidden (display:none) to visible (e.g.
    // preview -> mixed/plain, or switching back to this tab), force font
    // remeasurement and layout passes after WebKit finishes painting.
    useEffect(() => {
        if (!isVisible) return;
        let raf2 = -1;
        const raf1 = requestAnimationFrame(() => {
            monaco.editor.remeasureFonts();
            layoutEditor();
            raf2 = requestAnimationFrame(() => {
                layoutEditor();
            });
        });
        const timer = window.setTimeout(() => {
            layoutEditor();
        }, 60);
        return () => {
            cancelAnimationFrame(raf1);
            cancelAnimationFrame(raf2);
            window.clearTimeout(timer);
        };
    }, [isVisible, layoutEditor]);

    // Clear ref after unmount (runs after parent's useLayoutEffect unmount
    // cleanup has already read getScrollTop()).
    useEffect(() => {
        return () => {
            editorRef.current = null;
        };
    }, [editorRef]);

    const handleEditorMount = useCallback(
        (editorInstance: MonacoEditorNS.IStandaloneCodeEditor) => {
            editorRef.current = editorInstance;

            // Measure the actual wrapper dimensions immediately and after paint
            // so Monaco never stays stuck at 5x5 on initial open.
            monaco.editor.remeasureFonts();
            layoutEditor();
            requestAnimationFrame(() => {
                layoutEditor();
                if (savedScrollTop) {
                    editorInstance.setScrollTop(savedScrollTop);
                }
            });

            registerMarkdownEditorBehaviors(editorInstance, {
                onDoubleClickLine: (line) => onScrollRef.current(line, true),
            });
        },
        // savedScrollTop and onScrollPreviewToLine are both stable at mount time
        // eslint-disable-next-line react-hooks/exhaustive-deps
        [layoutEditor]
    );

    const editorOptions = useMemo<MonacoEditorNS.IStandaloneEditorConstructionOptions>(
        () => ({
            automaticLayout: true,
            fontSize,
            lineHeight: fontSize * 1.5,
            fontFamily: '"Fira code", "Fira Mono", Consolas, Menlo, Courier, monospace',
            wordWrap: "on",
            minimap: { enabled: false },
            scrollBeyondLastLine: false,
            renderWhitespace: "none",
            overviewRulerLanes: 0,
            hideCursorInOverviewRuler: true,
            scrollbar: { vertical: "auto", horizontal: "hidden" },
            padding: { top: 16, bottom: 16 },
            lineNumbers: "off",
            glyphMargin: false,
            folding: false,
            tabSize: 2,
            insertSpaces: true,
            detectIndentation: false,
            contextmenu: false,
            quickSuggestions: false,
            suggestOnTriggerCharacters: false,
            wordBasedSuggestions: "off",
            parameterHints: { enabled: false },
            // Disable Monaco's custom accessibility textarea input path so
            // that CJK IME composition (e.g. 倉頡) is handled natively by
            // the browser — prevents the double-text duplication bug.
            accessibilitySupport: "off",
        }),
        [fontSize]
    );

    return (
        <div ref={wrapperRef} className="h-full w-full overflow-hidden bg-[#1e1e1e] relative">
            <Editor
                width="100%"
                height="100%"
                className="h-full"
                defaultLanguage="markdown"
                value={editContent}
                theme="vs-dark"
                onMount={handleEditorMount}
                onChange={(value) => onChange(value ?? "")}
                options={editorOptions}
            />
        </div>
    );
}
