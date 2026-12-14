// Entry point shared by desktop (main.rs) and Android (mobile_entry_point).
// The app only shows the React build of apps/web: no Rust commands or plugins yet.
#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    tauri::Builder::default()
        .run(tauri::generate_context!())
        .expect("error while running the FleetPulse fleet app");
}
