import { useState } from "react";
import { keepPreviousData, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { arriveTrip, cancelTripRoute, changeTripRoutes, fetchTripLines, fetchTrips, fetchTripsBetween, startTrip } from "../../services/tripService";
import { lastWeek } from "../map/lastWeek";
import { toLine } from "../map/lines";
import type { TripLine } from "../../model/trips";
import { doneTrips, moved, openTrips, type TripStep } from "./vehicleTrips";

/** What the admin can do with one trip of the list. */
export type TripAction = "start" | "arrive" | "cancel" | "up" | "down";
/** The arrival has its own slide. */
export type CardAction = Exclude<TripAction, "arrive">;

const MAX_LINES = 100;
/** Points of a line to see all the country, and to see one street. */
const FEW = 500;
const MANY = 5000;

/** What each vehicle does now and next. */
export function useOpenTrips(accessToken: string, { enabled = true, every = 15_000 } = {}) {
  return useQuery({
    queryKey: ["trips", "all"],
    queryFn: () => fetchTrips(accessToken),
    select: openTrips,
    enabled,
    refetchInterval: every,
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

/** Outside the hook: a new function would make the lines again in each render. */
const byTrip = (lines: TripLine[]) => new Map(lines.map(({ tripRouteId, geometry }) => [tripRouteId, toLine(geometry)]));

/** A line only changes when the admin corrects the path of its trip, and then it is of another route (FTW-361). */
const lineKey = ({ trip }: TripStep) => [trip.id, trip.routeId, trip.reversed];

/** The planned line of each trip. */
export function useTripLines(accessToken: string, trips: TripStep[]) {
  const drawn = trips.slice(0, MAX_LINES);
  const ids = drawn.map(({ trip }) => trip.id);
  return useQuery({
    queryKey: ["trip-lines", drawn.map(lineKey)],
    queryFn: () => fetchTripLines(accessToken, ids, FEW),
    select: byTrip,
    enabled: ids.length > 0,
    staleTime: Infinity,
    placeholderData: keepPreviousData,
  }).data;
}

/** The line of one trip, with enough points to follow the street. */
export function useDetailedLine(accessToken: string, step?: TripStep) {
  return useQuery({
    queryKey: ["trip-lines", "detail", step && lineKey(step)],
    queryFn: () => fetchTripLines(accessToken, [step!.trip.id], MANY),
    select: byTrip,
    enabled: !!step,
    staleTime: Infinity,
  }).data?.get(step!.trip.id);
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
