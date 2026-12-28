import { useMemo, type ReactNode } from "react";
import type { RouteWay, SavedRoute } from "../../model/trips";
import { lineKm, toLine } from "../map/lines";
import { useTexts } from "../shared/language";
import { OpenCard } from "../shared/OpenCard";
import { pathLabel } from "./routeDraft";
import { ROUTE_TEXTS } from "./texts";
import { WayList } from "./WayList";

export interface RouteCardProps {
  route: SavedRoute;
  open: boolean;
  onToggle: () => void;
  /** Its other ways, with a name (FTW-335). */
  ways: RouteWay[];
  onDeleteWay: (way: RouteWay) => void;
  /** Its buttons, only in the open card. */
  children: ReactNode;
}

// View: one saved route in the list. A click shows it on the map (FTW-331).
export function RouteCard({ route, open, onToggle, ways, onDeleteWay, children }: RouteCardProps) {
  const t = useTexts(ROUTE_TEXTS);
  const km = useMemo(() => lineKm(toLine(route.geometry)), [route.geometry]);
  const path = pathLabel(route);
  return (
    <OpenCard
      open={open}
      onToggle={onToggle}
      title={path}
      summary={
        <>
          {route.name !== path && <span>{route.name}</span>}
          <small>
            {km.toFixed(0)} km · {t.paths[route.calculationType]}{ways.length > 0 && ` · ${t.waysCount(ways.length + 1)}`}
          </small>
        </>
      }
    >
      {ways.length > 0 && <WayList ways={ways} onDelete={onDeleteWay} />}
      <div className="fp-actions">{children}</div>
    </OpenCard>
  );
}
