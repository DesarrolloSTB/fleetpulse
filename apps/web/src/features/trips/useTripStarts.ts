import { useState } from "react";
import type { KnownStart, RoutePlace } from "../routes/routeDraft";
import { timeAgo } from "../shared/format";
import { useLanguage } from "../shared/language";
import { reportsNow, type VehicleRow } from "../vehicles/vehicleRow";
import { TRIP_DIALOG_TEXTS } from "./dialogTexts";
import { useDoneTrips, useOpenTrips } from "./useTrips";

/** The map goes there, as to a place of the search. */
const startAt = (why: string, { name, lat, lon }: RoutePlace): KnownStart => ({ why, place: { name, lat, lon, found: true } });

// ViewModel: the places where a new trip of this vehicle can start, the best one first (FTW-357).
export function useTripStarts(accessToken: string, vehicleId: string | undefined, rows: VehicleRow[]) {
  const [language] = useLanguage();
  const t = TRIP_DIALOG_TEXTS[language];
  // Where it was when the window opened: each new position would calculate the route again.
  const row = rows.find(({ id }) => id === vehicleId);
  const [seen, setSeen] = useState(row);
  if (row && row.id !== seen?.id) setSeen(row);

  const open = useOpenTrips(accessToken);
  const mine = open.data?.find((vehicle) => vehicle.vehicleId === vehicleId);
  const last = mine?.next.at(-1) ?? mine?.now;
  const done = useDoneTrips(accessToken, open.isSuccess && !last).data?.find(
    ({ list, trip }) => list.vehicleId === vehicleId && trip.status === "ARRIVED",
  );

  const [lat, lon] = seen?.position ?? [];
  const now =
    seen && lat !== undefined && lon !== undefined
      ? startAt(reportsNow(seen) || !seen.recordedAt ? t.startNow : t.startSeen(timeAgo(seen.recordedAt, language)), { lat, lon })
      : undefined;
  let end: KnownStart | undefined;
  if (last) end = startAt(t.startNext, last.trip.destination);
  else if (done) end = startAt(t.startDone, done.trip.destination);
  const starts = (last ? [end, now] : [now, end]).filter((start) => start !== undefined);
  // Without the list of trips, the place of the vehicle could be the wrong one.
  return { last, near: seen?.position, starts: open.isPending ? [] : starts };
}
