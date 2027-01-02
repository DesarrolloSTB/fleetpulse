import type { Language, Status } from "@fleetpulse/ui";
import type { Movement, Signal, Vehicle, VehicleDevices } from "../../model/vehicle";
import { timeAgo, timeLabel } from "../shared/format";
import { VEHICLE_TEXTS } from "./texts";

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
  /** The speed that opens an alert. */
  speedLimit?: number;
  lastPosition: string;
  /** Time of the last position as the API sends it, for "5 min ago". */
  recordedAt?: string;
  stoppedAt?: string;
  /** [lat, lon] for the map, null when the device never reported. */
  position: [number, number] | null;
  /** Engine on (true) or off (false) from live.ignition; null when the device does not report it. */
  ignition: boolean | null;
  /** Battery of the GPS or the phone, or a text when the vehicle does not feed the GPS (FTW-238). */
  battery: string;
  /** Last signals of the device (FTW-304). Not set when the device does not report them. */
  gpsSignal?: Signal;
  mobileSignal?: Signal;
  /** Only while it reports with the engine on, or with a phone (FTW-314). */
  movement?: Movement;
  /** Its GPS and its phone (FTW-353). Not set when the phone is the only device. */
  devices?: VehicleDevices;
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
export function toVehicleRow(vehicle: Vehicle, language: Language = "en"): VehicleRow {
  const t = VEHICLE_TEXTS[language];
  const live = vehicle.live ?? null;
  const reports = live?.status === "ONLINE" || live?.status === "PARKED";
  // The engine can stop before the next position: the speed of the last one is not true any more.
  const kmh = live?.status === "PARKED" ? 0 : live?.speed;
  const speed = kmh == null ? NO_VALUE : `${Math.round(kmh)} km/h`;
  return {
    id: vehicle.id ?? "",
    plate: vehicle.plate,
    model: vehicle.model,
    type: vehicle.type,
    deviceType: vehicle.device.type,
    status: live === null ? "no-data" : live.status && Object.hasOwn(BADGES, live.status) ? BADGES[live.status] : "offline",
    speed: kmh == null || reports ? speed : t.lastSpeed(speed),
    kmh,
    speedLimit: vehicle.speedLimit,
    recordedAt: live?.recordedAt,
    lastPosition: live === null ? t.neverReported : timeLabel(live.recordedAt, language),
    stoppedAt: live?.status === "TRACKING_STOPPED" && live.stoppedAt ? timeLabel(live.stoppedAt, language) : undefined,
    position: live === null ? null : [live.lat, live.lon],
    ignition: live?.ignition ?? null,
    battery: live?.powered === false ? t.noPower : live?.battery == null ? NO_VALUE : `${live.battery}%`,
    gpsSignal: live?.gpsSignal,
    mobileSignal: live?.mobileSignal,
    movement: live?.status === "ONLINE" ? live.movement : undefined,
    devices: vehicle.devices,
    watchSince: vehicle.watchSince,
    driver: vehicle.driverName ?? undefined,
    pending:
      vehicle.device.installationStatus === "PENDING"
        ? vehicle.device.type === "PHONE"
          ? t.phoneNotLinked
          : t.gpsPending
        : undefined,
  };
}

/** A parked GPS says that the vehicle is still there without a new position (FTW-353). */
export const lastNewsAt = ({ status, devices, recordedAt }: VehicleRow) =>
  (status === "parked" && devices?.gps?.on ? devices.gps.lastAt : recordedAt);

/** The complete date is in the detail of the vehicle (FTW-286). */
export function lastPosition(row: VehicleRow, language: Language = "en"): string {
  const newsAt = lastNewsAt(row);
  return newsAt ? timeAgo(newsAt, language) : row.lastPosition;
}

export const signalText = (signal?: Signal, language: Language = "en") => (signal ? VEHICLE_TEXTS[language].signals[signal] : NO_VALUE);

/** It takes the place of "Online" in the badge. */
export const movementText = ({ movement }: VehicleRow, language: Language = "en") =>
  movement && (movement.moving ? VEHICLE_TEXTS[language].moving : VEHICLE_TEXTS[language].stopped);

const PAUSE_MS = 2 * 60_000;

/** It moves, or it stopped less than two minutes ago: a traffic light is not the end of the trip (FTW-377). */
export const isDriving = ({ movement }: VehicleRow) =>
  !!movement && (movement.moving || Date.now() - Date.parse(movement.since ?? "") < PAUSE_MS);

/** Its speed as a number, only while it moves (FTW-363). */
export const movingSpeed = ({ movement, kmh }: VehicleRow) => (movement?.moving && kmh !== undefined ? Math.round(kmh) : undefined);

/** Engine text; the GPS only reports on or off, and says nothing on some devices (FTW-172). */
export function engineText(ignition: boolean | null, language: Language = "en"): string {
  const { notAvailable, on, off } = VEHICLE_TEXTS[language];
  if (ignition === null) return notAvailable;
  return ignition ? on : off;
}
