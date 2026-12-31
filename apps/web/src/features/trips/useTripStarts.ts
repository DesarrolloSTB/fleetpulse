import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { fetchStartPosition } from "../../services/historyService";
import type { KnownStart, RoutePlace } from "../routes/routeDraft";
import { timeAgo } from "../shared/format";
import { useLanguage } from "../shared/language";
import { reportsNow, type VehicleRow } from "../vehicles/vehicleRow";
import { TRIP_DIALOG_TEXTS } from "./dialogTexts";
import { useDoneTrips, useOpenTrips } from "./useTrips";
import type { TripStep } from "./vehicleTrips";

/** The map goes there, as to a place of the search. */
const startAt = (why: string, { name, lat, lon }: RoutePlace): KnownStart => ({ why, place: { name, lat, lon, found: true } });

// ViewModel: the places where a new trip of this vehicle can start, the best one first (FTW-357). A trip that already
// started has the place where the vehicle was then (FTW-361).
export function useTripStarts(accessToken: string, vehicleId: string | undefined, rows: VehicleRow[], change?: TripStep) {
  const [language] = useLanguage();
  const t = TRIP_DIALOG_TEXTS[language];
  // Where it was when the window opened: each new position would calculate the route again.
  const row = rows.find(({ id }) => id === vehicleId);
  const [seen, setSeen] = useState(row);
  if (row && row.id !== seen?.id) setSeen(row);

  const open = useOpenTrips(accessToken);
  const mine = open.data?.find((vehicle) => vehicle.vehicleId === vehicleId);
  const last = mine?.next.at(-1) ?? mine?.now;
  const done = useDoneTrips(accessToken, open.isSuccess && !last && !change).data?.find(
    ({ list, trip }) => list.vehicleId === vehicleId && trip.status === "ARRIVED",
  );

  const startedAt = change?.trip.startedAt;
  const began = useQuery({
    queryKey: ["trip-began", change?.trip.id],
    queryFn: () => fetchStartPosition(accessToken, change!.list.vehicleId, startedAt!),
    enabled: !!startedAt,
    staleTime: Infinity,
  }).data;

  const [lat, lon] = seen?.position ?? [];
  const now =
    seen && lat !== undefined && lon !== undefined
      ? startAt(reportsNow(seen) || !seen.recordedAt ? t.startNow : t.startSeen(timeAgo(seen.recordedAt, language)), { lat, lon })
      : undefined;
  if (change) return { near: seen?.position, starts: [began && startAt(t.startBegan, began), now].filter((start) => !!start) };

  let end: KnownStart | undefined;
  if (last) end = startAt(t.startNext, last.trip.destination);
  else if (done) end = startAt(t.startDone, done.trip.destination);
  const starts = (last ? [end, now] : [now, end]).filter((start) => start !== undefined);
  // Without the list of trips, the place of the vehicle could be the wrong one.
  return { last, near: seen?.position, starts: open.isPending ? [] : starts };
}
