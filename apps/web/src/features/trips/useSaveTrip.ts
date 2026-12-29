import { useMutation, useQueryClient } from "@tanstack/react-query";
import type { SavedRouteInput } from "../../model/trips";
import { createRoute } from "../../services/routeService";
import { correctTripRoute, planTrip } from "../../services/tripService";
import { pathLabel } from "../routes/routeDraft";
import type { TripStep } from "./vehicleTrips";

export interface TripToSave {
  vehicleId: string;
  customerId: string | null;
  /** A new path, or a saved one. Without both, the trip keeps the path that it has. */
  drawn?: SavedRouteInput & { listed: boolean };
  routeId?: string;
  reverse: boolean;
}

/** Saves a new trip, or the right path and customer of one (FTW-361). It answers with the path of the new one. */
export function useSaveTrip(accessToken: string, change: TripStep | undefined, onSaved: (added: string) => void) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async ({ vehicleId, customerId, drawn, routeId, reverse }: TripToSave) => {
      const id = drawn ? (await createRoute(accessToken, drawn)).id : routeId;
      if (change) return correctTripRoute(accessToken, change.list.id, change.trip.id, { routeId: id, reverse, customerId });
      return planTrip(accessToken, { vehicleId, routes: [{ routeId: id!, reverse, customerId }] });
    },
    onSuccess: async (list) => {
      await Promise.all(["trips", "routes", "route-ways"].map((key) => queryClient.invalidateQueries({ queryKey: [key] })));
      onSaved(pathLabel(list.routes.at(-1)!));
    },
  });
}
