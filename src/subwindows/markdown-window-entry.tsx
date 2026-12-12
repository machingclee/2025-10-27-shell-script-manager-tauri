import React, { useEffect, useState } from "react";
import ReactDOM from "react-dom/client";
import { Provider } from "react-redux";
import { store } from "../store/store";
import MarkdownEditor from "../app-component/ScriptsColumn/MarkdownEditor";
import { useAppSelector, useAppDispatch } from "../store/hooks";
import configSlice from "../store/slices/configSlice";
import { invoke } from "@tauri-apps/api/core";
import { getCurrentWindow } from "@tauri-apps/api/window";
import "../index.css";
import { StyledEngineProvider } from "@mui/material/styles";
import { isExternalHref, openExternalLink } from "../lib/openExternalLink";
import { useHistoryShortcuts } from "../hooks/useHistoryShortcuts";
import { TauriClickToComponent } from "../components/TauriClickToComponent";

// Intercept all link clicks and open them in the default browser
document.addEventListener("click", (e) => {
    const target = (e.target as HTMLElement).closest("a");
    if (!target) return;
    const href = target.getAttribute("href");
    if (!isExternalHref(href)) return;
    e.preventDefault();
    openExternalLink(href!).catch(console.error);
});

// In production (Tauri), the sub-window HTML sits at a different depth so
// Monaco workers can't resolve relative to the root by default.
// Point them at the monacoeditorwork/ folder that vite-plugin-monaco-editor emits.
if (!import.meta.env.DEV) {
    (window as any).MonacoEnvironment = {
        getWorkerUrl(_moduleId: string, _label: string) {
            return "../../monacoeditorwork/editor.worker.bundle.js";
        },
    };
}

function MarkdownWindowContent() {
    const dispatch = useAppDispatch();
    const [scriptId, setScriptId] = useState<number | undefined>(undefined);
    const backendPort = useAppSelector((s) => s.config.backendPort);
    // Cmd+Z outside the Monaco editor must undo the library change, and this
    // window has to hear about undos applied in the main window too.
    useHistoryShortcuts();
    // Fetch backend port on mount (only in production, dev uses default 7070)
    useEffect(() => {
        if (!import.meta.env.DEV) {
            const fetchBackendPort = async () => {
                try {
                    const port = await invoke<number>("get_backend_port");
                    dispatch(configSlice.actions.setBackendPort(port));
                } catch (error) {
                    console.error("[Markdown Window] Failed to get backend port:", error);
                }
            };
            fetchBackendPort();
        }
    }, [dispatch]);

    useEffect(() => {
        // Get scriptId and editMode from URL query parameters
        const params = new URLSearchParams(window.location.search);
        const id = params.get("scriptId");
        if (id) {
            setScriptId(parseInt(id, 10));
        }
    }, []);

    // Apply macOS title bar flags for smooth fullscreen transitions.
    // Must run before the window is revealed (html.ready) so any AppKit
    // style-mask changes are invisible to the user.
    useEffect(() => {
        invoke("setup_subwindow_appearance", { label: getCurrentWindow().label }).catch(
            console.error
        );
    }, []);

    // Dark is the only supported theme. Reveal the window only after the first
    // paint so the user never sees the placeholder background.
    useEffect(() => {
        document.documentElement.classList.add("dark");
        const root = document.getElementById("root");
        if (root) root.style.removeProperty("background");
        document.documentElement.classList.add("ready");
    }, []);

    return (
        <div className="h-screen w-screen flex flex-col bg-neutral-800 rounded-xl overflow-hidden border border-neutral-700">
            <div className="flex-1 overflow-hidden">
                {scriptId ? (
                    <MarkdownEditor scriptId={scriptId} port={backendPort} />
                ) : (
                    <div style={{ padding: "20px" }}>Waiting for script ID...</div>
                )}
            </div>
        </div>
    );
}

ReactDOM.createRoot(document.getElementById("root") as HTMLElement).render(
    <React.StrictMode>
        {import.meta.env.DEV && <TauriClickToComponent />}
        <StyledEngineProvider injectFirst>
            <Provider store={store}>
                <MarkdownWindowContent />
            </Provider>
        </StyledEngineProvider>
    </React.StrictMode>
);
