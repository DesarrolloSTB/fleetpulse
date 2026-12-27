import { Button } from "@fleetpulse/ui";
import type { CalculationType, SavedRoute } from "../../model/trips";
import { lineKm, toLine } from "../map/lines";
import { canUse } from "../routes/pathType";
import { draftOf, pathLabel, type RouteDraft } from "../routes/routeDraft";
import { RouteFields } from "../routes/RouteFields";
import { ROUTE_TEXTS } from "../routes/texts";
import { useTexts } from "../shared/language";
import { TRIP_DIALOG_TEXTS } from "./dialogTexts";

/** The route of a new trip: a saved one, in one direction, or one that is drawn now. */
export interface TripRouteChoice {
  id?: string;
  reverse: boolean;
  draft: RouteDraft;
  /** The new route stays in Saved routes. */
  listed: boolean;
  drawing: boolean;
}

export interface TripRouteFieldsProps {
  accessToken: string;
  routes: SavedRoute[];
  routeId?: string;
  /** The path that the vehicle needs. */
  pathType: CalculationType;
  /** The new route can stay in Saved routes. */
  canSave: boolean;
  drawing: boolean;
  value: TripRouteChoice;
  onChange: (value: TripRouteChoice) => void;
}

// View: which known path the trip does, or a new one (FTW-330).
export function TripRouteFields({ accessToken, routes, routeId, pathType, canSave, drawing, value, onChange }: TripRouteFieldsProps) {
  const t = useTexts(TRIP_DIALOG_TEXTS);
  const { paths, newRoute } = useTexts(ROUTE_TEXTS);
  if (drawing) {
    return (
      <fieldset className="fp-trip-route">
        <legend>{newRoute}</legend>
        <RouteFields accessToken={accessToken} draft={{ ...value.draft, type: pathType }} askType={false} onChange={(draft) => onChange({ ...value, draft })} />
        {canSave && (
          <label className="fp-panel__check">
            <input type="checkbox" checked={value.listed} onChange={(event) => onChange({ ...value, listed: event.target.checked })} />
            {t.saveRoute}
          </label>
        )}
        {routes.length > 0 && (
          <Button type="button" variant="secondary" onClick={() => onChange({ ...value, drawing: false })}>
            {t.useSaved}
          </Button>
        )}
      </fieldset>
    );
  }
  const route = routes.find(({ id }) => id === routeId);
  const ends = route && (value.reverse ? { origin: route.destination, destination: route.origin } : route);
  return (
    <fieldset className="fp-trip-route">
      <legend>{t.route}</legend>
      <label>
        {t.savedRoute}
        <select value={routeId} onChange={(event) => onChange({ ...value, id: event.target.value })}>
          {routeId && !route && <option value={routeId}>{t.thatRoute}</option>}
          {routes.map(({ id, name, calculationType }) => (
            <option key={id} value={id}>
              {name} · {paths[calculationType]}
            </option>
          ))}
        </select>
      </label>
      <label className="fp-panel__check">
        <input type="checkbox" checked={value.reverse} onChange={(event) => onChange({ ...value, reverse: event.target.checked })} />
        {t.opposite}
      </label>
      {route && ends && (
        <p>
          <b>{pathLabel(ends)}</b> · {lineKm(toLine(route.geometry)).toFixed(0)} km
        </p>
      )}
      {route && ends && !canUse(pathType, route) && (
        <>
          <p className="fp-path-warning">{t.notForTrucks}</p>
          <Button type="button" onClick={() => onChange({ ...value, drawing: true, draft: { ...draftOf({ ...route, ...ends }), name: "" } })}>
            {t.makeTruckPath}
          </Button>
        </>
      )}
      <Button type="button" variant="secondary" onClick={() => onChange({ ...value, drawing: true })}>
        {t.drawRoute}
      </Button>
    </fieldset>
  );
}
