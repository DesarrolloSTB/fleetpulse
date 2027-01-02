use serde::{Deserialize, Serialize};
use std::collections::BTreeMap;
use tauri::{
    plugin::{Builder, TauriPlugin},
    AppHandle, Manager, Runtime,
};

#[cfg(target_os = "android")]
use tauri::plugin::PluginHandle;
#[cfg(not(target_os = "android"))]
use std::marker::PhantomData;

#[derive(Deserialize, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct Status {
    state: String,
    linked: bool,
    plate: Option<String>,
    needs_battery: bool,
    needs_autostart: bool,
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct LinkArgs {
    vehicle_id: String,
    plate: String,
    jwt: String,
    api_base_url: String,
}

#[derive(Serialize)]
struct UnlinkArgs {
    jwt: String,
}

#[cfg(target_os = "android")]
#[derive(Serialize)]
struct OpenLinkArgs {
    url: String,
}

pub struct PhoneGps<R: Runtime> {
    #[cfg(target_os = "android")]
    handle: PluginHandle<R>,
    #[cfg(not(target_os = "android"))]
    _runtime: PhantomData<fn() -> R>, // PhantomData<R> is not Send or Sync
}

impl<R: Runtime> PhoneGps<R> {
    async fn call<T: serde::de::DeserializeOwned>(
        &self,
        name: &str,
        args: impl Serialize,
    ) -> Result<T, String> {
        #[cfg(target_os = "android")]
        {
            self.handle
                .run_mobile_plugin_async(name, args)
                .await
                .map_err(|error| error.to_string())
        }
        #[cfg(not(target_os = "android"))]
        {
            let _ = (name, args);
            Err("Only Android can be linked as a phone GPS".to_string())
        }
    }
}

#[tauri::command]
async fn status<R: Runtime>(app: AppHandle<R>) -> Result<Status, String> {
    #[cfg(target_os = "android")]
    return app.state::<PhoneGps<R>>().call("status", ()).await;
    #[cfg(not(target_os = "android"))]
    {
        let _ = app;
        Ok(Status {
            state: "unsupported".into(),
            linked: false,
            plate: None,
            needs_battery: false,
            needs_autostart: false,
        })
    }
}

#[tauri::command]
async fn link<R: Runtime>(
    app: AppHandle<R>,
    vehicle_id: String,
    plate: String,
    jwt: String,
    api_base_url: String,
) -> Result<Status, String> {
    let args = LinkArgs {
        vehicle_id,
        plate,
        jwt,
        api_base_url,
    };
    app.state::<PhoneGps<R>>().call("link", args).await
}

#[tauri::command]
async fn unlink<R: Runtime>(app: AppHandle<R>, jwt: String) -> Result<Status, String> {
    app.state::<PhoneGps<R>>().call("unlink", UnlinkArgs { jwt }).await
}

#[tauri::command]
async fn start<R: Runtime>(app: AppHandle<R>) -> Result<Status, String> {
    app.state::<PhoneGps<R>>().call("start", ()).await
}

#[tauri::command]
async fn stop<R: Runtime>(app: AppHandle<R>) -> Result<Status, String> {
    app.state::<PhoneGps<R>>().call("stop", ()).await
}

#[tauri::command]
async fn ask_battery<R: Runtime>(app: AppHandle<R>) -> Result<Status, String> {
    app.state::<PhoneGps<R>>().call("askBattery", ()).await
}

#[tauri::command]
async fn open_autostart<R: Runtime>(app: AppHandle<R>) -> Result<Status, String> {
    app.state::<PhoneGps<R>>().call("openAutostart", ()).await
}

#[tauri::command]
async fn clear_session<R: Runtime>(app: AppHandle<R>) -> Result<Status, String> {
    app.state::<PhoneGps<R>>().call("clearSession", ()).await
}

/// An admin or an owner gets the SOS (FTW-120) and the theft alerts (FTW-354) on this phone, also with the app closed.
#[tauri::command]
async fn start_sos<R: Runtime>(app: AppHandle<R>) -> Result<BTreeMap<String, String>, String> {
    app.state::<PhoneGps<R>>().call("startSos", ()).await
}

#[tauri::command]
async fn take_sos<R: Runtime>(app: AppHandle<R>) -> Result<BTreeMap<String, String>, String> {
    app.state::<PhoneGps<R>>().call("takeSos", ()).await
}

#[tauri::command]
async fn check_permissions<R: Runtime>(app: AppHandle<R>) -> Result<BTreeMap<String, String>, String> {
    app.state::<PhoneGps<R>>().call("checkPermissions", ()).await
}

#[derive(Serialize)]
struct PermissionArgs {
    permissions: Option<Vec<String>>,
}

#[tauri::command]
async fn request_permissions<R: Runtime>(
    app: AppHandle<R>,
    permissions: Option<Vec<String>>,
) -> Result<BTreeMap<String, String>, String> {
    app.state::<PhoneGps<R>>()
        .call("requestPermissions", PermissionArgs { permissions })
        .await
}

/// The view of Android cannot open a phone (FTW-187) or an email link (FTW-281): the dialer or the email app does it.
#[cfg(target_os = "android")]
fn open_link<R: Runtime>(app: &AppHandle<R>, url: &str) {
    let (app, args) = (app.clone(), OpenLinkArgs { url: url.into() });
    tauri::async_runtime::spawn(async move { app.state::<PhoneGps<R>>().call::<Status>("openLink", args).await });
}

pub fn init<R: Runtime>() -> TauriPlugin<R> {
    Builder::new("phone-gps")
        .invoke_handler(tauri::generate_handler![
            status, link, unlink, start, stop, ask_battery, open_autostart, clear_session,
            start_sos, take_sos, check_permissions, request_permissions
        ])
        .on_navigation(|_webview, url| {
            let other_app = matches!(url.scheme(), "tel" | "mailto");
            #[cfg(target_os = "android")]
            if other_app {
                open_link(_webview.app_handle(), url.as_str());
            }
            // Windows asks which app to use. On the others the link does nothing, because it would leave the app.
            !other_app || cfg!(windows)
        })
        .setup(|app, _api| {
            #[cfg(target_os = "android")]
            let phone_gps = PhoneGps {
                handle: _api
                    .register_android_plugin("com.fleetpulse.phonegps", "PhoneGpsPlugin")?,
            };
            #[cfg(not(target_os = "android"))]
            let phone_gps = PhoneGps::<R> {
                _runtime: PhantomData,
            };

            app.manage(phone_gps);
            Ok(())
        })
        .build()
}
