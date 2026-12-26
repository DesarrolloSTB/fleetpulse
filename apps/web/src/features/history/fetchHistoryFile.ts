import type { Vehicle } from "../../model/vehicle";
import { fetchAlertsBetween } from "../../services/alertService";
import { ApiError } from "../../services/apiClient";
import { fetchStats } from "../../services/statsService";
import { fetchTripsBetween } from "../../services/tripService";
import { historyFile, type History } from "./historyFile";

const WAIT_MILLIS = 10_000;

/** The gateway accepts 60 requests per minute, and an account can have more vehicles than that. */
async function patient<T>(request: () => Promise<T>, attempts = 7): Promise<T> {
  try {
    return await request();
  } catch (error) {
    if (!(error instanceof ApiError && error.status === 429) || attempts === 1) throw error;
    await new Promise((resolve) => setTimeout(resolve, WAIT_MILLIS));
    return patient(request, attempts - 1);
  }
}

/** The Excel file of these vehicles, from one day to another, both included. */
export async function fetchHistoryFile(token: string, vehicles: Vehicle[], hasTrips: boolean, from: string, to: string) {
  const plates = new Map(vehicles.map(({ id, plate }) => [id, plate]));
  const alerts = await patient(() => fetchAlertsBetween(token, from, to));
  const trips = hasTrips ? await patient(() => fetchTripsBetween(token, from, to)) : undefined;
  const days: History["days"] = [];
  // One by one: each answer reads all the positions of the vehicle.
  for (const { id, plate } of vehicles) {
    days.push({ plate, stats: await patient(() => fetchStats(token, id!, from, to)) });
  }
  return historyFile({
    trips: trips?.filter(({ vehicleId }) => plates.has(vehicleId)),
    days,
    alerts: alerts.flatMap((alert) => {
      const plate = plates.get(alert.vehicleId);
      return plate === undefined ? [] : [{ plate, alert }];
    }),
  });
}
