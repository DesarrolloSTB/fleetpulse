import { useState } from "react";
import { Button } from "@fleetpulse/ui";
import type { CalculationType, SavedRoute } from "../../model/trips";
import { lineKm, toLine } from "../map/lines";
import { canUse } from "../routes/pathType";
import { ownName } from "../routes/routeDraft";
import { RoutePath } from "../routes/RoutePath";
import { ANY_CITY, findRoutes, validQuery, type RouteQuery } from "../routes/routeSearch";
import { RouteSearch } from "../routes/RouteSearch";
import { SEARCH_TEXTS } from "../routes/searchTexts";
import { ROUTE_TEXTS } from "../routes/texts";
import { useTexts } from "../shared/language";
import { TRIP_DIALOG_TEXTS } from "./dialogTexts";
import { endsOf } from "./savedOnMap";

/** More routes than these need a button, so the customer is near. */
const FEW = 4;

export interface SavedRouteChoiceProps {
  routes: SavedRoute[];
  routeId?: string;
  reverse: boolean;
  /** The path that the vehicle needs. */
  pathType: CalculationType;
  onChange: (id: string, reverse: boolean) => void;
}

// View: which saved route the trip does. The search is the same of Saved routes, and it chooses the best route that it finds (FTW-360).
export function SavedRouteChoice({ routes, routeId, reverse, pathType, onChange }: SavedRouteChoiceProps) {
  const t = useTexts(TRIP_DIALOG_TEXTS);
  const { paths } = useTexts(ROUTE_TEXTS);
  const { seeAll } = useTexts(SEARCH_TEXTS);
  const [asked, setAsked] = useState(ANY_CITY);
  const [all, setAll] = useState(false);
  const query = validQuery(routes, asked);
  const found = findRoutes(routes, query);
  const shown = all ? found : found.filter(({ route }, index) => index < FEW || route.id === routeId);

  function search(next: RouteQuery) {
    const results = findRoutes(routes, validQuery(routes, next));
    const best = results.find(({ route }) => route.id === routeId) ?? results.find(({ route }) => canUse(pathType, route)) ?? results[0]!;
    setAsked(next);
    onChange(best.route.id, best.back);
  }

  return (
    <>
      {routes.length > 1 && <RouteSearch routes={routes} query={query} onChange={search} />}
      <div className="fp-route-options" role="radiogroup" aria-label={t.savedRoute}>
        {routeId && !routes.some(({ id }) => id === routeId) && (
          <label className="fp-route-option">
            <input type="radio" name="saved-route" checked readOnly />
            <b>{t.thatRoute}</b>
          </label>
        )}
        {shown.map(({ route, back }) => {
          const chosen = route.id === routeId;
          const name = ownName(route);
          return (
            <label key={route.id} className="fp-route-option">
              <input type="radio" name="saved-route" checked={chosen} onChange={() => onChange(route.id, back)} />
              <b><RoutePath route={endsOf(route, chosen ? reverse : back)} /></b>
              {name && <span>{name}</span>}
              <small>
                {lineKm(toLine(route.geometry)).toFixed(0)} km · {paths[route.calculationType]}
              </small>
            </label>
          );
        })}
      </div>
      {shown.length < found.length && (
        <Button type="button" variant="secondary" onClick={() => setAll(true)}>
          {seeAll(found.length)}
        </Button>
      )}
      {/* With a city, the search already says the direction. */}
      {routeId && !query.from && !query.to && (
        <label className="fp-panel__check">
          <input type="checkbox" checked={reverse} onChange={(event) => onChange(routeId, event.target.checked)} />
          {t.opposite}
        </label>
      )}
    </>
  );
}
