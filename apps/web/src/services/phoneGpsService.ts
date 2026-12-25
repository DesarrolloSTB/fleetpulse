import { checkPermissions, invoke, isTauri, requestPermissions, type PermissionState } from "@tauri-apps/api/core";

export interface PhoneGpsStatus {
  state: "idle" | "collecting";
  linked: boolean;
  plate: string | null;
  /** The maker of the phone closes apps: the user must allow FleetPulse in its own setting. */
  needsAutostart?: boolean;
}

export interface PhoneGpsPermissions {
  location: PermissionState;
  notifications: PermissionState;
}

function isAvailable(): boolean {
  return isTauri() && import.meta.env.TAURI_ANDROID === true;
}

async function onAndroid<T>(action: () => Promise<T>): Promise<T> {
  if (!isAvailable()) throw new Error("Phone GPS requires the Android app");
  return action();
}

function command(name: string, args?: Record<string, string>) {
  return onAndroid(() => invoke<PhoneGpsStatus>(`plugin:phone-gps|${name}`, args));
}

export const phoneGpsService = {
  isAvailable,
  status: () => command("status"),
  link: (vehicleId: string, plate: string, jwt: string, apiBaseUrl: string) =>
    command("link", { vehicleId, plate, jwt, apiBaseUrl }),
  unlink: (jwt: string) => command("unlink", { jwt }),
  start: () => command("start"),
  stop: () => command("stop"),
  openAutostart: () => command("open_autostart"),
  clearSession: () => command("clear_session"),
  checkPermissions: () => onAndroid(() => checkPermissions<PhoneGpsPermissions>("phone-gps")),
  requestPermissions: () => onAndroid(() => requestPermissions<PhoneGpsPermissions>("phone-gps")),
};
