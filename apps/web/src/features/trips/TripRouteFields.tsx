import { Button, GlassPicker } from "@fleetpulse/ui";
import type { CalculationType, SavedRoute } from "../../model/trips";
import { lineKm, toLine } from "../map/lines";
import { canUse } from "../routes/pathType";
import { draftOf, pathLabel } from "../routes/routeDraft";
import { RouteFields } from "../routes/RouteFields";
import { RouteNameField } from "../routes/RouteNameField";
import { ROUTE_TEXTS } from "../routes/texts";
import type { RoutePlan } from "../routes/useRoutePlan";
import { useTexts, type Language } from "../shared/language";
import { TRIP_DIALOG_TEXTS } from "./dialogTexts";

/** The route of a new trip: a new one on the map, or a saved one in one direction. */
export interface TripRouteChoice {
  id?: string;
  reverse: boolean;
  /** The new route stays in Saved routes. Not set until the person chooses. */
  listed?: boolean;
  drawing: boolean;
}

export interface TripRouteFieldsProps {
  accessToken: string;
  routes: SavedRoute[];
  routeId?: string;
  /** The path that the vehicle needs. */
  pathType: CalculationType;
  /** What the route on the map is: a new one, or the one of the trip. */
  drawLabel: string;
  /** The new route can stay in Saved routes. */
  canSave: boolean;
  /** What happens with the new route now. */
  listed: boolean;
  plan: RoutePlan;
  value: TripRouteChoice;
  onChange: (value: TripRouteChoice) => void;
}

/** The two ends in the order that the vehicle drives them. */
const endsOf = (route: SavedRoute, reverse: boolean) =>
  reverse ? { origin: route.destination, destination: route.origin } : { origin: route.origin, destination: route.destination };

/** A saved route on the map of the form. */
export function savedOnMap(route: SavedRoute, reverse: boolean, language: Language) {
  const line = toLine(route.geometry);
  return { ...endsOf(route, reverse), line, hint: `${lineKm(line).toFixed(0)} km · ${ROUTE_TEXTS[language].paths[route.calculationType]}` };
}

// View: a new route on the map, or which known path the trip does (FTW-330, FTW-342).
export function TripRouteFields({ accessToken, routes, routeId, pathType, drawLabel, canSave, listed, plan, value, onChange }: TripRouteFieldsProps) {
  const t = useTexts(TRIP_DIALOG_TEXTS);
  const { paths } = useTexts(ROUTE_TEXTS);
  const route = routes.find(({ id }) => id === routeId);
  const ends = route && endsOf(route, value.reverse);
  return (
    <>
      {(routes.length > 0 || !value.drawing) && (
        <GlassPicker
          label={t.route}
          options={[
            { value: "new", label: drawLabel },
            { value: "saved", label: t.savedRoute },
          ]}
          value={value.drawing ? "new" : "saved"}
          onChange={(way) => onChange({ ...value, drawing: way === "new" })}
        />
      )}
      {value.drawing ? (
        <>
          <RouteFields accessToken={accessToken} plan={plan} askType={false} />
          {canSave && (
            <label className="fp-panel__check">
              <input type="checkbox" checked={listed} onChange={(event) => onChange({ ...value, listed: event.target.checked })} />
              {t.saveRoute}
            </label>
          )}
          {canSave && listed && <RouteNameField plan={plan} />}
        </>
      ) : (
        <>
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
          {ends && <p>{pathLabel(ends)}</p>}
          {route && ends && !canUse(pathType, route) && (
            <>
              <p className="fp-path-warning">{t.notForTrucks}</p>
              <Button
                type="button"
                onClick={() => {
                  plan.change({ ...draftOf({ ...route, ...ends }), name: null });
                  onChange({ ...value, drawing: true, listed: true });
                }}
              >
                {t.makeTruckPath}
              </Button>
            </>
          )}
        </>
      )}
    </>
  );
}
