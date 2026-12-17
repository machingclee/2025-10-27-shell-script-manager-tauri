#[cfg(target_os = "macos")]
mod macos {
    use cocoa::appkit::NSBackingStoreType::NSBackingStoreBuffered;
    use cocoa::appkit::NSWindowStyleMask;
    use cocoa::base::{id, nil, BOOL, NO, YES};
    use cocoa::foundation::{NSPoint, NSRect, NSSize, NSString};
    use objc::declare::ClassDecl;
    use objc::runtime::{Class, Object, Sel};
    use std::ffi::c_void;
    use std::path::PathBuf;
    use std::sync::OnceLock;
    use tokio::sync::oneshot;

    #[link(name = "WebKit", kind = "framework")]
    extern "C" {}

    #[link(name = "AppKit", kind = "framework")]
    extern "C" {
        static NSPrintJobDisposition: id;
        static NSPrintSaveJob: id;
        static NSPrintJobSavingURL: id;
        static NSPrintHeaderAndFooter: id;
    }

    struct PdfExportContext {
        tx: Option<oneshot::Sender<Result<(), String>>>,
        pdf_path: PathBuf,
        html_path: PathBuf,
        window: id,
        webview: id,
        finished: bool,
    }

    static DELEGATE_CLASS: OnceLock<&'static Class> = OnceLock::new();

    fn get_delegate_class() -> &'static Class {
        DELEGATE_CLASS.get_or_init(|| unsafe {
            let superclass = Class::get("NSObject").expect("NSObject class not found");
            let mut decl = ClassDecl::new("SsmPdfExportDelegate", superclass)
                .expect("Failed to declare SsmPdfExportDelegate");

            decl.add_ivar::<*mut c_void>("_ctx");

            extern "C" fn did_finish_navigation(
                this: &Object,
                _cmd: Sel,
                webview: id,
                _navigation: id,
            ) {
                unsafe {
                    let ctx_ptr: *mut c_void = *this.get_ivar("_ctx");
                    if ctx_ptr.is_null() {
                        return;
                    }
                    let ctx = &mut *(ctx_ptr as *mut PdfExportContext);
                    if ctx.finished {
                        return;
                    }

                    // Build NSPrintInfo configured to save paginated A4 PDF directly to disk
                    let shared_info: id = msg_send![class!(NSPrintInfo), sharedPrintInfo];
                    let print_info: id = msg_send![shared_info, copy];
                    let dict: id = msg_send![print_info, dictionary];

                    let pdf_path_str = ctx.pdf_path.to_string_lossy();
                    let ns_pdf_path = NSString::alloc(nil).init_str(&pdf_path_str);
                    let pdf_url: id = msg_send![class!(NSURL), fileURLWithPath: ns_pdf_path];

                    let _: () = msg_send![dict, setObject: NSPrintSaveJob forKey: NSPrintJobDisposition];
                    let _: () = msg_send![dict, setObject: pdf_url forKey: NSPrintJobSavingURL];

                    // Suppress default browser-style URL/date header and footer
                    let ns_no: id = msg_send![class!(NSNumber), numberWithBool: NO];
                    let _: () = msg_send![dict, setObject: ns_no forKey: NSPrintHeaderAndFooter];

                    // A4 paper (595.28 x 841.89 pt) with 36 pt (~12.7 mm) margins
                    let a4_size = NSSize::new(595.28, 841.89);
                    let _: () = msg_send![print_info, setPaperSize: a4_size];
                    let _: () = msg_send![print_info, setLeftMargin: 36.0f64];
                    let _: () = msg_send![print_info, setRightMargin: 36.0f64];
                    let _: () = msg_send![print_info, setTopMargin: 36.0f64];
                    let _: () = msg_send![print_info, setBottomMargin: 36.0f64];
                    // 1 = NSPrintingPaginationModeFit, 0 = NSPrintingPaginationModeAutomatic
                    let _: () = msg_send![print_info, setHorizontalPagination: 1usize];
                    let _: () = msg_send![print_info, setVerticalPagination: 0usize];
                    let _: () = msg_send![print_info, setHorizontallyCentered: NO];
                    let _: () = msg_send![print_info, setVerticallyCentered: NO];

                    let print_op: id =
                        msg_send![webview, printOperationWithPrintInfo: print_info];
                    let _: () = msg_send![ns_pdf_path, release];
                    let _: () = msg_send![print_info, release];

                    if print_op == nil {
                        finish_export(
                            this as *const Object as id,
                            Err("WKWebView returned nil print operation".to_string()),
                        );
                        return;
                    }

                    let _: () = msg_send![print_op, setShowsPrintPanel: NO];
                    let _: () = msg_send![print_op, setShowsProgressPanel: NO];

                    let this_id = this as *const Object as id;
                    let _: () = msg_send![
                        print_op,
                        runOperationModalForWindow: ctx.window
                        delegate: this_id
                        didRunSelector: sel!(printOperationDidRun:success:contextInfo:)
                        contextInfo: std::ptr::null_mut::<c_void>()
                    ];
                }
            }

            extern "C" fn did_fail_navigation(
                this: &Object,
                _cmd: Sel,
                _webview: id,
                _navigation: id,
                error: id,
            ) {
                unsafe {
                    let msg = ns_error_message(error);
                    finish_export(
                        this as *const Object as id,
                        Err(format!("Failed to render HTML for PDF: {}", msg)),
                    );
                }
            }

            extern "C" fn did_fail_provisional_navigation(
                this: &Object,
                _cmd: Sel,
                _webview: id,
                _navigation: id,
                error: id,
            ) {
                unsafe {
                    let msg = ns_error_message(error);
                    finish_export(
                        this as *const Object as id,
                        Err(format!("Failed to load HTML for PDF: {}", msg)),
                    );
                }
            }

            extern "C" fn print_operation_did_run(
                this: &Object,
                _cmd: Sel,
                _print_op: id,
                success: BOOL,
                _context_info: *mut c_void,
            ) {
                unsafe {
                    let is_main: BOOL = msg_send![class!(NSThread), isMainThread];
                    if is_main == YES {
                        let result = if success == YES {
                            Ok(())
                        } else {
                            Err("macOS print-to-PDF operation did not succeed".to_string())
                        };
                        finish_export(this as *const Object as id, result);
                    } else {
                        // AppKit's NSConcretePrintOperation can invoke the didRunSelector on its
                        // background printing thread. Hop back to the main thread before tearing
                        // down WKWebView / NSWindow (WebKit asserts main-thread access in
                        // removeFromSuperview).
                        let this_id = this as *const Object as id;
                        let ns_success: id = msg_send![class!(NSNumber), numberWithBool: success];
                        let _: () = msg_send![
                            this_id,
                            performSelectorOnMainThread: sel!(finishPrintExportOnMainThread:)
                            withObject: ns_success
                            waitUntilDone: NO
                        ];
                    }
                }
            }

            extern "C" fn finish_print_export_on_main_thread(
                this: &Object,
                _cmd: Sel,
                success_num: id,
            ) {
                unsafe {
                    let success: BOOL = if success_num != nil {
                        msg_send![success_num, boolValue]
                    } else {
                        NO
                    };
                    let result = if success == YES {
                        Ok(())
                    } else {
                        Err("macOS print-to-PDF operation did not succeed".to_string())
                    };
                    finish_export(this as *const Object as id, result);
                }
            }

            decl.add_method(
                sel!(webView:didFinishNavigation:),
                did_finish_navigation as extern "C" fn(&Object, Sel, id, id),
            );
            decl.add_method(
                sel!(webView:didFailNavigation:withError:),
                did_fail_navigation as extern "C" fn(&Object, Sel, id, id, id),
            );
            decl.add_method(
                sel!(webView:didFailProvisionalNavigation:withError:),
                did_fail_provisional_navigation as extern "C" fn(&Object, Sel, id, id, id),
            );
            decl.add_method(
                sel!(printOperationDidRun:success:contextInfo:),
                print_operation_did_run as extern "C" fn(&Object, Sel, id, BOOL, *mut c_void),
            );
            decl.add_method(
                sel!(finishPrintExportOnMainThread:),
                finish_print_export_on_main_thread as extern "C" fn(&Object, Sel, id),
            );

            decl.register()
        })
    }

    unsafe fn ns_error_message(error: id) -> String {
        if error == nil {
            return "Unknown error".to_string();
        }
        let desc: id = msg_send![error, localizedDescription];
        if desc == nil {
            return "Unknown error".to_string();
        }
        let c_str = NSString::UTF8String(desc);
        if c_str.is_null() {
            return "Unknown error".to_string();
        }
        std::ffi::CStr::from_ptr(c_str)
            .to_string_lossy()
            .into_owned()
    }

    unsafe fn finish_export(delegate: id, result: Result<(), String>) {
        let obj = &mut *delegate;
        let ctx_ptr: *mut c_void = *obj.get_ivar("_ctx");
        if ctx_ptr.is_null() {
            return;
        }
        obj.set_ivar::<*mut c_void>("_ctx", std::ptr::null_mut());

        let mut ctx = Box::from_raw(ctx_ptr as *mut PdfExportContext);
        ctx.finished = true;

        if ctx.webview != nil {
            let _: () = msg_send![ctx.webview, setNavigationDelegate: nil];
            let _: () = msg_send![ctx.webview, stopLoading];
            let _: () = msg_send![ctx.webview, removeFromSuperview];
            let _: () = msg_send![ctx.webview, release];
        }
        if ctx.window != nil {
            let _: () = msg_send![ctx.window, close];
            let _: () = msg_send![ctx.window, release];
        }

        let _ = std::fs::remove_file(&ctx.html_path);

        if let Some(tx) = ctx.tx.take() {
            let _ = tx.send(result);
        }

        // Balance the alloc/init retain on the delegate itself
        let _: () = msg_send![delegate, release];
    }

    pub async fn render_html_to_pdf(
        app: &tauri::AppHandle,
        html_path: PathBuf,
        pdf_path: PathBuf,
    ) -> Result<(), String> {
        let (tx, rx) = oneshot::channel::<Result<(), String>>();
        let html_path_clone = html_path.clone();
        let pdf_path_clone = pdf_path.clone();

        app.run_on_main_thread(move || unsafe {
            let frame = NSRect::new(NSPoint::new(0.0, 0.0), NSSize::new(800.0, 1000.0));
            let window_frame =
                NSRect::new(NSPoint::new(-10000.0, -10000.0), NSSize::new(800.0, 1000.0));

            let window_alloc: id = msg_send![class!(NSWindow), alloc];
            let window: id = msg_send![
                window_alloc,
                initWithContentRect: window_frame
                styleMask: NSWindowStyleMask::NSBorderlessWindowMask.bits()
                backing: NSBackingStoreBuffered as usize
                defer: NO
            ];
            let _: () = msg_send![window, setReleasedWhenClosed: NO];
            let _: () = msg_send![window, setAlphaValue: 0.0f64];
            let _: () = msg_send![window, setIgnoresMouseEvents: YES];

            let config: id = msg_send![class!(WKWebViewConfiguration), new];
            let webview_alloc: id = msg_send![class!(WKWebView), alloc];
            let webview: id = msg_send![
                webview_alloc,
                initWithFrame: frame
                configuration: config
            ];
            let _: () = msg_send![config, release];

            let content_view: id = msg_send![window, contentView];
            let _: () = msg_send![content_view, addSubview: webview];

            let delegate_cls = get_delegate_class();
            let delegate_alloc: id = msg_send![delegate_cls, alloc];
            let delegate: id = msg_send![delegate_alloc, init];

            let ctx = Box::new(PdfExportContext {
                tx: Some(tx),
                pdf_path: pdf_path_clone,
                html_path: html_path_clone.clone(),
                window,
                webview,
                finished: false,
            });
            (*delegate).set_ivar::<*mut c_void>("_ctx", Box::into_raw(ctx) as *mut c_void);

            let _: () = msg_send![webview, setNavigationDelegate: delegate];

            let html_str = html_path_clone.to_string_lossy();
            let ns_html_path = NSString::alloc(nil).init_str(&html_str);
            let html_url: id = msg_send![class!(NSURL), fileURLWithPath: ns_html_path];

            // Allow reading local file:// images referenced by the exported HTML
            let ns_root = NSString::alloc(nil).init_str("/");
            let read_access_url: id = msg_send![class!(NSURL), fileURLWithPath: ns_root];

            let _: id = msg_send![
                webview,
                loadFileURL: html_url
                allowingReadAccessToURL: read_access_url
            ];

            let _: () = msg_send![ns_html_path, release];
            let _: () = msg_send![ns_root, release];
        })
        .map_err(|e| format!("Failed to dispatch PDF export to main thread: {}", e))?;

        match tokio::time::timeout(std::time::Duration::from_secs(30), rx).await {
            Ok(Ok(res)) => res,
            Ok(Err(_)) => Err("PDF export channel closed unexpectedly".to_string()),
            Err(_) => Err("Timed out while generating PDF".to_string()),
        }
    }
}

fn sanitize_filename(name: &str) -> String {
    let cleaned: String = name
        .chars()
        .map(|c| match c {
            '/' | '\\' | ':' | '*' | '?' | '"' | '<' | '>' | '|' => '-',
            c if c.is_control() => ' ',
            _ => c,
        })
        .collect();
    let trimmed = cleaned.trim().trim_matches('.');
    if trimmed.is_empty() {
        "markdown-preview".to_string()
    } else {
        trimmed.chars().take(80).collect()
    }
}

#[tauri::command]
pub async fn write_and_open_pdf(
    app: tauri::AppHandle,
    html: String,
    title: Option<String>,
) -> Result<String, String> {
    use std::time::{SystemTime, UNIX_EPOCH};

    let ts = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_millis())
        .unwrap_or(0);

    let base_name = title
        .as_deref()
        .map(sanitize_filename)
        .unwrap_or_else(|| "markdown-preview".to_string());

    let temp_dir = std::env::temp_dir();
    let html_path = temp_dir.join(format!("markdown-pdf-src-{}.html", ts));
    let pdf_path = temp_dir.join(format!("{}-{}.pdf", base_name, ts));

    std::fs::write(&html_path, html.as_bytes())
        .map_err(|e| format!("Failed to write temporary HTML file: {}", e))?;

    #[cfg(target_os = "macos")]
    {
        macos::render_html_to_pdf(&app, html_path, pdf_path.clone()).await?;

        let pdf_path_str = pdf_path.to_string_lossy().to_string();
        std::process::Command::new("open")
            .arg(&pdf_path_str)
            .spawn()
            .map_err(|e| format!("Failed to open PDF: {}", e))?;

        Ok(pdf_path_str)
    }

    #[cfg(not(target_os = "macos"))]
    {
        let _ = (&app, &pdf_path);
        let _ = std::fs::remove_file(&html_path);
        Err("PDF export is currently supported on macOS only".to_string())
    }
}
