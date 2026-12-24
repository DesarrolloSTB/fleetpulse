import type { Status } from "@fleetpulse/ui";
import type { Vehicle } from "../../model/vehicle";

// One table row, already formatted for the view.
export interface VehicleRow {
  id: string;
  plate: string;
  model: string;
  deviceType: string;
  /** Shown with StatusBadge (color, icon and text, NFR-05). */
  status: Status;
  speed: string;
  lastPosition: string;
  stoppedAt?: string;
  /** [lat, lon] for the map, null when the device never reported. */
  position: [number, number] | null;
  /** Engine on (true) or off (false) from live.ignition; null when the device does not report it. */
  ignition: boolean | null;
  /** Battery of the GPS or the phone, or "No power" when the vehicle does not feed the GPS (FTW-238). */
  battery: string;
  /** Text while the GPS has no IMEI or phone id yet (FTW-193). */
  pending?: string;
}

const NO_VALUE = "—";

/** core-api decides the status (FTW-195); the web only picks the badge. */
const BADGES = { ONLINE: "online", PARKED: "parked", NO_SIGNAL: "offline", TRACKING_STOPPED: "stopped" } as const;

function formatTime(iso: string, locale?: string): string {
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return NO_VALUE;
  return new Intl.DateTimeFormat(locale, { dateStyle: "short", timeStyle: "short" }).format(date);
}

/** Pure mapping from the API model to a row. `live` is absent when the device never reported. */
export function toVehicleRow(vehicle: Vehicle, locale?: string): VehicleRow {
  const live = vehicle.live ?? null;
  return {
    id: vehicle.id ?? "",
    plate: vehicle.plate,
    model: vehicle.model,
    deviceType: vehicle.device.type,
    status: live === null ? "no-data" : live.status && Object.hasOwn(BADGES, live.status) ? BADGES[live.status] : "offline",
    speed: live?.speed == null ? NO_VALUE : `${Math.round(live.speed)} km/h`,
    lastPosition: live === null ? "Never reported" : formatTime(live.recordedAt, locale),
    stoppedAt: live?.status === "TRACKING_STOPPED" && live.stoppedAt ? formatTime(live.stoppedAt, locale) : undefined,
    position: live === null ? null : [live.lat, live.lon],
    ignition: live?.ignition ?? null,
    battery: live?.powered === false ? "No power" : live?.battery == null ? NO_VALUE : `${live.battery}%`,
    pending:
      vehicle.device.installationStatus === "PENDING"
        ? vehicle.device.type === "PHONE"
          ? "Phone not linked"
          : "GPS installation pending"
        : undefined,
  };
}

/** Engine text; the GPS only reports on or off, and says nothing on some devices (FTW-172). */
export function engineText(ignition: boolean | null): string {
  if (ignition === null) return "Not available";
  return ignition ? "On" : "Off";
}
