import { Button } from "@fleetpulse/ui";
import type { RouteWay } from "../../model/trips";

/** The other ways of a saved route. Way 1 is the route itself, and the same number is on the map (FTW-335). */
export function WayList({ ways, onDelete }: { ways: RouteWay[]; onDelete: (way: RouteWay) => void }) {
  return (
    <ol className="fp-next-trips fp-ways" aria-label="Other ways">
      {ways.map((way) => (
        <li key={way.id}>
          <div className="fp-next-trips__path">
            <b>{way.name}</b>
            <small>{way.distanceKm.toFixed(0)} km</small>
          </div>
          <div className="fp-actions">
            <Button type="button" variant="secondary" aria-label={`Delete ${way.name}`} onClick={() => onDelete(way)}>
              Delete
            </Button>
          </div>
        </li>
      ))}
    </ol>
  );
}
