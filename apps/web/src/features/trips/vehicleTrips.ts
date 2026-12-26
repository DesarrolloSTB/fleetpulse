import type { Trip, TripRoute, TripRouteInput } from "../../model/trips";

/** One trip, from A to B. The API calls it a route, inside the list of its vehicle (FTW-330). */
export interface TripStep {
  list: Trip;
  trip: TripRoute;
}

export interface VehicleTrips {
  vehicleId: string;
  plate: string;
  /** The trip that the vehicle does now. */
  now?: TripStep;
  /** The ones that wait, in order. */
  next: TripStep[];
  /** It finished one trip, and the next one starts alone when it leaves. */
  between: boolean;
}

export const TRIP_STATES: Record<TripRoute["status"], string> = {
  PLANNED: "Planned",
  ACTIVE: "On the way",
  ARRIVED: "Arrived",
  CANCELED: "Canceled",
};

const steps = (list: Trip): TripStep[] => list.routes.map((trip) => ({ list, trip }));

/** What each vehicle has to do. The vehicles on the road are first. */
export function openTrips(lists: Trip[]): VehicleTrips[] {
  const vehicles = new Map<string, VehicleTrips>();
  const order = (list: Trip) => (list.status === "ACTIVE" ? "0" : "1") + list.createdAt;
  const open = lists.filter(({ status }) => status === "ACTIVE" || status === "PLANNED").sort((a, b) => order(a).localeCompare(order(b)));
  for (const list of open) {
    const found = vehicles.get(list.vehicleId) ?? { vehicleId: list.vehicleId, plate: list.vehiclePlate, next: [], between: false };
    found.now ??= steps(list).find(({ trip }) => trip.status === "ACTIVE");
    found.next.push(...steps(list).filter(({ trip }) => trip.status === "PLANNED"));
    found.between ||= list.status === "ACTIVE" && !found.now;
    vehicles.set(list.vehicleId, found);
  }
  return [...vehicles.values()];
}

/** The trips that already ended, the newest first. */
export const doneTrips = (lists: Trip[]): TripStep[] =>
  lists
    .flatMap(steps)
    .filter(({ trip }) => trip.status === "ARRIVED" || (trip.status === "CANCELED" && trip.startedAt))
    .sort((a, b) => Date.parse(b.trip.startedAt ?? "") - Date.parse(a.trip.startedAt ?? ""));

/** The order of the list after a trip that waits goes one place up or down. Null at the ends. */
export function moved({ list, trip }: TripStep, by: -1 | 1): TripRouteInput[] | null {
  const waiting = list.routes.filter(({ status }) => status === "PLANNED").map(({ id }) => id);
  const from = waiting.indexOf(trip.id);
  const other = waiting[from + by];
  if (other === undefined) return null;
  waiting[from + by] = trip.id;
  waiting[from] = other;
  return waiting.map((tripRouteId) => ({ tripRouteId, reverse: false }));
}

export type TripTab = "now" | "next" | "done";

/** The trips that the map draws in each tab. A vehicle on the road shows its next ones only when it is selected. */
export function drawnTrips(tab: TripTab, vehicles: VehicleTrips[], done: TripStep[], selectedId?: string) {
  if (tab === "done") return done.map((step) => ({ id: step.trip.id, step, number: undefined }));
  return vehicles.flatMap(({ vehicleId: id, now, next }) => [
    ...(tab === "now" && now ? [{ id, step: now, number: undefined }] : []),
    ...(tab === "next" || id === selectedId ? next.map((step, index) => ({ id, step, number: index + 1 })) : []),
  ]);
}
