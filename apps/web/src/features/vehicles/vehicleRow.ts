import type { Status } from "@fleetpulse/ui";
import type { Movement, Signal, Vehicle } from "../../model/vehicle";
import { timeAgo, timeLabel } from "../shared/format";

// One table row, already formatted for the view.
export interface VehicleRow {
  id: string;
  plate: string;
  model: string;
  /** Picks the silhouette on the map and in the list (FTW-236). */
  type: Vehicle["type"];
  deviceType: string;
  /** Shown with StatusBadge (color, icon and text, NFR-05). */
  status: Status;
  speed: string;
  /** Last speed as a number. Not set when the device does not send it. */
  kmh?: number;
  lastPosition: string;
  /** Time of the last position as the API sends it, for "5 min ago". */
  recordedAt?: string;
  stoppedAt?: string;
  /** [lat, lon] for the map, null when the device never reported. */
  position: [number, number] | null;
  /** Engine on (true) or off (false) from live.ignition; null when the device does not report it. */
  ignition: boolean | null;
  /** Battery of the GPS or the phone, or "No power" when the vehicle does not feed the GPS (FTW-238). */
  battery: string;
  /** Last signals of the device (FTW-304). Not set when the device does not report them. */
  gpsSignal?: Signal;
  mobileSignal?: Signal;
  /** Only while it reports with the engine on, or with a phone (FTW-314). */
  movement?: Movement;
  /** Since when somebody watches it (FTW-313). */
  watchSince?: string;
  /** Name of its driver, when it has one. */
  driver?: string;
  /** It has an open SOS (FTW-187). */
  sos?: boolean;
  /** Text while the GPS has no IMEI or phone id yet (FTW-193). */
  pending?: string;
}

const NO_VALUE = "—";

/** core-api decides the status (FTW-195); the web only picks the badge. */
const BADGES = { ONLINE: "online", PARKED: "parked", NO_SIGNAL: "offline", TRACKING_STOPPED: "stopped" } as const;

/** False when the data on the screen is old: without signal, or with the tracking stopped. */
export const reportsNow = (row: VehicleRow) => row.status === "online" || row.status === "parked";

/** Pure mapping from the API model to a row. `live` is absent when the device never reported. */
export function toVehicleRow(vehicle: Vehicle): VehicleRow {
  const live = vehicle.live ?? null;
  const reports = live?.status === "ONLINE" || live?.status === "PARKED";
  // The engine can stop before the next position: the speed of the last one is not true any more.
  const kmh = live?.status === "PARKED" ? 0 : live?.speed;
  return {
    id: vehicle.id ?? "",
    plate: vehicle.plate,
    model: vehicle.model,
    type: vehicle.type,
    deviceType: vehicle.device.type,
    status: live === null ? "no-data" : live.status && Object.hasOwn(BADGES, live.status) ? BADGES[live.status] : "offline",
    speed: kmh == null ? NO_VALUE : `${reports ? "" : "Last "}${Math.round(kmh)} km/h`,
    kmh,
    recordedAt: live?.recordedAt,
    lastPosition: live === null ? "Never reported" : timeLabel(live.recordedAt),
    stoppedAt: live?.status === "TRACKING_STOPPED" && live.stoppedAt ? timeLabel(live.stoppedAt) : undefined,
    position: live === null ? null : [live.lat, live.lon],
    ignition: live?.ignition ?? null,
    battery: live?.powered === false ? "No power" : live?.battery == null ? NO_VALUE : `${live.battery}%`,
    gpsSignal: live?.gpsSignal,
    mobileSignal: live?.mobileSignal,
    movement: live?.status === "ONLINE" ? live.movement : undefined,
    watchSince: vehicle.watchSince,
    driver: vehicle.driverName ?? undefined,
    pending:
      vehicle.device.installationStatus === "PENDING"
        ? vehicle.device.type === "PHONE"
          ? "Phone not linked"
          : "GPS installation pending"
        : undefined,
  };
}

/** The complete date is in the detail of the vehicle (FTW-286). */
export const lastPosition = (row: VehicleRow) => (row.recordedAt ? timeAgo(row.recordedAt) : row.lastPosition);

const SIGNALS = { NONE: "None", WEAK: "Weak", GOOD: "Good" } as const;

export const signalText = (signal?: Signal) => (signal ? SIGNALS[signal] : NO_VALUE);

/** It takes the place of "Online" in the badge. */
export const movementText = ({ movement }: VehicleRow) => movement && (movement.moving ? "Moving" : "Stopped");

/** Engine text; the GPS only reports on or off, and says nothing on some devices (FTW-172). */
export function engineText(ignition: boolean | null): string {
  if (ignition === null) return "Not available";
  return ignition ? "On" : "Off";
}
