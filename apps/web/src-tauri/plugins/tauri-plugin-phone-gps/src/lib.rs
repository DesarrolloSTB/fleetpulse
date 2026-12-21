use serde::{Deserialize, Serialize};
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
}

pub struct PhoneGps<R: Runtime> {
    #[cfg(target_os = "android")]
    handle: PluginHandle<R>,
    #[cfg(not(target_os = "android"))]
    _runtime: PhantomData<R>,
}

impl<R: Runtime> PhoneGps<R> {
    fn status(&self) -> Result<Status, String> {
        #[cfg(target_os = "android")]
        {
            self.handle
                .run_mobile_plugin("status", ())
                .map_err(|error| error.to_string())
        }
        #[cfg(not(target_os = "android"))]
        {
            Ok(Status {
                state: "unsupported".to_string(),
                linked: false,
            })
        }
    }
}

#[tauri::command]
fn status<R: Runtime>(app: AppHandle<R>) -> Result<Status, String> {
    app.state::<PhoneGps<R>>().status()
}

pub fn init<R: Runtime>() -> TauriPlugin<R> {
    Builder::new("phone-gps")
        .invoke_handler(tauri::generate_handler![status])
        .setup(|app, _api| {
            #[cfg(target_os = "android")]
            let phone_gps = PhoneGps {
                handle: _api
                    .register_android_plugin("com.fleetpulse.phonegps", "PhoneGpsPlugin")?,
            };
            #[cfg(not(target_os = "android"))]
            let phone_gps = PhoneGps {
                _runtime: PhantomData,
            };

            app.manage(phone_gps);
            Ok(())
        })
        .build()
}
