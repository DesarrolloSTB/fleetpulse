import { useMemo, type ReactNode } from "react";
import type { RouteWay, SavedRoute } from "../../model/trips";
import { lineKm, toLine } from "../map/lines";
import { useLanguage, useTexts } from "../shared/language";
import { timeAgo } from "../shared/format";
import { OpenCard } from "../shared/OpenCard";
import { ownName } from "./routeDraft";
import { RoutePath } from "./RoutePath";
import { SEARCH_TEXTS } from "./searchTexts";
import { ROUTE_TEXTS } from "./texts";
import { WayList } from "./WayList";

export interface RouteCardProps {
  route: SavedRoute;
  open: boolean;
  onToggle: () => void;
  /** It was found for its other direction (FTW-360). */
  back?: boolean;
  /** Its other ways, with a name (FTW-335). */
  ways?: RouteWay[];
  onDeleteWay?: (way: RouteWay) => void;
  /** What the person can do with it, only in the open card. */
  children: ReactNode;
}

// View: one saved route in the list. A click shows it on the map (FTW-331).
export function RouteCard({ route, open, onToggle, back = false, ways = [], onDeleteWay, children }: RouteCardProps) {
  const [language] = useLanguage();
  const t = useTexts(ROUTE_TEXTS);
  const { trips, notUsed, wayBack } = useTexts(SEARCH_TEXTS);
  const km = useMemo(() => lineKm(toLine(route.geometry)), [route.geometry]);
  const name = ownName(route);
  return (
    <OpenCard
      open={open}
      onToggle={onToggle}
      title={<RoutePath route={route} />}
      summary={
        <>
          {name && <span>{name}</span>}
          <small className="fp-route-facts">
            <span>
              {km.toFixed(0)} km · {t.paths[route.calculationType]}{ways.length > 0 && ` · ${t.waysCount(ways.length + 1)}`}
            </span>
            <span>
              {route.trips ? trips(route.trips) : notUsed}{route.lastUsedAt && ` · ${timeAgo(route.lastUsedAt, language)}`}
            </span>
          </small>
          {back && <small className="fp-route-back">{wayBack}</small>}
        </>
      }
    >
      {ways.length > 0 && onDeleteWay && <WayList ways={ways} onDelete={onDeleteWay} />}
      {children}
    </OpenCard>
  );
}
