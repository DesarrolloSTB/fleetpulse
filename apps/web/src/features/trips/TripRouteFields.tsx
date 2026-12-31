import { Button, GlassPicker } from "@fleetpulse/ui";
import type { CalculationType, SavedRoute } from "../../model/trips";
import { canUse } from "../routes/pathType";
import { draftOf } from "../routes/routeDraft";
import { RouteFields } from "../routes/RouteFields";
import { RouteNameField } from "../routes/RouteNameField";
import type { RoutePlan } from "../routes/useRoutePlan";
import { useTexts } from "../shared/language";
import { TRIP_DIALOG_TEXTS } from "./dialogTexts";
import { endsOf } from "./savedOnMap";
import { SavedRouteChoice } from "./SavedRouteChoice";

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

// View: a new route on the map, or which known path the trip does (FTW-330, FTW-342).
export function TripRouteFields({ accessToken, routes, routeId, pathType, drawLabel, canSave, listed, plan, value, onChange }: TripRouteFieldsProps) {
  const t = useTexts(TRIP_DIALOG_TEXTS);
  const route = routes.find(({ id }) => id === routeId);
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
          <SavedRouteChoice routes={routes} routeId={routeId} reverse={value.reverse} pathType={pathType} onChange={(id, reverse) => onChange({ ...value, id, reverse })} />
          {route && !canUse(pathType, route) && (
            <>
              <p className="fp-path-warning">{t.notForTrucks}</p>
              <Button
                type="button"
                onClick={() => {
                  plan.change({ ...draftOf({ ...route, ...endsOf(route, value.reverse) }), name: null });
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
