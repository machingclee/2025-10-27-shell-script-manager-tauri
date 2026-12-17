// Learn more about Tauri commands at https://tauri.app/develop/calling-rust/

#[cfg(target_os = "macos")]
#[macro_use]
extern crate objc;

mod pdf_export;

use serde::Serialize;
use serde_json;
#[cfg(not(debug_assertions))]
use std::io::{BufRead, BufReader};
use std::process::{Child, Command};
#[cfg(not(debug_assertions))]
use std::process::Stdio;
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Arc, Mutex, OnceLock, RwLock};
use tauri::{Emitter, Manager};
use tauri_plugin_opener::OpenerExt;

pub static RT_HANDLE: OnceLock<tokio::runtime::Handle> = OnceLock::new();
pub static SPRING_BOOT_PROCESS: OnceLock<Arc<Mutex<Option<Child>>>> = OnceLock::new();
/// The port the frontend should talk to. A plain `OnceLock` cannot express a
/// restart: when the native binary crashes the supervisor relaunches it on a
/// fresh port and swaps this value, and the frontend picks the new port up on
/// its next health poll.
pub static BACKEND_PORT: OnceLock<Arc<RwLock<u16>>> = OnceLock::new();
/// A cold Spring Boot start opens the H2 database and runs Flyway before
/// `/health` can answer, and Tomcat accepts the connection while that happens.
/// A short client timeout therefore reports a busy-but-healthy backend as an
/// error, so probes wait long enough for the boot to finish.
const HEALTH_PROBE_TIMEOUT: std::time::Duration = std::time::Duration::from_secs(10);
/// How long a first launch may take before probe failures are shown as errors.
const FIRST_BOOT_GRACE: std::time::Duration = std::time::Duration::from_secs(60);
/// Flips once `/health` has answered successfully. After that point a crash
/// restart must surface its failures immediately instead of being hidden.
static BACKEND_EVER_HEALTHY: AtomicBool = AtomicBool::new(false);
/// Start of the first-boot grace window, set when the backend is launched.
static BACKEND_BOOT_STARTED: OnceLock<std::time::Instant> = OnceLock::new();
pub static BACKEND_LOGS: OnceLock<Arc<Mutex<Vec<String>>>> = OnceLock::new();
pub static CLEANUP_DONE: OnceLock<Arc<Mutex<bool>>> = OnceLock::new();
#[cfg(target_os = "macos")]
pub static APP_HANDLE: OnceLock<tauri::AppHandle> = OnceLock::new();

/// Raise all subwindows (non-main) to the front without stealing keyboard focus from the main
/// window. On macOS this uses NSWindow orderFront:, which is a purely visual raise.
/// Subwindows are raised in their existing front-to-back order (preserved), then
/// main is raised last so it ends up on top of everything.
#[tauri::command]
fn raise_subwindows(app: tauri::AppHandle) {
    let windows = app.webview_windows();

    #[cfg(target_os = "macos")]
    unsafe {
        use cocoa::base::nil;

        // Collect ns_window pointers for our subwindows.
        let mut subwindow_ptrs: Vec<cocoa::base::id> = Vec::new();
        let mut main_ptr: Option<cocoa::base::id> = None;
        for (label, window) in &windows {
            if let Ok(ptr) = window.ns_window() {
                let ptr = ptr as cocoa::base::id;
                if label == "main" {
                    main_ptr = Some(ptr);
                } else {
                    subwindow_ptrs.push(ptr);
                }
            }
        }

        // Ask NSApp for the current front-to-back window order.
        let ns_app: cocoa::base::id = msg_send![class!(NSApplication), sharedApplication];
        let ordered: cocoa::base::id = msg_send![ns_app, orderedWindows];
        let count: usize = msg_send![ordered, count];

        // Build a list of our subwindow pointers in their current front-to-back order.
        let mut ordered_subwindows: Vec<cocoa::base::id> = Vec::new();
        for i in 0..count {
            let ns_win: cocoa::base::id = msg_send![ordered, objectAtIndex: i];
            if subwindow_ptrs.contains(&ns_win) {
                ordered_subwindows.push(ns_win);
            }
        }

        // Raise subwindows back-to-front so their relative order is unchanged.
        for ns_win in ordered_subwindows.iter().rev() {
            let _: () = msg_send![*ns_win, orderFront: nil];
        }

        // Raise main window last — it ends up on top, subwindows sit below it.
        if let Some(ptr) = main_ptr {
            let _: () = msg_send![ptr, orderFront: nil];
        }
    }

    #[cfg(not(target_os = "macos"))]
    {
        for (label, window) in &windows {
            if label != "main" {
                let _ = window.set_focus();
            }
        }
        if let Some(main_window) = windows.get("main") {
            let _ = main_window.set_focus();
        }
    }
}

/// Close a child (non-main) window by label from the Rust side.
/// We spawn a separate async task so the actual window.close() executes AFTER the
/// WKScriptMessageHandler IPC callback has fully returned — calling close() from
/// within that callback causes a native SIGSEGV on macOS.
#[tauri::command]
async fn close_subwindow(app: tauri::AppHandle, label: String) -> Result<(), String> {
    tauri::async_runtime::spawn(async move {
        // Yield briefly so the IPC handler unwinds completely before the webview is destroyed.
        tokio::time::sleep(tokio::time::Duration::from_millis(10)).await;
        if let Some(window) = app.get_webview_window(&label) {
            window.close().ok();
        }
    });
    Ok(())
}

#[tauri::command]
async fn run_script(command: String) -> Result<(), String> {
    println!("Running script command in Terminal: {}", command);
    open_terminal_with_command(command);
    Ok(())
}

#[tauri::command]
async fn execute_command_in_shell(command: String) -> Result<(), String> {
    println!("Executing command in new shell: {}", command);
    open_terminal_and_keep_open(command);
    Ok(())
}

// #[tauri::command]
// async fn execute_command(command: String) -> Result<(), String> {
//     // Execute command silently without opening a Terminal window
//     let shell = if cfg!(target_os = "windows") {
//         "cmd"
//     } else {
//         "/bin/sh"
//     };

//     let arg_flag = if cfg!(target_os = "windows") {
//         "/C"
//     } else {
//         "-c"
//     };

//     Command::new(shell)
//         .arg(arg_flag)
//         .arg(&command)
//         .spawn()
//         .map_err(|e| format!("Failed to execute command '{}': {}", command, e))?;

//     Ok(())
// }

#[tauri::command]
async fn execute_command(command: String) -> Result<String, String> {
    println!("Executing command: {}", command);

    // Get the user's home directory
    let home = std::env::var("HOME").unwrap_or_else(|_| {
        dirs::home_dir()
            .map(|p| p.to_string_lossy().to_string())
            .unwrap_or_else(|| "/Users".to_string())
    });

    // Detect the user's shell from /etc/passwd or use zsh as default
    let shell = std::env::var("SHELL").unwrap_or_else(|_| {
        std::fs::read_to_string("/etc/passwd")
            .ok()
            .and_then(|content| {
                content.lines().find_map(|line| {
                    if line.contains(&home) {
                        line.split(':').last().map(|s| s.to_string())
                    } else {
                        None
                    }
                })
            })
            .unwrap_or_else(|| "/bin/zsh".to_string())
    });

    #[cfg(debug_assertions)]
    println!("Using shell: {} for command: {}", shell, command);

    // Build the command that sources the shell config files before running
    let wrapped_command = if shell.contains("zsh") {
        format!(
            "source ~/.zshrc 2>/dev/null; source ~/.zprofile 2>/dev/null; {}",
            command
        )
    } else if shell.contains("bash") {
        format!(
            "source ~/.bash_profile 2>/dev/null; source ~/.bashrc 2>/dev/null; {}",
            command
        )
    } else {
        command.clone()
    };

    let output = tokio::process::Command::new(&shell)
        .arg("-l") // Login shell
        .arg("-c")
        .arg(&wrapped_command)
        .env("HOME", &home) // Ensure HOME is set
        .env(
            "USER",
            std::env::var("USER").unwrap_or_else(|_| whoami::username()),
        )
        .output()
        .await
        .map_err(|e| format!("Failed to execute command: {}", e))?;

    let stdout = String::from_utf8_lossy(&output.stdout).to_string();
    let stderr = String::from_utf8_lossy(&output.stderr).to_string();

    #[cfg(debug_assertions)]
    {
        println!("Command executed: {}", command);
        if !stdout.is_empty() {
            println!("Output: {}", stdout);
        }
        if !stderr.is_empty() {
            eprintln!("Error: {}", stderr);
        }
    }

    // Return error if command failed
    if !output.status.success() {
        let error_msg = if !stderr.is_empty() {
            stderr
        } else if !stdout.is_empty() {
            stdout
        } else {
            format!("Command failed with exit code: {:?}", output.status.code())
        };
        return Err(error_msg);
    }

    // Return stdout on success
    Ok(stdout)
}

const BACKEND_LOG_LIMIT: usize = 300;

fn backend_logs() -> Arc<Mutex<Vec<String>>> {
    BACKEND_LOGS
        .get_or_init(|| Arc::new(Mutex::new(Vec::new())))
        .clone()
}

fn push_backend_log(line: impl Into<String>) {
    let line = line.into();
    println!("[backend] {}", line);
    if let Ok(mut logs) = backend_logs().lock() {
        logs.push(line);
        if logs.len() > BACKEND_LOG_LIMIT {
            let extra = logs.len() - BACKEND_LOG_LIMIT;
            logs.drain(0..extra);
        }
    }
}

fn snapshot_backend_logs() -> Vec<String> {
    backend_logs()
        .lock()
        .map(|logs| logs.clone())
        .unwrap_or_default()
}

fn note_status_change(key: &'static str, value: &str) {
    static LAST: OnceLock<Mutex<std::collections::HashMap<&'static str, String>>> = OnceLock::new();
    let last = LAST.get_or_init(|| Mutex::new(std::collections::HashMap::new()));
    if let Ok(mut last) = last.lock() {
        let changed = last.get(key).map(|prev| prev != value).unwrap_or(true);
        if changed {
            last.insert(key, value.to_string());
            push_backend_log(format!("{key}: {value}"));
        }
    }
}

fn backend_process_status() -> String {
    #[cfg(debug_assertions)]
    {
        return "dev: waiting for manually started backend".to_string();
    }

    #[cfg(not(debug_assertions))]
    {
        let Some(process_mutex) = SPRING_BOOT_PROCESS.get() else {
            return "process storage not initialized".to_string();
        };
        let Ok(mut guard) = process_mutex.lock() else {
            return "process lock poisoned".to_string();
        };
        match guard.as_mut() {
            None => "not started yet".to_string(),
            Some(child) => match child.try_wait() {
                Ok(None) => format!("running (pid {})", child.id()),
                Ok(Some(status)) => format!("exited ({status})"),
                Err(e) => format!("status error: {e}"),
            },
        }
    }
}

#[cfg(not(debug_assertions))]
fn dir_listing(path: &std::path::Path) -> String {
    match std::fs::read_dir(path) {
        Ok(entries) => {
            let names: Vec<String> = entries
                .filter_map(|entry| entry.ok())
                .map(|entry| entry.file_name().to_string_lossy().into_owned())
                .collect();
            if names.is_empty() {
                "<empty>".to_string()
            } else {
                names.join(", ")
            }
        }
        Err(e) => format!("<unreadable: {e}>"),
    }
}

#[derive(Serialize, Clone)]
#[serde(rename_all = "camelCase")]
struct BackendStartupStatus {
    healthy: bool,
    port: Option<u16>,
    process_status: String,
    last_error: Option<String>,
    logs: Vec<String>,
}

#[tauri::command]
async fn get_backend_port() -> Result<u16, String> {
    current_backend_port().ok_or_else(|| "Backend port not initialized".to_string())
}

fn current_backend_port() -> Option<u16> {
    BACKEND_PORT.get().and_then(|port| port.read().ok().map(|port| *port))
}

/// True only while the app is shutting down. A crashed backend must be
/// restarted; a backend killed by `confirm_close` must not come back.
fn is_shutting_down() -> bool {
    CLEANUP_DONE
        .get()
        .and_then(|flag| flag.lock().ok())
        .map(|done| *done)
        .unwrap_or(false)
}

async fn probe_backend_health() -> (bool, Option<u16>, Option<String>) {
    let port = match current_backend_port() {
        Some(port) => port,
        None => return (false, None, Some("Backend port not initialized".to_string())),
    };

    let client = match reqwest::Client::builder()
        .timeout(HEALTH_PROBE_TIMEOUT)
        .build()
    {
        Ok(client) => client,
        Err(e) => {
            return (
                false,
                Some(port),
                Some(format!("Failed to create HTTP client: {e}")),
            )
        }
    };

    let url = format!("http://localhost:{port}/health");
    match client.get(&url).send().await {
        Ok(response) => {
            let status = response.status();
            if status.is_success() {
                BACKEND_EVER_HEALTHY.store(true, Ordering::Relaxed);
                (true, Some(port), None)
            } else {
                let body = response.text().await.unwrap_or_default();
                let body = body.trim();
                let detail = if body.is_empty() {
                    format!("{url} returned HTTP {status}")
                } else {
                    format!("{url} returned HTTP {status}: {body}")
                };
                (false, Some(port), Some(detail))
            }
        }
        Err(e) => (false, Some(port), Some(format!("{url} — {e}"))),
    }
}

#[tauri::command]
async fn check_backend_health() -> Result<bool, String> {
    let (healthy, _, error) = probe_backend_health().await;
    if let Some(error) = error {
        note_status_change("health", &error);
    }
    Ok(healthy)
}

/// True while a freshly launched backend is still booting. Probe failures in
/// this window are expected (Flyway + H2 + Tomcat startup), so the loading
/// screen must not present them as configuration errors.
fn backend_is_first_boot(process_status: &str) -> bool {
    if BACKEND_EVER_HEALTHY.load(Ordering::Relaxed) {
        return false;
    }
    if !process_status.starts_with("running") {
        return false;
    }
    BACKEND_BOOT_STARTED
        .get()
        .map(|started| started.elapsed() < FIRST_BOOT_GRACE)
        .unwrap_or(false)
}

#[tauri::command]
async fn get_backend_startup_status() -> BackendStartupStatus {
    let (healthy, port, last_error) = probe_backend_health().await;
    let process_status = backend_process_status();
    let booting = backend_is_first_boot(&process_status);

    note_status_change("process", &process_status);
    // Keep the detail in the log even while the UI hides it: it is the first
    // thing to check when a boot never reaches healthy.
    if let Some(error) = last_error.as_ref() {
        note_status_change("health", error);
    } else if healthy {
        note_status_change("health", "ok");
    }

    BackendStartupStatus {
        healthy,
        port,
        process_status,
        // A first boot is slow by nature; only a real failure (dead process,
        // or the grace window expired) should reach the red error line.
        last_error: if booting { None } else { last_error },
        logs: snapshot_backend_logs(),
    }
}

#[tauri::command]
async fn get_images_dir(app_handle: tauri::AppHandle) -> Result<String, String> {
    let db_path = get_database_path(&app_handle)?;
    let db_dir = std::path::Path::new(&db_path)
        .parent()
        .ok_or_else(|| "Cannot determine db parent directory".to_string())?
        .to_path_buf();
    let images_dir = db_dir.join("images");
    std::fs::create_dir_all(&images_dir)
        .map_err(|e| format!("Failed to create images directory: {}", e))?;
    Ok(images_dir.to_string_lossy().to_string())
}

#[tauri::command]
async fn save_pasted_image(app_handle: tauri::AppHandle, data: Vec<u8>) -> Result<String, String> {
    let db_path = get_database_path(&app_handle)?;
    let db_dir = std::path::Path::new(&db_path)
        .parent()
        .ok_or_else(|| "Cannot determine db parent directory".to_string())?
        .to_path_buf();
    let images_dir = db_dir.join("images");
    std::fs::create_dir_all(&images_dir)
        .map_err(|e| format!("Failed to create images directory: {}", e))?;

    use std::time::{SystemTime, UNIX_EPOCH};
    let ts = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_millis())
        .unwrap_or(0);

    let filename = format!("image-{}.png", ts);
    let file_path = images_dir.join(&filename);

    std::fs::write(&file_path, &data).map_err(|e| format!("Failed to write image file: {}", e))?;

    Ok(filename)
}

#[tauri::command]
async fn write_and_open_html(html: String) -> Result<(), String> {
    use std::fs;
    use std::time::{SystemTime, UNIX_EPOCH};

    let ts = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_millis())
        .unwrap_or(0);

    let mut path = std::env::temp_dir();
    path.push(format!("markdown-preview-{}.html", ts));

    fs::write(&path, html.as_bytes()).map_err(|e| format!("Failed to write HTML file: {}", e))?;

    let path_str = path.to_string_lossy().to_string();

    #[cfg(target_os = "macos")]
    std::process::Command::new("open")
        .arg(&path_str)
        .spawn()
        .map_err(|e| format!("Failed to open browser: {}", e))?;

    #[cfg(target_os = "windows")]
    std::process::Command::new("cmd")
        .args(["/C", "start", "", &path_str])
        .spawn()
        .map_err(|e| format!("Failed to open browser: {}", e))?;

    #[cfg(target_os = "linux")]
    std::process::Command::new("xdg-open")
        .arg(&path_str)
        .spawn()
        .map_err(|e| format!("Failed to open browser: {}", e))?;

    Ok(())
}

#[derive(serde::Serialize)]
pub struct ClipboardImageData {
    pub width: usize,
    pub height: usize,
    /// Raw RGBA bytes, row-major.
    pub rgba: Vec<u8>,
}

/// Reads an image from the system clipboard without any browser permission dialog.
/// Returns `None` if the clipboard holds no image or the read fails.
#[tauri::command]
fn read_clipboard_image() -> Option<ClipboardImageData> {
    let mut clipboard = arboard::Clipboard::new().ok()?;
    let img = clipboard.get_image().ok()?;
    Some(ClipboardImageData {
        width: img.width,
        height: img.height,
        rgba: img.bytes.into_owned(),
    })
}

/// Reads plain text from the system clipboard without any browser permission dialog.
/// Returns `None` if the clipboard holds no text or the read fails.
#[tauri::command]
fn read_clipboard_text() -> Option<String> {
    let mut clipboard = arboard::Clipboard::new().ok()?;
    clipboard.get_text().ok()
}

/// Open a file in VS Code via the vscode:// URL scheme.
/// Used by TauriClickToComponent in dev mode — WKWebView can't navigate
/// vscode:// URLs directly, so the frontend invokes this command instead.
#[tauri::command]
async fn open_in_vscode(app: tauri::AppHandle, path: String) -> Result<(), String> {
    // VS Code wants vscode://file/C:/path on Windows; backslashes break the URL.
    let path = path.replace('\\', "/");
    let url = if path.starts_with('/') {
        format!("vscode://file{}", path)
    } else {
        format!("vscode://file/{}", path)
    };
    app.opener()
        .open_url(&url, None::<String>)
        .map_err(|e| e.to_string())
}

/// Called by the frontend after the user has confirmed they are OK to close
/// (either because there are no unsaved changes, or they clicked OK on the dialog).
/// Does the actual backend cleanup and then closes the window.
#[tauri::command]
async fn confirm_close(app: tauri::AppHandle) -> Result<(), String> {
    // Guard against double-invocation
    if let Some(cleanup_flag) = CLEANUP_DONE.get() {
        let mut cleanup_done = cleanup_flag.lock().unwrap();
        if *cleanup_done {
            return Ok(());
        }
        *cleanup_done = true;
    }

    let window = app
        .get_webview_window("main")
        .ok_or_else(|| "Main window not found".to_string())?;

    // Show the closing spinner overlay
    window.emit("app-closing", ()).ok();

    // Spawn async shutdown
    tauri::async_runtime::spawn(async move {
        tokio::time::sleep(tokio::time::Duration::from_millis(100)).await;
        println!("confirm_close: shutting down backends...");
        kill_spring_boot_backend();
        tokio::time::sleep(tokio::time::Duration::from_secs(2)).await;
        verify_backend_killed();
        println!("confirm_close: cleanup complete, terminating app");

        // On macOS we must call [NSApp terminate:] to properly end the process.
        // CLEANUP_DONE is already true so applicationShouldTerminate: will return
        // NSTerminateNow on the second call, completing the quit cycle.
        #[cfg(target_os = "macos")]
        unsafe {
            use cocoa::appkit::NSApplication;
            use cocoa::base::{id, nil};
            let ns_app: id = NSApplication::sharedApplication(nil);
            let _: () = msg_send![ns_app, terminate: nil];
        }

        // On other platforms closing the last window exits the process.
        #[cfg(not(target_os = "macos"))]
        window.close().ok();
    });

    Ok(())
}

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    tauri::Builder::default()
        .plugin(tauri_plugin_opener::init())
        .plugin(tauri_plugin_deep_link::init())
        .plugin(
            // The app has no in-app browser. Any navigation that is not the app
            // itself (a markdown link, window.open, a file:// PDF) is cancelled
            // and handed to the OS default app instead.
            tauri::plugin::Builder::<tauri::Wry>::new("external-link-interceptor")
                .on_navigation(|webview, url| {
                    let s = url.as_str();
                    let app_url = s.starts_with("tauri://")
                        || s.starts_with("http://localhost")
                        || s.starts_with("https://localhost")
                        || s.starts_with("http://127.0.0.1")
                        || s.starts_with("https://127.0.0.1")
                        || s.starts_with("http://tauri.localhost")
                        || s.starts_with("https://tauri.localhost")
                        || s.starts_with("asset://")
                        || s.starts_with("ipc://");
                    if app_url {
                        return true;
                    }
                    // A root-relative markdown link resolves against the app origin
                    // (http://localhost:1420/files/...). That is still the app, so
                    // opening it would reload this window. Drop it.
                    let same_origin = url.host_str().is_some_and(|host| {
                        matches!(host, "localhost" | "127.0.0.1" | "tauri.localhost")
                    });
                    if same_origin {
                        return false;
                    }
                    // open_url rejects file://, which is what blanked the window on a PDF.
                    if url.scheme() == "file" {
                        // url.path() is already percent-decoded.
                        let _ = webview.opener().open_path(url.path(), None::<String>);
                    } else {
                        let _ = webview.opener().open_url(s, None::<String>);
                    }
                    false
                })
                .build(),
        )
        .invoke_handler(tauri::generate_handler![
            close_subwindow,
            raise_subwindows,
            run_script,
            execute_command,
            execute_command_in_shell,
            get_backend_port,
            check_backend_health,
            get_backend_startup_status,
            write_and_open_html,
            pdf_export::write_and_open_pdf,
            get_images_dir,
            save_pasted_image,
            read_clipboard_image,
            read_clipboard_text,
            setup_subwindow_appearance,
            confirm_close,
            open_in_vscode,
        ])
        .setup(|app| {
            // 0. Initialize cleanup flag
            CLEANUP_DONE
                .set(Arc::new(Mutex::new(false)))
                .map_err(|_| "Failed to initialize cleanup flag")?;

            // 0.1. Store app handle for macOS delegate
            #[cfg(target_os = "macos")]
            APP_HANDLE
                .set(app.handle().clone())
                .map_err(|_| "Failed to store app handle")?;

            // 1. Setup macOS window appearance
            #[cfg(target_os = "macos")]
            setup_macos_window(app);

            // 2. Initialize runtime for async operations
            init_runtime()?;

            // 3. Initialize and optionally start Spring Boot (Spring owns the database:
            //    Flyway creates the H2 schema on first boot)
            init_spring_boot(app.handle().clone())?;

            // 5. Setup macOS menu and handlers
            #[cfg(target_os = "macos")]
            {
                setup_macos_menu(app)?;
                setup_menu_handlers(app);
            }

            // // 7. Open DevTools in debug mode
            // #[cfg(debug_assertions)]
            // open_devtools(app);

            Ok(())
        })
        .on_window_event(|window, event| {
            if let tauri::WindowEvent::CloseRequested { api, .. } = event {
                // Only handle close for the main window
                if window.label() != "main" {
                    // Allow child windows to close normally
                    return;
                }

                // If cleanup is already done (second close call from confirm_close), allow it
                if let Some(cleanup_flag) = CLEANUP_DONE.get() {
                    let cleanup_done = cleanup_flag.lock().unwrap();
                    if *cleanup_done {
                        println!("Cleanup already completed, allowing window to close");
                        return;
                    }
                }

                // Prevent default close and ask the frontend to check for unsaved changes
                api.prevent_close();
                window.emit("check-unsaved-changes", ()).ok();
            }
        })
        .build(tauri::generate_context!())
        .expect("error while building tauri application")
        .run(|_app_handle, _event| {
            // Event handling - Command+Q is intercepted by NSApplication delegate on macOS
        });
}

// Function to determine database path based on environment
fn get_database_path(app_handle: &tauri::AppHandle) -> Result<String, String> {
    #[cfg(debug_assertions)]
    {
        // In development, use the current directory (which should be src-tauri)
        let current_dir = std::env::current_dir()
            .map_err(|e| format!("Failed to get current directory: {}", e))?;
        let db_path = current_dir.join("database.db");
        Ok(db_path.to_string_lossy().to_string())
    }

    #[cfg(not(debug_assertions))]
    {
        // In production, use Application Support directory with app name from Cargo.toml
        let app_name = env!("CARGO_PKG_NAME");
        let home_dir =
            std::env::var("HOME").map_err(|e| format!("Failed to get HOME directory: {}", e))?;

        #[cfg(target_os = "macos")]
        let app_support_dir = std::path::PathBuf::from(&home_dir)
            .join("Library")
            .join("Application Support")
            .join(app_name);

        #[cfg(target_os = "windows")]
        let app_support_dir = std::path::PathBuf::from(&home_dir)
            .join("AppData")
            .join("Roaming")
            .join(app_name);

        #[cfg(target_os = "linux")]
        let app_support_dir = std::path::PathBuf::from(&home_dir)
            .join(".config")
            .join(app_name);

        // Create the directory if it doesn't exist
        std::fs::create_dir_all(&app_support_dir)
            .map_err(|e| format!("Failed to create app data directory: {}", e))?;

        let db_path = app_support_dir.join("database.db");
        Ok(db_path.to_string_lossy().to_string())
    }
}

// Open Terminal.app with a command and keep it open (shows Terminal window)
pub fn open_terminal_and_keep_open(command: String) {
    println!("open_terminal_and_keep_open called with: {}", command);

    #[cfg(target_os = "macos")]
    {
        let home_dir = dirs::home_dir().unwrap_or_default();

        // Create a temporary script file to avoid complex quoting issues
        let temp_dir = std::env::temp_dir();
        let script_path = temp_dir.join(format!("tauri_script_{}.sh", std::process::id()));

        let script_content = format!(
            "#!/bin/bash\ncd '{}'\n{}\nrm '{}'\n",
            home_dir.display(),
            command,
            script_path.display()
        );

        // Write the script file
        if let Err(e) = std::fs::write(&script_path, script_content) {
            eprintln!("Failed to write script file: {:?}", e);
            return;
        }

        // Make it executable
        #[cfg(unix)]
        {
            use std::os::unix::fs::PermissionsExt;
            if let Err(e) =
                std::fs::set_permissions(&script_path, std::fs::Permissions::from_mode(0o755))
            {
                eprintln!("Failed to set script permissions: {:?}", e);
                return;
            }
        }

        let script_path_str = script_path.to_string_lossy().to_string();

        // AppleScript that runs the script and KEEPS the terminal window open
        let applescript = format!(
            r#"tell application "Terminal"
    do script "{}"
    activate
end tell"#,
            script_path_str
        );

        println!("Running script via temporary file: {}", script_path_str);

        std::thread::spawn(move || {
            match Command::new("osascript")
                .arg("-e")
                .arg(&applescript)
                .output()
            {
                Ok(output) => {
                    println!("Terminal opened successfully");
                    if !output.stdout.is_empty() {
                        println!("stdout: {}", String::from_utf8_lossy(&output.stdout));
                    }
                    if !output.stderr.is_empty() {
                        eprintln!("stderr: {}", String::from_utf8_lossy(&output.stderr));
                    }
                }
                Err(e) => eprintln!("Failed to open Terminal: {:?}", e),
            }
        });
    }

    #[cfg(target_os = "windows")]
    {
        // For Windows, open cmd with the command and keep it open
        std::thread::spawn(
            move || match Command::new("cmd").args(&["/K", &command]).spawn() {
                Ok(_) => println!("CMD opened successfully"),
                Err(e) => eprintln!("Failed to open CMD: {:?}", e),
            },
        );
    }

    #[cfg(target_os = "linux")]
    {
        // For Linux, try to use gnome-terminal or xterm and keep it open
        std::thread::spawn(move || {
            let terminal_result = Command::new("gnome-terminal")
                .arg("--")
                .arg("bash")
                .arg("-c")
                .arg(&format!("{}; exec bash", command))
                .spawn();

            match terminal_result {
                Ok(_) => println!("Terminal opened successfully"),
                Err(_) => {
                    // Fallback to xterm
                    match Command::new("xterm")
                        .arg("-e")
                        .arg(&format!("bash -c '{}; exec bash'", command))
                        .spawn()
                    {
                        Ok(_) => println!("xterm opened successfully"),
                        Err(e) => eprintln!("Failed to open terminal: {:?}", e),
                    }
                }
            }
        });
    }
}

// Open Terminal.app with a command (shows Terminal window)
pub fn open_terminal_with_command(command: String) {
    println!("open_terminal_with_command called with: {}", command);

    #[cfg(target_os = "macos")]
    {
        let home_dir = dirs::home_dir().unwrap_or_default();
        let shell = std::env::var("SHELL").unwrap_or_else(|_| "/bin/zsh".to_string());

        // Create a temporary script file to avoid complex quoting issues
        let temp_dir = std::env::temp_dir();
        let script_path = temp_dir.join(format!("tauri_script_{}.sh", std::process::id()));

        let script_content = format!("#!/bin/bash\ncd '{}'\n{}\n", home_dir.display(), command);

        // Write the script file
        if let Err(e) = std::fs::write(&script_path, script_content) {
            eprintln!("Failed to write script file: {:?}", e);
            return;
        }

        // Make it executable
        #[cfg(unix)]
        {
            use std::os::unix::fs::PermissionsExt;
            if let Err(e) =
                std::fs::set_permissions(&script_path, std::fs::Permissions::from_mode(0o755))
            {
                eprintln!("Failed to set script permissions: {:?}", e);
                return;
            }
        }

        let script_path_str = script_path.to_string_lossy().to_string();

        // AppleScript that runs the script and closes the terminal window automatically
        let applescript = format!(
            r#"tell application "Terminal"
    set newTab to do script "{}; rm '{}'; exit"
    repeat
        delay 0.1
        if not busy of newTab then
            close (first window whose tabs contains newTab)
            exit repeat
        end if
    end repeat
end tell"#,
            script_path_str, script_path_str
        );

        println!("Running script via temporary file: {}", script_path_str);

        std::thread::spawn(move || {
            match Command::new("osascript")
                .arg("-e")
                .arg(&applescript)
                .output()
            {
                Ok(output) => {
                    println!("Terminal opened successfully");
                    if !output.stdout.is_empty() {
                        println!("stdout: {}", String::from_utf8_lossy(&output.stdout));
                    }
                    if !output.stderr.is_empty() {
                        eprintln!("stderr: {}", String::from_utf8_lossy(&output.stderr));
                    }
                }
                Err(e) => eprintln!("Failed to open Terminal: {:?}", e),
            }
        });
    }

    #[cfg(target_os = "windows")]
    {
        // For Windows, open cmd with the command
        std::thread::spawn(
            move || match Command::new("cmd").args(&["/K", &command]).spawn() {
                Ok(_) => println!("CMD opened successfully"),
                Err(e) => eprintln!("Failed to open CMD: {:?}", e),
            },
        );
    }

    #[cfg(target_os = "linux")]
    {
        // For Linux, try to use gnome-terminal or xterm
        std::thread::spawn(move || {
            let terminal_result = Command::new("gnome-terminal")
                .arg("--")
                .arg("bash")
                .arg("-c")
                .arg(&format!("{}; exec bash", command))
                .spawn();

            match terminal_result {
                Ok(_) => println!("Terminal opened successfully"),
                Err(_) => {
                    // Fallback to xterm
                    match Command::new("xterm")
                        .arg("-e")
                        .arg(&format!("bash -c '{}; exec bash'", command))
                        .spawn()
                    {
                        Ok(_) => println!("xterm opened successfully"),
                        Err(e) => eprintln!("Failed to open terminal: {:?}", e),
                    }
                }
            }
        });
    }
}

// Execute command silently in background (for automation)
pub fn run_terminal_command(command: String) {
    let rt_handle = RT_HANDLE.get().expect("Runtime handle not initialized");
    rt_handle.spawn(async move {
        // Get the user's home directory
        let home = std::env::var("HOME").unwrap_or_else(|_| {
            dirs::home_dir()
                .map(|p| p.to_string_lossy().to_string())
                .unwrap_or_else(|| "/Users".to_string())
        });

        // Detect the user's shell from /etc/passwd or use zsh as default
        let shell = std::env::var("SHELL").unwrap_or_else(|_| {
            std::fs::read_to_string("/etc/passwd")
                .ok()
                .and_then(|content| {
                    content.lines().find_map(|line| {
                        if line.contains(&home) {
                            line.split(':').last().map(|s| s.to_string())
                        } else {
                            None
                        }
                    })
                })
                .unwrap_or_else(|| "/bin/zsh".to_string())
        });

        #[cfg(debug_assertions)]
        println!("Using shell: {} for command: {}", shell, command);

        // Build the command that sources the shell config files before running
        let wrapped_command = if shell.contains("zsh") {
            format!(
                "source ~/.zshrc 2>/dev/null; source ~/.zprofile 2>/dev/null; {}",
                command
            )
        } else if shell.contains("bash") {
            format!(
                "source ~/.bash_profile 2>/dev/null; source ~/.bashrc 2>/dev/null; {}",
                command
            )
        } else {
            command.clone()
        };

        let output = tokio::process::Command::new(&shell)
            .arg("-l") // Login shell
            .arg("-c")
            .arg(&wrapped_command)
            .env("HOME", &home) // Ensure HOME is set
            .env(
                "USER",
                std::env::var("USER").unwrap_or_else(|_| whoami::username()),
            )
            .output()
            .await;

        match output {
            Ok(output) => {
                let stdout = String::from_utf8_lossy(&output.stdout);
                let stderr = String::from_utf8_lossy(&output.stderr);

                #[cfg(debug_assertions)]
                {
                    println!("Command executed: {}", command);
                    if !stdout.is_empty() {
                        println!("Output: {}", stdout);
                    }
                    if !stderr.is_empty() {
                        eprintln!("Error: {}", stderr);
                    }
                }

                // Show errors in both debug and release mode
                if !output.status.success() && !stderr.is_empty() {
                    eprintln!("Command '{}' failed: {}", command, stderr);
                }
            }
            Err(e) => eprintln!("Failed to execute command '{}': {:?}", command, e),
        }
    });
}

#[cfg(not(debug_assertions))]
fn start_spring_boot_backend(app_handle: tauri::AppHandle, port: u16) -> Result<(), String> {
    push_backend_log(format!("Starting Spring Boot backend on port {port}..."));

    // Get the database path
    let db_path = get_database_path(&app_handle)?;
    push_backend_log(format!("Database path: {db_path}"));
    push_backend_log(format!(
        "H2 JDBC base: {}",
        h2_database_base(&db_path)
    ));

    // `backend-native` is declared as a Tauri `externalBin`, so it is copied
    // next to the main executable:
    //   .app bundle: Contents/MacOS/backend-native
    //   raw build:   target/release/backend-native
    // Resolve it relative to the running executable (this function only runs
    // in production mode).
    let exe_path = std::env::current_exe()
        .map_err(|e| format!("Failed to get current executable path: {e}"))?;
    let exe_dir = exe_path
        .parent()
        .ok_or_else(|| format!("Failed to get directory of {}", exe_path.display()))?;
    push_backend_log(format!("Executable: {}", exe_path.display()));
    push_backend_log(format!(
        "Executable dir contents: {}",
        dir_listing(exe_dir)
    ));

    let native_binary = exe_dir.join("backend-native");
    push_backend_log(format!(
        "Native binary: {} (exists={})",
        native_binary.display(),
        native_binary.exists()
    ));

    // Verify native binary exists
    if !native_binary.exists() {
        return Err(format!("Native binary not found at {:?}", native_binary));
    }

    // Use GraalVM native image (no Java required!)
    let mut child = Command::new(&native_binary)
        .arg(format!("--server.port={port}"))
        .arg(format!(
            "--spring.datasource.url=jdbc:h2:file:{};MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;AUTO_SERVER=TRUE;USER=sa;PASSWORD=",
            h2_database_base(&db_path)
        ))
        .env("ENABLE_TRACE", "false")
        .stdout(Stdio::piped())
        .stderr(Stdio::piped())
        .spawn()
        .map_err(|e| format!("Failed to start Spring Boot backend: {e}"))?;

    if let Some(stdout) = child.stdout.take() {
        std::thread::spawn(move || {
            let reader = BufReader::new(stdout);
            for line in reader.lines() {
                match line {
                    Ok(line) => push_backend_log(line),
                    Err(e) => {
                        push_backend_log(format!("stdout read error: {e}"));
                        break;
                    }
                }
            }
        });
    }

    if let Some(stderr) = child.stderr.take() {
        std::thread::spawn(move || {
            let reader = BufReader::new(stderr);
            for line in reader.lines() {
                match line {
                    Ok(line) => push_backend_log(format!("stderr: {line}")),
                    Err(e) => {
                        push_backend_log(format!("stderr read error: {e}"));
                        break;
                    }
                }
            }
        });
    }

    push_backend_log(format!(
        "Spring Boot backend spawned (pid {})",
        child.id()
    ));

    // Store the process handle
    if let Some(process_mutex) = SPRING_BOOT_PROCESS.get() {
        *process_mutex.lock().unwrap() = Some(child);
    }

    Ok(())
}

/// Production-only crash recovery. Polls `/health` and, once the backend has
/// been healthy at least once, treats a dead process (or a probe that stays
/// down) as a crash: the GraalVM binary is relaunched on a new free port and
/// `BACKEND_PORT` is swapped so the frontend follows it. A backend that never
/// becomes healthy is left alone — restarting a binary that fails on boot
/// would loop forever — and shutdown sets `CLEANUP_DONE` so a deliberate kill
/// is not mistaken for a crash.
#[cfg(not(debug_assertions))]
fn spawn_backend_supervisor(app_handle: tauri::AppHandle) {
    std::thread::spawn(move || {
        let rt = match tokio::runtime::Runtime::new() {
            Ok(rt) => rt,
            Err(e) => {
                push_backend_log(format!("Backend supervisor failed to start: {e}"));
                return;
            }
        };

        // Give the first launch time to boot before counting failures.
        std::thread::sleep(std::time::Duration::from_secs(5));

        let mut ever_healthy = false;
        let mut consecutive_failures: u32 = 0;
        // A freshly relaunched binary needs several seconds before /health
        // answers; probing it immediately would look like another crash.
        let mut restart_grace_until = std::time::Instant::now();

        loop {
            if is_shutting_down() {
                push_backend_log("Backend supervisor stopping: app is shutting down");
                break;
            }

            std::thread::sleep(std::time::Duration::from_secs(3));

            if is_shutting_down() {
                break;
            }
            if std::time::Instant::now() < restart_grace_until {
                continue;
            }

            let (healthy, _, _) = rt.block_on(probe_backend_health());
            if healthy {
                ever_healthy = true;
                consecutive_failures = 0;
                continue;
            }

            // The process exiting is unambiguous. A refused connection while the
            // process is still alive can just be a slow boot or a stuck request,
            // so that needs a few misses in a row.
            let process_dead = backend_process_status().starts_with("exited");
            if !process_dead {
                consecutive_failures += 1;
            }
            if !ever_healthy || (!process_dead && consecutive_failures < 3) {
                continue;
            }

            let new_port = match find_available_port() {
                Ok(port) => port,
                Err(e) => {
                    push_backend_log(format!("Backend crashed but no free port: {e}"));
                    consecutive_failures = 0;
                    continue;
                }
            };

            push_backend_log(format!(
                "Backend crashed — relaunching GraalVM binary on port {new_port}"
            ));
            if let Err(e) = start_spring_boot_backend(app_handle.clone(), new_port) {
                push_backend_log(format!("Failed to relaunch backend: {e}"));
                consecutive_failures = 0;
                continue;
            }

            if let Some(port) = BACKEND_PORT.get() {
                if let Ok(mut port) = port.write() {
                    *port = new_port;
                }
            }
            consecutive_failures = 0;
            restart_grace_until = std::time::Instant::now() + std::time::Duration::from_secs(20);
        }
    });
}

fn check_backend_health_sync() -> Result<bool, String> {
    let rt =
        tokio::runtime::Runtime::new().map_err(|e| format!("Failed to create runtime: {}", e))?;
    rt.block_on(check_backend_health())
}

fn kill_spring_boot_backend() {
    if let Some(process_mutex) = SPRING_BOOT_PROCESS.get() {
        if let Some(mut process) = process_mutex.lock().unwrap().take() {
            println!("Shutting down Spring Boot backend...");

            // Get the process ID
            let pid = process.id();

            // Try to kill the process
            match process.kill() {
                Ok(_) => {
                    println!(
                        "Successfully sent kill signal to Spring Boot backend (PID: {})",
                        pid
                    );

                    // Wait for the process to actually die (with longer timeout)
                    let start = std::time::Instant::now();
                    let timeout = std::time::Duration::from_secs(10);
                    let mut exited = false;

                    while start.elapsed() < timeout {
                        match process.try_wait() {
                            Ok(Some(status)) => {
                                println!("Spring Boot backend exited with status: {:?}", status);
                                exited = true;
                                break;
                            }
                            Ok(None) => {
                                // Still running, wait a bit more
                                std::thread::sleep(std::time::Duration::from_millis(200));
                            }
                            Err(e) => {
                                eprintln!("Error waiting for Spring Boot backend: {}", e);
                                break;
                            }
                        }
                    }

                    if !exited {
                        println!("Process did not exit gracefully, forcing kill...");
                    }

                    // Force kill if still running on Unix systems
                    #[cfg(unix)]
                    {
                        use std::process::Command;
                        // Try to kill the process group to ensure all children are killed
                        let _ = Command::new("pkill")
                            .arg("-P")
                            .arg(pid.to_string())
                            .output();

                        // Also kill by process name as a fallback
                        let _ = Command::new("pkill")
                            .arg("-9") // Force kill
                            .arg("-f")
                            .arg("backend-native")
                            .output();

                        // Wait a bit for force kill to complete
                        std::thread::sleep(std::time::Duration::from_millis(500));
                    }
                }
                Err(e) => {
                    eprintln!("Failed to kill Spring Boot backend: {}", e);

                    // Try killing by process name as fallback
                    #[cfg(unix)]
                    {
                        use std::process::Command;
                        let _ = Command::new("pkill")
                            .arg("-9") // Force kill
                            .arg("-f")
                            .arg("backend-native")
                            .output();
                    }
                }
            }
        } else {
            println!("No Spring Boot backend process to kill");
        }
    } else {
        println!("Spring Boot process storage not initialized");
    }
}

fn verify_backend_killed() {
    #[cfg(unix)]
    {
        use std::process::Command;

        // Check if backend-native process is still running
        let output = Command::new("pgrep")
            .arg("-f")
            .arg("backend-native")
            .output();

        match output {
            Ok(output) => {
                if output.stdout.is_empty() {
                    println!("✓ Backend process verified as killed");
                } else {
                    println!("⚠ Warning: Backend process may still be running");
                    println!("Attempting final cleanup...");

                    // One more aggressive kill attempt
                    let _ = Command::new("pkill")
                        .arg("-9")
                        .arg("-f")
                        .arg("backend-native")
                        .output();

                    std::thread::sleep(std::time::Duration::from_millis(500));
                }
            }
            Err(e) => {
                eprintln!("Could not verify backend status: {}", e);
            }
        }
    }

    #[cfg(not(unix))]
    {
        println!("Process verification not available on this platform");
    }
}

// Initialize runtime handle for async operations
fn init_runtime() -> Result<(), String> {
    let runtime = tokio::runtime::Runtime::new()
        .map_err(|e| format!("Failed to create Tokio runtime: {}", e))?;
    RT_HANDLE
        .set(runtime.handle().clone())
        .map_err(|_| "Failed to set runtime handle".to_string())?;
    Ok(())
}

/// Derive the H2 database file base (without extension) from the resolved
/// `database.db` path. H2 appends its own `.mv.db` suffix.
#[cfg(not(debug_assertions))]
fn h2_database_base(db_path: &str) -> String {
    db_path
        .strip_suffix(".db")
        .unwrap_or(db_path)
        .to_string()
}

// Find an available port in the range 10000-60000
#[cfg(not(debug_assertions))]
fn find_available_port() -> Result<u16, String> {
    use rand::Rng;
    use std::net::TcpListener;
    let mut rng = rand::thread_rng();

    // Try up to 100 random ports
    for _ in 0..100 {
        let port = rng.gen_range(10000..=60000);
        if TcpListener::bind(("127.0.0.1", port)).is_ok() {
            return Ok(port);
        }
    }

    Err("Could not find an available port in range 10000-60000".to_string())
}

// Initialize Spring Boot process storage and conditionally start backend
fn init_spring_boot(app_handle: tauri::AppHandle) -> Result<(), String> {
    // Initialize Spring Boot process storage
    SPRING_BOOT_PROCESS
        .set(Arc::new(Mutex::new(None)))
        .map_err(|_| "Failed to initialize Spring Boot process storage".to_string())?;

    // Determine port based on build mode
    #[cfg(debug_assertions)]
    let port = 7070; // Fixed port for development

    #[cfg(not(debug_assertions))]
    let port = find_available_port()?; // Random port for production

    BACKEND_PORT
        .set(Arc::new(RwLock::new(port)))
        .map_err(|_| "Failed to set backend port".to_string())?;
    push_backend_log(format!("Backend will use port: {port}"));
    let _ = BACKEND_BOOT_STARTED.set(std::time::Instant::now());

    // Start Spring Boot backend (only in production mode)
    #[cfg(not(debug_assertions))]
    {
        push_backend_log("Production mode: auto-starting Spring Boot backend...");
        let supervisor_handle = app_handle.clone();
        std::thread::spawn(move || {
            if let Err(e) = start_spring_boot_backend(app_handle, port) {
                push_backend_log(format!("Failed to start Spring Boot backend: {e}"));
            }
        });
        spawn_backend_supervisor(supervisor_handle);
    }

    #[cfg(debug_assertions)]
    {
        push_backend_log("Development mode: start Spring Boot manually from IntelliJ");
        push_backend_log("Run Application.kt or the bootRun Gradle task");
        push_backend_log(format!("Use port: {port}"));
    }

    Ok(())
}

/// Apply macOS title-bar/fullscreen flags to a dynamically-created subwindow.
///
/// `decorations: false` creates an NSWindowStyleMaskBorderless window. That
/// looks correct visually, but macOS shows a grey toolbar during setFullscreen
/// transitions because it doesn't know the window is "titled".
///
/// This command adds NSTitledWindowMask (smooth transitions) and
/// NSFullSizeContentViewWindowMask (content still fills the whole window),
/// then makes the title bar transparent and hides the native traffic lights,
/// so the window looks identical to a decorations:false window.
#[allow(unused_variables)]
#[tauri::command]
async fn setup_subwindow_appearance(app: tauri::AppHandle, label: String) -> Result<(), String> {
    #[cfg(target_os = "macos")]
    {
        if let Some(window) = app.get_webview_window(&label) {
            use cocoa::base::id;

            // Get the raw NSWindow pointer before moving into the closure.
            // The pointer itself is Send (just an integer) even though the
            // Cocoa wrapper types are not.
            let ns_window_ptr = window
                .ns_window()
                .map_err(|e| format!("ns_window failed: {:?}", e))?
                as id as usize;

            // AppKit APIs MUST run on the main thread. Async Tauri commands run
            // on Tokio worker threads, so we dispatch back to the main thread.
            window
                .run_on_main_thread(move || {
                    use cocoa::appkit::{
                        NSWindow, NSWindowButton, NSWindowStyleMask, NSWindowTitleVisibility,
                    };
                    use cocoa::base::{id, nil, YES};

                    unsafe {
                        let ns_window = ns_window_ptr as id;

                        let mut style_mask = ns_window.styleMask();
                        style_mask |= NSWindowStyleMask::NSTitledWindowMask;
                        style_mask |= NSWindowStyleMask::NSFullSizeContentViewWindowMask;
                        ns_window.setStyleMask_(style_mask);

                        ns_window.setTitlebarAppearsTransparent_(YES);
                        ns_window.setTitleVisibility_(NSWindowTitleVisibility::NSWindowTitleHidden);

                        let close =
                            ns_window.standardWindowButton_(NSWindowButton::NSWindowCloseButton);
                        let mini = ns_window
                            .standardWindowButton_(NSWindowButton::NSWindowMiniaturizeButton);
                        let zoom =
                            ns_window.standardWindowButton_(NSWindowButton::NSWindowZoomButton);

                        if close != nil {
                            let _: () = msg_send![close, setHidden: YES];
                        }
                        if mini != nil {
                            let _: () = msg_send![mini, setHidden: YES];
                        }
                        if zoom != nil {
                            let _: () = msg_send![zoom, setHidden: YES];
                        }
                    }
                })
                .map_err(|e| format!("run_on_main_thread failed: {:?}", e))?;
        }
    }
    Ok(())
}

// Setup macOS window appearance
#[cfg(target_os = "macos")]
fn setup_macos_window(app: &tauri::App) {
    use cocoa::appkit::{
        NSApplication, NSWindow, NSWindowButton, NSWindowStyleMask, NSWindowTitleVisibility,
    };
    use cocoa::base::{id, nil, YES};

    if let Some(window) = app.get_webview_window("main") {
        unsafe {
            if let Ok(ns_window) = window.ns_window() {
                let ns_window = ns_window as id;

                // Dark is the only supported theme: pin the app-wide appearance so
                // title bars, menus and every window (including subwindows) stay
                // dark regardless of the macOS appearance setting.
                let dark_name =
                    std::ffi::CString::new("NSAppearanceNameDarkAqua").expect("appearance name");
                let appearance_name: id =
                    msg_send![class!(NSString), stringWithUTF8String: dark_name.as_ptr()];
                let appearance: id =
                    msg_send![class!(NSAppearance), appearanceNamed: appearance_name];
                let _: () = msg_send![ns_window, setAppearance: appearance];
                let ns_app: id = NSApplication::sharedApplication(nil);
                let _: () = msg_send![ns_app, setAppearance: appearance];

                // Make title bar transparent and blended
                ns_window.setTitlebarAppearsTransparent_(YES);
                ns_window.setTitleVisibility_(NSWindowTitleVisibility::NSWindowTitleHidden);

                // Enable full size content view
                let mut style_mask = ns_window.styleMask();
                style_mask |= NSWindowStyleMask::NSFullSizeContentViewWindowMask;
                ns_window.setStyleMask_(style_mask);

                // Allow the window to enter native macOS fullscreen (new Space).
                // Without this flag setFullscreen() does nothing on a custom-decorated window.
                let current_behavior: cocoa::foundation::NSUInteger =
                    msg_send![ns_window, collectionBehavior];
                let full_screen_primary: cocoa::foundation::NSUInteger = 1 << 7; // NSWindowCollectionBehaviorFullScreenPrimary
                let _: () = msg_send![ns_window, setCollectionBehavior: current_behavior | full_screen_primary];

                // Hide native traffic light buttons (we use custom ones)
                let close_button =
                    ns_window.standardWindowButton_(NSWindowButton::NSWindowCloseButton);
                let miniaturize_button =
                    ns_window.standardWindowButton_(NSWindowButton::NSWindowMiniaturizeButton);
                let zoom_button =
                    ns_window.standardWindowButton_(NSWindowButton::NSWindowZoomButton);

                if close_button != nil {
                    let _: () = msg_send![close_button, setHidden: YES];
                }

                if miniaturize_button != nil {
                    let _: () = msg_send![miniaturize_button, setHidden: YES];
                }

                if zoom_button != nil {
                    let _: () = msg_send![zoom_button, setHidden: YES];
                }
            }
        }
    }

    // Setup application delegate to intercept Command+Q
    setup_app_delegate();
}

// Setup NSApplication delegate to intercept terminate events (Command+Q)
#[cfg(target_os = "macos")]
fn setup_app_delegate() {
    use cocoa::appkit::NSApplication;
    use cocoa::base::{id, nil};
    use objc::declare::ClassDecl;
    use objc::runtime::{Class, Object, Sel};

    unsafe {
        // Get the shared NSApplication instance
        let app: id = NSApplication::sharedApplication(nil);

        // Create a custom delegate class
        let superclass = Class::get("NSObject").unwrap();
        let mut decl = ClassDecl::new("TauriAppDelegate", superclass).unwrap();

        // Add applicationShouldTerminate: method
        extern "C" fn should_terminate(_: &Object, _: Sel, _sender: id) -> usize {
            eprintln!("=== applicationShouldTerminate called (Command+Q intercepted) ===");

            // If confirm_close already ran, allow termination immediately
            if let Some(cleanup_flag) = CLEANUP_DONE.get() {
                let cleanup_done = cleanup_flag.lock().unwrap();
                if *cleanup_done {
                    eprintln!("=== Cleanup already completed, allowing termination ===");
                    return 1; // NSTerminateNow
                }
            }

            // Ask the frontend to check for unsaved changes.
            // UnsavedChangesDialog will call invoke("confirm_close") when it's OK to quit.
            if let Some(app_handle) = APP_HANDLE.get() {
                if let Some(window) = app_handle.get_webview_window("main") {
                    eprintln!("=== Emitting check-unsaved-changes ===");
                    window.emit("check-unsaved-changes", ()).ok();
                }
            }

            // Return NSTerminateLater — confirm_close will call [NSApp terminate:] when ready
            0
        }

        decl.add_method(
            sel!(applicationShouldTerminate:),
            should_terminate as extern "C" fn(&Object, Sel, id) -> usize,
        );

        // Forward application:openURLs: so deep links still work after we replace tao's delegate
        extern "C" fn open_urls(_this: &Object, _cmd: Sel, _app: id, urls: id) {
            use cocoa::foundation::NSString;
            let mut url_strings: Vec<String> = Vec::new();
            unsafe {
                let count: usize = msg_send![urls, count];
                for i in 0..count {
                    let url: id = msg_send![urls, objectAtIndex: i];
                    let ns_string: id = msg_send![url, absoluteString];
                    let c_str = NSString::UTF8String(ns_string);
                    if let Ok(s) = std::ffi::CStr::from_ptr(c_str).to_str() {
                        url_strings.push(s.to_string());
                    }
                }
            }
            if let Some(app_handle) = APP_HANDLE.get() {
                let _ = app_handle.emit("deep-link://new-url", url_strings);
            }
        }

        decl.add_method(
            sel!(application:openURLs:),
            open_urls as extern "C" fn(&Object, Sel, id, id),
        );

        let delegate_class = decl.register();
        let delegate_object: id = msg_send![delegate_class, new];

        // Set the delegate
        let _: () = msg_send![app, setDelegate: delegate_object];

        eprintln!("=== macOS app delegate installed successfully ===");
    }
}

// Setup macOS menu with keyboard shortcuts
#[cfg(target_os = "macos")]
fn setup_macos_menu(app: &tauri::App) -> Result<(), Box<dyn std::error::Error>> {
    use tauri::menu::{
        AboutMetadataBuilder, MenuBuilder, MenuItemBuilder, PredefinedMenuItem, Submenu,
    };

    // Undo / Redo are custom items with *no accelerator*, on purpose.
    //
    // AppKit answers a menu item's key equivalent before WKWebView's JS `keydown`
    // handler ever runs, so `PredefinedMenuItem::undo` (⌘Z) and the old ⌘Y
    // accelerator on Redo swallowed the chords here and the webview could never
    // decide what to do with them. Without an accelerator, ⌘Z / ⌘⇧Z / ⌘Y reach
    // the page, where `useHistoryShortcuts` applies the library's undo/redo only
    // when the focus is NOT in an `<input>`, `<textarea>`, `[contenteditable]` or
    // Monaco editor — those keep native text undo/redo.
    //
    // Clicks on these items are forwarded to the focused window as
    // `history-undo` / `history-redo`, so Edit → Undo still works while typing.
    let undo = MenuItemBuilder::with_id("undo", "Undo").build(app)?;
    let redo_item = MenuItemBuilder::with_id("redo", "Redo").build(app)?;
    let cut = PredefinedMenuItem::cut(app, None)?;
    let copy = PredefinedMenuItem::copy(app, None)?;
    let paste = PredefinedMenuItem::paste(app, None)?;
    let select_all = PredefinedMenuItem::select_all(app, None)?;
    let focus_search = MenuItemBuilder::with_id("focus_search", "Focus Search")
        .accelerator("Cmd+P")
        .build(app)?;

    let edit_menu = Submenu::with_items(
        app,
        "Edit",
        true,
        &[&undo, &redo_item, &cut, &copy, &paste, &select_all, &focus_search],
    )?;

    // App menu (this appears first with the app name on macOS)
    let about_metadata = AboutMetadataBuilder::new()
        .name(Some("Shell Script Manager"))
        .version(Some(app.package_info().version.to_string()))
        // Suppress AppKit's Info.plist CFBundleVersion fallback so the panel
        // displays "Version X.Y.Z" instead of "Version X.Y.Z (X.Y.Z)".
        .short_version(Some(""))
        .build();
    let about = PredefinedMenuItem::about(
        app,
        Some("About Shell Script Manager"),
        Some(about_metadata),
    )?;
    let separator = PredefinedMenuItem::separator(app)?;
    let quit = PredefinedMenuItem::quit(app, Some("Quit Shell Script Manager"))?;

    let app_menu = Submenu::with_items(
        app,
        "Shell Script Manager",
        true,
        &[&about, &separator, &quit],
    )?;

    let menu = MenuBuilder::new(app)
        .item(&app_menu)
        .item(&edit_menu)
        .build()?;

    app.set_menu(menu)?;

    Ok(())
}

// Handle menu events
#[cfg(target_os = "macos")]
fn setup_menu_handlers(app: &tauri::App) {
    use tauri::Emitter;

    app.on_menu_event(move |app, event| {
        if event.id() == "undo" || event.id() == "redo" {
            let event_name = if event.id() == "undo" {
                "history-undo"
            } else {
                "history-redo"
            };
            // The focused window may be a markdown subwindow, not "main".
            let target = app
                .webview_windows()
                .into_values()
                .find(|window| window.is_focused().unwrap_or(false))
                .or_else(|| app.get_webview_window("main"));
            if let Some(window) = target {
                window.emit(event_name, ()).unwrap_or_else(|e| {
                    eprintln!("Failed to emit {} event: {}", event_name, e);
                });
            }
        }

        if event.id() == "focus_search" {
            if let Some(window) = app.get_webview_window("main") {
                let _ = window.set_focus();
                window.emit("focus-search", ()).unwrap_or_else(|e| {
                    eprintln!("Failed to emit focus-search event: {}", e);
                });
            }
        }
    });
}

// Open DevTools in debug mode
#[cfg(debug_assertions)]
fn open_devtools(app: &tauri::App) {
    let windows = app.webview_windows();
    if let Some(window) = windows.values().next() {
        window.open_devtools();
    }
}
