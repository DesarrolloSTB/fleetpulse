// Entry point shared by desktop (main.rs) and Android (mobile_entry_point).
// The app shows the React build of apps/web with the local phone-gps plugin.
#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    tauri::Builder::default()
        .plugin(tauri_plugin_phone_gps::init())
        .run(tauri::generate_context!())
        .expect("error while running the FleetPulse fleet app");
}
