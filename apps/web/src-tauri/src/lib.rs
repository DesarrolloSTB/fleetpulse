// Entry point shared by desktop (main.rs) and Android (mobile_entry_point).
// The app shows the React build of apps/web with the local phone-gps plugin.
#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    let builder = tauri::Builder::default();
    #[cfg(desktop)]
    let builder = desktop_window::add_plugins(builder);
    let builder = builder
        .plugin(tauri_plugin_dialog::init())
        .plugin(tauri_plugin_fs::init())
        .plugin(tauri_plugin_opener::init())
        .plugin(tauri_plugin_phone_gps::init());
    #[cfg(any(target_os = "linux", target_os = "macos", target_os = "ios"))]
    let builder = builder.plugin(login_return::plugin());
    builder
        .build(tauri::generate_context!())
        .expect("error while running the FleetPulse fleet app")
        .run(|_app, _event| {
            #[cfg(target_os = "android")]
            background::on_event(_app, _event);
        });
}

// One window per app (FTW-225): opening it again shows the open one, with its last size and place.
#[cfg(desktop)]
mod desktop_window {
    use tauri::{Builder, Manager, Wry};
    use tauri_plugin_window_state::StateFlags;

    pub fn add_plugins(builder: Builder<Wry>) -> Builder<Wry> {
        builder
            // It must be the first plugin, so a second copy ends before it does anything else.
            .plugin(tauri_plugin_single_instance::init(|app, _args, _cwd| {
                if let Some(window) = app.get_webview_window("main") {
                    let _ = window.unminimize();
                    let _ = window.show();
                    let _ = window.set_focus();
                }
            }))
            .plugin(
                tauri_plugin_window_state::Builder::default()
                    .with_state_flags(
                        StateFlags::SIZE | StateFlags::POSITION | StateFlags::MAXIMIZED,
                    )
                    .build(),
            )
    }
}

// The phone GPS service lives in this process, so removing the app from the recent apps
// must not end it. When the app opens again, Android gives a new screen without a window.
#[cfg(target_os = "android")]
mod background {
    use tauri::{AppHandle, RunEvent, WebviewWindowBuilder};

    pub fn on_event(app: &AppHandle, event: RunEvent) {
        match event {
            RunEvent::ExitRequested { code: None, api, .. } => api.prevent_exit(),
            RunEvent::ActivityRequested { activity_id, .. } => {
                // It fails when the user closes the app again at once: the tracking must go on.
                let _ = WebviewWindowBuilder::from_config(app, &app.config().app.windows[0])
                    .and_then(|window| window.activity_id(activity_id).build());
            }
            _ => {}
        }
    }
}

// WebKit refuses a redirect from Keycloak to tauri://localhost. The login returns to
// http://tauri.localhost (see src/auth/oidcConfig.ts), which is stopped here and opened in the app.
#[cfg(any(target_os = "linux", target_os = "macos", target_os = "ios"))]
mod login_return {
    use tauri::{plugin, Url, Wry};

    pub fn plugin() -> plugin::TauriPlugin<Wry> {
        plugin::Builder::new("login-return")
            .on_navigation(|webview, url| {
                let Some(target) = app_url(url) else { return true };
                let webview = webview.clone();
                // Tauri holds a lock during this callback: navigate after it returns.
                tauri::async_runtime::spawn(async move { webview.navigate(target) });
                false
            })
            .build()
    }

    fn app_url(url: &Url) -> Option<Url> {
        let path = url.as_str().strip_prefix("http://tauri.localhost/")?;
        format!("tauri://localhost/{path}").parse().ok()
    }

    #[test]
    fn only_the_login_return_opens_in_the_app() {
        let app = |url: &str| app_url(&url.parse().unwrap()).map(String::from);
        assert_eq!(
            app("http://tauri.localhost/callback?state=a&code=b").as_deref(),
            Some("tauri://localhost/callback?state=a&code=b")
        );
        assert_eq!(app("http://tauri.localhost.example.com/callback"), None);
        assert_eq!(app("https://grupo1qa.programacionwebuce.net/auth/"), None);
    }
}
