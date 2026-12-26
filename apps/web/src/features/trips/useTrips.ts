import { useState } from "react";
import { keepPreviousData, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { arriveTrip, cancelTripRoute, changeTripRoutes, fetchTripLines, fetchTrips, fetchTripsBetween, startTrip } from "../../services/tripService";
import { lastWeek } from "../map/lastWeek";
import { toLine } from "../map/lines";
import { doneTrips, moved, openTrips, type TripStep } from "./vehicleTrips";

/** What the admin can do with one trip of the list. */
export type TripAction = "start" | "arrive" | "cancel" | "up" | "down";

const MAX_LINES = 100;

/** What each vehicle does now and next. It is asked again every 15 seconds. */
export function useOpenTrips(accessToken: string) {
  return useQuery({
    queryKey: ["trips", "all"],
    queryFn: () => fetchTrips(accessToken),
    select: openTrips,
    refetchInterval: 15_000,
  });
}

/** The trips of the last seven days that ended. */
export function useDoneTrips(accessToken: string, enabled: boolean) {
  const [week] = useState(() => lastWeek(Date.now()));
  const [from, to] = [week[0]!, week.at(-1)!];
  return useQuery({
    queryKey: ["trips", "done", from, to],
    queryFn: () => fetchTripsBetween(accessToken, from, to),
    select: doneTrips,
    enabled,
  });
}

/** The planned line of each trip. It never changes, so only a new trip asks again. */
export function useTripLines(accessToken: string, trips: TripStep[]) {
  const ids = trips.slice(0, MAX_LINES).map(({ trip }) => trip.id);
  return useQuery({
    queryKey: ["trip-lines", ids],
    queryFn: () => fetchTripLines(accessToken, ids),
    select: (lines) => new Map(lines.map(({ tripRouteId, geometry }) => [tripRouteId, toLine(geometry)])),
    enabled: ids.length > 0,
    staleTime: Infinity,
    placeholderData: keepPreviousData,
  }).data;
}

/** The trip is always the one that the person saw: the vehicle can already be on the next one (FTW-254). */
export function useTripAction(accessToken: string, onDone: () => void) {
  const queryClient = useQueryClient();
  const refresh = () => queryClient.invalidateQueries({ queryKey: ["trips"] });
  return useMutation({
    mutationFn: ({ step, action }: { step: TripStep; action: TripAction }) => {
      const { list, trip } = step;
      if (action === "start") return startTrip(accessToken, list.id);
      if (action === "arrive") return arriveTrip(accessToken, list.id, trip.id);
      if (action === "cancel") return cancelTripRoute(accessToken, list.id, trip.id);
      return changeTripRoutes(accessToken, list.id, moved(step, action === "up" ? -1 : 1) ?? []);
    },
    onSuccess: async () => {
      await refresh();
      onDone();
    },
    onError: () => void refresh(),
  });
}
