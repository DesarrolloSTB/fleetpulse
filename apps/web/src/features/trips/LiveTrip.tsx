import { useMemo } from "react";
import { WayMark } from "@fleetpulse/ui";
import { RoutePath } from "../routes/RoutePath";
import type { Line } from "../map/lines";
import { placeLabel } from "../shared/format";
import { useTexts } from "../shared/language";
import { TRIP_TEXTS } from "./texts";
import { TripProgress } from "./TripProgress";
import { useOpenTrips, useTripLines } from "./useTrips";
import type { TripStep, VehicleTrips } from "./vehicleTrips";
import "./liveTrip.css";

/** The trip that a vehicle does now, with its planned line. */
export interface LiveTrip {
  now: TripStep;
  next?: TripStep;
  line?: Line;
}

const NONE: VehicleTrips[] = [];
/** The live map only needs to know when a trip starts or ends. */
const EVERY_MINUTE = 60_000;

/** The trips of now, by vehicle (FTW-333). */
export function useLiveTrips(accessToken: string, enabled: boolean): Map<string, LiveTrip> {
  const vehicles = useOpenTrips(accessToken, { enabled, every: EVERY_MINUTE }).data ?? NONE;
  const lines = useTripLines(accessToken, vehicles.flatMap(({ now }) => now ?? []));
  return useMemo(
    () => new Map(vehicles.flatMap(({ vehicleId, now, next }) => (now ? [[vehicleId, { now, next: next[0], line: lines?.get(now.trip.id) }]] : []))),
    [vehicles, lines],
  );
}

type Place = [number, number] | null;

/** View: where a vehicle goes, in one line of the list. */
export function LiveTripLine({ trip: { now, line }, position }: { trip: LiveTrip; position: Place }) {
  return (
    <span className="fp-live-trip-line">
      <span>
        <WayMark /> {placeLabel(now.trip.destination)}
      </span>
      {line && <TripProgress line={line} position={position} expectedArrival={now.trip.expectedArrival} short />}
    </span>
  );
}

/** View: the trip of now in the panel of the vehicle. */
export function LiveTripCard({ trip: { now, next, line }, position }: { trip: LiveTrip; position: Place }) {
  const t = useTexts(TRIP_TEXTS);
  return (
    <section className="fp-live-trip" aria-label={t.trip}>
      <b><RoutePath route={now.trip} /></b>
      <span>{now.trip.customerName ?? t.withoutCustomer}</span>
      {line && <TripProgress line={line} position={position} expectedArrival={now.trip.expectedArrival} />}
      {next && <small>{t.next}: <RoutePath route={next.trip} /></small>}
    </section>
  );
}
