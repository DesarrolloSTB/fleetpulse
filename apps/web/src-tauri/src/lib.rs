// Entry point shared by desktop (main.rs) and Android (mobile_entry_point).
// The app shows the React build of apps/web with the local phone-gps plugin.
#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    let builder = tauri::Builder::default().plugin(tauri_plugin_phone_gps::init());
    #[cfg(any(target_os = "linux", target_os = "macos", target_os = "ios"))]
    let builder = builder.plugin(login_return::plugin());
    builder
        .run(tauri::generate_context!())
        .expect("error while running the FleetPulse fleet app");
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
