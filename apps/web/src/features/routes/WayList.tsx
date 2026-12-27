import { Button } from "@fleetpulse/ui";
import type { RouteWay } from "../../model/trips";
import { useTexts } from "../shared/language";
import { SHARED_TEXTS } from "../shared/texts";
import { ROUTE_TEXTS } from "./texts";

/** The other ways of a saved route. Way 1 is the route itself, and the same number is on the map (FTW-335). */
export function WayList({ ways, onDelete }: { ways: RouteWay[]; onDelete: (way: RouteWay) => void }) {
  const t = useTexts(ROUTE_TEXTS);
  const { remove } = useTexts(SHARED_TEXTS);
  return (
    <ol className="fp-next-trips fp-ways" aria-label={t.otherWays}>
      {ways.map((way) => (
        <li key={way.id}>
          <div className="fp-next-trips__path">
            <b>{way.name}</b>
            <small>{way.distanceKm.toFixed(0)} km</small>
          </div>
          <div className="fp-actions">
            <Button type="button" variant="secondary" aria-label={`${remove} ${way.name}`} onClick={() => onDelete(way)}>
              {remove}
            </Button>
          </div>
        </li>
      ))}
    </ol>
  );
}
