import { checkPermissions, invoke, isTauri, type PermissionState } from "@tauri-apps/api/core";

export interface PhoneGpsStatus {
  state: "idle" | "collecting";
  linked: boolean;
  plate: string | null;
  /** Android delays the points of an app with battery limits. */
  needsBattery?: boolean;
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
  askBattery: () => command("ask_battery"),
  openAutostart: () => command("open_autostart"),
  clearSession: () => command("clear_session"),
  /** The id of this phone, that rings with an SOS until the sign-out. Nothing in an app without Firebase. */
  startSos: () => onAndroid(() => invoke<{ phoneId?: string }>("plugin:phone-gps|start_sos")),
  /** The vehicle of the SOS notification that the person touched, only once. */
  takeSos: () => onAndroid(() => invoke<{ vehicleId?: string }>("plugin:phone-gps|take_sos")),
  checkPermissions: () => onAndroid(() => checkPermissions<PhoneGpsPermissions>("phone-gps")),
  /** Without a list it asks for all of them. */
  requestPermissions: (permissions?: (keyof PhoneGpsPermissions)[]) =>
    onAndroid(() => invoke<PhoneGpsPermissions>("plugin:phone-gps|request_permissions", { permissions })),
};
