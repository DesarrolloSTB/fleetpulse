import { useState } from "react";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Button } from "@fleetpulse/ui";
import type { SavedRoute, SavedRouteInput } from "../../model/trips";
import { createRoute, updateRoute } from "../../services/routeService";
import { Dialog } from "../shared/Dialog";
import { useLanguage } from "../shared/language";
import { SHARED_TEXTS } from "../shared/texts";
import { useVehicleList } from "../vehicles/useVehicleList";
import { draftOf, EMPTY_DRAFT } from "./routeDraft";
import { RouteFields } from "./RouteFields";
import { RouteNameField } from "./RouteNameField";
import { RoutePlanMap } from "./RoutePlanMap";
import { ROUTE_TEXTS } from "./texts";
import { foundIn, planOnMap, useRoutePlan } from "./useRoutePlan";

export interface RouteFormProps {
  accessToken: string;
  /** The route to change. Without it, the form makes a new one. */
  route?: SavedRoute;
  onClose: () => void;
}

// View: window to make or change a saved route (FTW-331).
export function RouteForm({ accessToken, route, onClose }: RouteFormProps) {
  const [language] = useLanguage();
  const t = ROUTE_TEXTS[language];
  const queryClient = useQueryClient();
  const [initial] = useState(() => (route ? draftOf(route) : EMPTY_DRAFT));
  const plan = useRoutePlan(accessToken, initial);
  const near = useVehicleList(accessToken).rows.find(({ position }) => position)?.position;
  const save = useMutation({
    mutationFn: (values: SavedRouteInput) =>
      route ? updateRoute(accessToken, route.id, values) : createRoute(accessToken, { ...values, listed: true }),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ["routes"] });
      onClose();
    },
  });
  return (
    <Dialog
      title={route ? t.changeRoute : t.newRoute}
      onClose={onClose}
      onSubmit={(event) => {
        event.preventDefault();
        if (plan.input) save.mutate(plan.input);
      }}
      changed={plan.changed}
      map={<RoutePlanMap {...planOnMap(plan, language)} near={near} />}
      mapView={foundIn(plan)}
      actions={
        <>
          <Button type="button" variant="secondary" onClick={onClose}>
            {SHARED_TEXTS[language].cancel}
          </Button>
          <Button type="submit" disabled={!plan.input || save.isPending}>
            {t.saveRoute}
          </Button>
        </>
      }
    >
      {route && <p>{t.tripsStay}</p>}
      <RouteFields accessToken={accessToken} plan={plan} />
      <RouteNameField plan={plan} />
      {save.isError && (
        <p className="fp-panel__error" role="alert">
          {t.notSaved}
        </p>
      )}
    </Dialog>
  );
}
