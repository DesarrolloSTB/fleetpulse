import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import type { CalculationType } from "../../model/trips";
import { fetchAddress } from "../../services/addressService";
import { ApiError } from "../../services/apiClient";
import { retryLimited } from "../../services/queryClient";
import { calculateRoute } from "../../services/routeService";
import { duration } from "../map/lastWeek";
import { toLine } from "../map/lines";
import type { Language } from "../shared/language";
import { PLAN_TEXTS } from "./planTexts";
import { named, nextEnd, toRouteInput, type End, type Point, type RouteDraft, type RoutePlace } from "./routeDraft";
import { ROUTE_TEXTS } from "./texts";

const point = ({ lat, lon }: Point): Point => ({ lat, lon });

/** The name of an end that has none: the street and the city where it is. */
function useNamed(accessToken: string, place: RoutePlace | null) {
  const address = useQuery({
    queryKey: ["address", place?.lat, place?.lon],
    queryFn: () => fetchAddress(accessToken, place!.lat, place!.lon),
    enabled: place !== null && !place.name,
    staleTime: Infinity,
    retry: retryLimited,
  });
  return { place: named(place, address.data), near: address.data?.nearPlace, looking: address.isFetching };
}

// ViewModel: the two ends of a new route, their names and the path between them (FTW-342).
export function useRoutePlan(accessToken: string, initial: RouteDraft, needed?: CalculationType) {
  const [draft, setDraft] = useState(initial);
  const [chosen, choose] = useState<End | null>(null);
  const type = needed ?? draft.type;
  const { origin, destination } = draft;
  const ends = { origin: useNamed(accessToken, origin), destination: useNamed(accessToken, destination) };
  const path = useQuery({
    queryKey: ["route-path", origin && point(origin), destination && point(destination), type],
    queryFn: () => calculateRoute(accessToken, { origin: point(origin!), destination: point(destination!), calculationType: type }),
    enabled: origin !== null && destination !== null,
    staleTime: Infinity,
    retry: false,
  });
  const complete: RouteDraft = { ...draft, type, origin: ends.origin.place, destination: ends.destination.place };
  return {
    draft: complete,
    changed: draft !== initial,
    ends,
    path,
    next: nextEnd(draft, chosen),
    input: toRouteInput(complete),
    choose,
    change: (part: Partial<RouteDraft>) => setDraft((current) => ({ ...current, ...part })),
    /** The end is set, so the next tap goes to the other one. */
    place(end: End, value: RoutePlace | null) {
      setDraft((current) => ({ ...current, [end]: value }));
      choose(null);
    },
  };
}

export type RoutePlan = ReturnType<typeof useRoutePlan>;

/** What to do now and, with the two ends, how long the path is. */
function hintOf({ next, draft, path }: RoutePlan, language: Language): string {
  const t = PLAN_TEXTS[language];
  const again = draft.origin && draft.destination;
  if (next === "origin") return again ? t.tapNewStart : t.tapStart;
  if (next === "destination") return again ? t.tapNewDestination : t.tapDestination;
  if (path.isError)
    return path.error instanceof ApiError && path.error.status === 422 ? t.noRoute : t.notCalculated;
  if (!path.data) return t.calculating;
  return `${path.data.distanceKm.toFixed(0)} km · ${duration(path.data.durationMin)} · ${ROUTE_TEXTS[language].paths[path.data.calculationType]}`;
}

/** Changes when a place comes from the search: the person wants to see it. */
export const foundIn = ({ draft }: RoutePlan) =>
  [draft.origin, draft.destination].map((place) => (place?.found ? `${place.lat} ${place.lon}` : "")).join();

/** What the map needs of the plan: its ends, its path, and what a tap does. */
export function planOnMap(plan: RoutePlan, language: Language) {
  const { draft, path, next, place } = plan;
  return {
    origin: draft.origin,
    destination: draft.destination,
    line: toLine(path.data?.geometry),
    hint: hintOf(plan, language),
    onPick: (tapped: Point) => next && place(next, tapped),
    onMove: place,
  };
}
