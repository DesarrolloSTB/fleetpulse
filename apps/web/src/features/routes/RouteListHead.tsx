import type { SavedRoute } from "../../model/trips";
import { useTexts } from "../shared/language";
import { RouteSearch } from "./RouteSearch";
import type { RouteOrder, RouteQuery } from "./routeSearch";
import { SEARCH_TEXTS } from "./searchTexts";

export interface RouteListHeadProps {
  routes: SavedRoute[];
  /** How many of them the search found. */
  found: number;
  query: RouteQuery;
  order: RouteOrder;
  onQuery: (query: RouteQuery) => void;
  onOrder: (order: RouteOrder) => void;
}

// View: the search, how many routes it found and their order. One route needs none of them (FTW-360).
export function RouteListHead({ routes, found, query, order, onQuery, onOrder }: RouteListHeadProps) {
  const t = useTexts(SEARCH_TEXTS);
  if (routes.length < 2) return null;
  return (
    <>
      <RouteSearch routes={routes} query={query} onChange={onQuery} />
      <div className="fp-route-order">
        <span role="status">{t.found(found)}</span>
        <select className="fp-livemap__filter" aria-label={t.order} value={order} onChange={(event) => onOrder(event.target.value as RouteOrder)}>
          {Object.entries(t.orders).map(([value, label]) => (
            <option key={value} value={value}>
              {label}
            </option>
          ))}
        </select>
      </div>
    </>
  );
}
