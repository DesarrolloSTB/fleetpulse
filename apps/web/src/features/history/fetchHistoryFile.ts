import type { Me } from "../../model/user";
import type { Vehicle } from "../../model/vehicle";
import { fetchAddress } from "../../services/addressService";
import { fetchAlertsBetween } from "../../services/alertService";
import { ApiError } from "../../services/apiClient";
import { fetchStats } from "../../services/statsService";
import { fetchTripsBetween } from "../../services/tripService";
import { addressLabel } from "../shared/format";
import type { Language } from "../shared/language";
import { historyFile, type VehicleHistory } from "./historyFile";
import { positionKey } from "./sheet";

const WAIT_MILLIS = 10_000;

/** The gateway limits the requests of each minute, and an account can have more vehicles and places than that. */
async function patient<T>(request: () => Promise<T>, attempts = 7): Promise<T> {
  try {
    return await request();
  } catch (error) {
    if (!(error instanceof ApiError && error.status === 429) || attempts === 1) throw error;
    await new Promise((resolve) => setTimeout(resolve, WAIT_MILLIS));
    return patient(request, attempts - 1);
  }
}

/** The street of each alert, and of each place of a trip that has no name. One without an answer is left out. */
async function fetchStreets(token: string, vehicles: VehicleHistory[], language: Language, onStreet: (done: number, total: number) => void) {
  const positions = new Map<string, { lat: number; lon: number }>();
  for (const { trips, alerts } of vehicles) {
    for (const place of trips.flatMap(({ origin, destination }) => [origin, destination])) {
      if (!place.name) positions.set(positionKey(place), place);
    }
    for (const { lat, lon } of alerts) if (lat != null && lon != null) positions.set(positionKey({ lat, lon }), { lat, lon });
  }
  const streets = new Map<string, string>();
  let done = 0;
  // One by one: the map service accepts one new place per second.
  for (const [key, { lat, lon }] of positions) {
    onStreet(++done, positions.size);
    streets.set(key, addressLabel(await patient(() => fetchAddress(token, lat, lon)).catch(() => undefined), language));
  }
  return streets;
}

/** The Excel file of these vehicles, from one day to another, both included. */
export async function fetchHistoryFile(
  token: string, me: Me, chosen: Vehicle[], from: string, to: string, language: Language,
  onStreet: (done: number, total: number) => void,
) {
  const hasTrips = me.plan !== "PERSONAL";
  const alerts = await patient(() => fetchAlertsBetween(token, from, to));
  const trips = hasTrips ? await patient(() => fetchTripsBetween(token, from, to)) : [];
  const vehicles: VehicleHistory[] = [];
  // One by one: each answer reads all the positions of the vehicle.
  for (const { id, plate, driverName } of chosen) {
    const stats = await patient(() => fetchStats(token, id!, from, to));
    vehicles.push({
      plate,
      driver: driverName,
      // A day that has only alerts has no real numbers.
      stats: stats.filter(({ hasPositions }) => hasPositions !== false),
      trips: trips.filter(({ vehicleId }) => vehicleId === id).flatMap(({ routes }) => routes).filter(({ startedAt }) => startedAt),
      alerts: alerts.filter(({ vehicleId }) => vehicleId === id),
    });
  }
  const streets = await fetchStreets(token, vehicles, language, onStreet);
  return historyFile({ company: me.accountName, user: me.name, from, to, hasTrips, vehicles, streets, language });
}
