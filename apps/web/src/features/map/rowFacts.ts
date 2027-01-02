import type { VehicleRow } from "../vehicles/vehicleRow";
import { duration } from "./lastWeek";

export type Tone = "good" | "warning" | "danger" | "none";

const LOW_BATTERY = 15;

export function batteryTone(battery: string, noPower: string): Tone {
  if (battery === noPower) return "danger";
  const percent = Number.parseInt(battery);
  if (Number.isNaN(percent)) return "none";
  return percent <= LOW_BATTERY ? "warning" : "good";
}

/** For how long it moves, or is stopped (FTW-314): "5 min". */
export function movementTime({ movement }: VehicleRow): string | undefined {
  if (!movement?.since) return undefined;
  // The clock of this device can be behind the server.
  const minutes = Math.max(0, (Date.now() - Date.parse(movement.since)) / 60_000);
  return duration(minutes);
}
