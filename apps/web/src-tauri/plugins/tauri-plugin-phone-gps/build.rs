const COMMANDS: &[&str] = &[
    "status",
    "link",
    "unlink",
    "start",
    "stop",
    "ask_battery",
    "open_autostart",
    "clear_session",
    "start_sos",
    "take_sos",
    "check_permissions",
    "request_permissions",
];

fn main() {
    tauri_plugin::Builder::new(COMMANDS)
        .android_path("android")
        .build();
}
