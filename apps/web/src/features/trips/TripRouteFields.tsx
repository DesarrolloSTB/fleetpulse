import { Button } from "@fleetpulse/ui";
import type { CalculationType, SavedRoute } from "../../model/trips";
import { lineKm, toLine } from "../map/lines";
import { canUse, PATH_LABELS } from "../routes/pathType";
import { draftOf, pathLabel, type RouteDraft } from "../routes/routeDraft";
import { RouteFields } from "../routes/RouteFields";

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
  if (drawing) {
    return (
      <fieldset className="fp-trip-route">
        <legend>New route</legend>
        <RouteFields accessToken={accessToken} draft={{ ...value.draft, type: pathType }} askType={false} onChange={(draft) => onChange({ ...value, draft })} />
        {canSave && (
          <label className="fp-panel__check">
            <input type="checkbox" checked={value.listed} onChange={(event) => onChange({ ...value, listed: event.target.checked })} />
            Save it to use it again
          </label>
        )}
        {routes.length > 0 && (
          <Button type="button" variant="secondary" onClick={() => onChange({ ...value, drawing: false })}>
            Use a saved route
          </Button>
        )}
      </fieldset>
    );
  }
  const route = routes.find(({ id }) => id === routeId);
  const ends = route && (value.reverse ? { origin: route.destination, destination: route.origin } : route);
  return (
    <fieldset className="fp-trip-route">
      <legend>Route</legend>
      <label>
        Saved route
        <select value={routeId} onChange={(event) => onChange({ ...value, id: event.target.value })}>
          {routeId && !route && <option value={routeId}>The route of that trip</option>}
          {routes.map(({ id, name, calculationType }) => (
            <option key={id} value={id}>
              {name} · {PATH_LABELS[calculationType]}
            </option>
          ))}
        </select>
      </label>
      <label className="fp-panel__check">
        <input type="checkbox" checked={value.reverse} onChange={(event) => onChange({ ...value, reverse: event.target.checked })} />
        Opposite direction
      </label>
      {route && ends && (
        <p>
          <b>{pathLabel(ends)}</b> · {lineKm(toLine(route.geometry)).toFixed(0)} km
        </p>
      )}
      {route && ends && !canUse(pathType, route) && (
        <>
          <p className="fp-path-warning">This path is not for trucks: a truck cannot use some of its roads.</p>
          <Button type="button" onClick={() => onChange({ ...value, drawing: true, draft: { ...draftOf({ ...route, ...ends }), name: "" } })}>
            Make the truck path
          </Button>
        </>
      )}
      <Button type="button" variant="secondary" onClick={() => onChange({ ...value, drawing: true })}>
        Draw a new route
      </Button>
    </fieldset>
  );
}
