import type { TripStep } from "./vehicleTrips";

/** What the window of a trip already knows when it opens. */
export interface TripStart {
  title: string;
  vehicleId?: string;
  routeId?: string | null;
  reverse?: boolean;
  customerId?: string | null;
  /** The trip that the admin corrects. Without it the trip is new (FTW-361). */
  change?: TripStep;
}

export const changeStart = (title: string, change: TripStep): TripStart => ({
  title,
  vehicleId: change.list.vehicleId,
  customerId: change.trip.customerId,
  change,
});
