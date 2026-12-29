import { Button } from "@fleetpulse/ui";
import { lineKm, type Line } from "../map/lines";
import { ROUTE_TEXTS } from "../routes/texts";
import type { DrawnWay } from "../routes/useRouteWays";
import { useTexts } from "../shared/language";
import { DoneTripCard } from "./DoneTripCard";
import { TRIP_TEXTS } from "./texts";
import { changeStart, type TripStart } from "./tripStart";
import { TripMenu } from "./TripMenu";
import type { TripStep } from "./vehicleTrips";
import { WayQuestion } from "./WayQuestion";

export interface DoneTripsProps {
  accessToken: string;
  trips: TripStep[];
  /** The planned line of each trip, and the roads that were not the known ones. */
  lines?: Map<string, Line>;
  ways: DrawnWay[];
  selectedId?: string;
  colorOf: (vehicleId: string) => string;
  onToggle: (tripId: string) => void;
  /** Without it the trips are only to read. */
  onPlan?: (start: TripStart) => void;
}

// View: the trips that ended. The admin can plan one again, and answer if a new road stays in its route (FTW-335).
export function DoneTrips({ accessToken, trips, lines, ways, selectedId, colorOf, onToggle, onPlan }: DoneTripsProps) {
  const t = useTexts(TRIP_TEXTS);
  const { way: wayName } = useTexts(ROUTE_TEXTS);
  const cards = trips.map((step) => {
    const { list: { vehicleId }, trip: { id, routeId, reversed, customerId } } = step;
    const way = ways.find(({ tripRouteId }) => tripRouteId === id);
    const again = (title: string, start: Partial<TripStart>) => onPlan?.({ title, vehicleId, routeId, reverse: reversed, ...start });
    return (
      <DoneTripCard key={id} step={step} color={colorOf(vehicleId)} open={id === selectedId} onToggle={() => onToggle(id)} way={way}>
        {way && !way.name && (
          <WayQuestion
            accessToken={accessToken}
            way={way}
            plannedKm={lineKm(lines?.get(id) ?? [])}
            name={wayName(ways.filter((other) => other.routeId === way.routeId && other.name).length + 2)}
          />
        )}
        {onPlan && (
          <div className="fp-actions">
            {/* A route that was deleted cannot be used again. */}
            <Button type="button" variant="secondary" disabled={!routeId} onClick={() => again(t.repeatTrip, { customerId })}>{t.repeat}</Button>
            <Button type="button" variant="secondary" disabled={!routeId} onClick={() => again(t.returnTrip, { reverse: !reversed })}>{t.returnTrip}</Button>
            {step.trip.status === "ARRIVED" && <TripMenu step={step} onChange={(change) => onPlan(changeStart(t.changeTrip, change))} />}
          </div>
        )}
      </DoneTripCard>
    );
  });
  return <ul className="fp-map-cards">{cards}</ul>;
}
