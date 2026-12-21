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
    plate: Option<String>,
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

pub struct PhoneGps<R: Runtime> {
    #[cfg(target_os = "android")]
    handle: PluginHandle<R>,
    #[cfg(not(target_os = "android"))]
    _runtime: PhantomData<R>,
}

impl<R: Runtime> PhoneGps<R> {
    async fn status(&self) -> Result<Status, String> {
        #[cfg(target_os = "android")]
        {
            self.handle
                .run_mobile_plugin_async("status", ())
                .await
                .map_err(|error| error.to_string())
        }
        #[cfg(not(target_os = "android"))]
        {
            Ok(Status {
                state: "unsupported".to_string(),
                linked: false,
                plate: None,
            })
        }
    }

    async fn link(&self, args: LinkArgs) -> Result<Status, String> {
        #[cfg(target_os = "android")]
        {
            self.handle
                .run_mobile_plugin_async("link", args)
                .await
                .map_err(|error| error.to_string())
        }
        #[cfg(not(target_os = "android"))]
        {
            let _ = args;
            Err("Only Android can be linked as a phone GPS".to_string())
        }
    }

    async fn unlink(&self, jwt: String) -> Result<Status, String> {
        #[cfg(target_os = "android")]
        {
            self.handle
                .run_mobile_plugin_async("unlink", UnlinkArgs { jwt })
                .await
                .map_err(|error| error.to_string())
        }
        #[cfg(not(target_os = "android"))]
        {
            let _ = jwt;
            Err("Only Android can be linked as a phone GPS".to_string())
        }
    }
}

#[tauri::command]
async fn status<R: Runtime>(app: AppHandle<R>) -> Result<Status, String> {
    app.state::<PhoneGps<R>>().status().await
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
    app.state::<PhoneGps<R>>().link(args).await
}

#[tauri::command]
async fn unlink<R: Runtime>(app: AppHandle<R>, jwt: String) -> Result<Status, String> {
    app.state::<PhoneGps<R>>().unlink(jwt).await
}

pub fn init<R: Runtime>() -> TauriPlugin<R> {
    Builder::new("phone-gps")
        .invoke_handler(tauri::generate_handler![status, link, unlink])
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
