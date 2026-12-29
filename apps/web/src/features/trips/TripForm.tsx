import { useState, type FormEvent } from "react";
import { useQuery } from "@tanstack/react-query";
import { Button } from "@fleetpulse/ui";
import { fetchCustomers } from "../../services/customerService";
import { fetchRoutes } from "../../services/routeService";
import { canUse, pathTypeOf } from "../routes/pathType";
import { EMPTY_DRAFT, pathLabel, type RouteDraft } from "../routes/routeDraft";
import { RoutePlanMap } from "../routes/RoutePlanMap";
import { ANY_CITY, findRoutes } from "../routes/routeSearch";
import { ROUTE_TEXTS } from "../routes/texts";
import { foundIn, planOnMap, useRoutePlan } from "../routes/useRoutePlan";
import { Dialog } from "../shared/Dialog";
import { useLanguage, useTexts } from "../shared/language";
import { SHARED_TEXTS } from "../shared/texts";
import { useVehicleList } from "../vehicles/useVehicleList";
import { TRIP_DIALOG_TEXTS } from "./dialogTexts";
import { planTripError } from "./planTripError";
import { TRIP_TEXTS } from "./texts";
import { savedOnMap } from "./savedOnMap";
import { TripRouteFields, type TripRouteChoice } from "./TripRouteFields";
import type { TripStart } from "./tripStart";
import { useSaveTrip } from "./useSaveTrip";
import { useDetailedLine } from "./useTrips";
import { useTripStarts } from "./useTripStarts";

export interface TripFormProps {
  accessToken: string;
  start: TripStart;
  /** The driver adds a trip to their own vehicle: no vehicles, no customers, and a new route is only for this trip (FTW-334). */
  byDriver?: boolean;
  onClose: () => void;
}

/** The window opens again, empty, when the user plans another trip after this one. */
export function TripForm(props: TripFormProps) {
  const { newTrip } = useTexts(TRIP_TEXTS);
  const [again, setAgain] = useState<{ start: TripStart; added: string; times: number } | null>(null);
  return (
    <TripFields
      key={again?.times ?? 0}
      {...props}
      start={again?.start ?? props.start}
      added={again?.added}
      onAnother={(vehicleId, added) => setAgain({ start: { title: newTrip, vehicleId }, added, times: (again?.times ?? 0) + 1 })}
    />
  );
}

const NO_ROUTE = { origin: null, destination: null, line: [] };

interface TripFieldsProps extends TripFormProps {
  /** The trip that was added before this one. */
  added?: string;
  onAnother: (vehicleId: string, added: string) => void;
}

// View: a trip is one vehicle on one route, with a customer or without one (FTW-330). The same window corrects one (FTW-361).
function TripFields({ accessToken, start, byDriver = false, added, onAnother, onClose }: TripFieldsProps) {
  const [language] = useLanguage();
  const t = TRIP_DIALOG_TEXTS[language];
  const { newRoute } = ROUTE_TEXTS[language];
  const { change } = start;
  const { data: vehicles, rows } = useVehicleList(accessToken);
  const customers = useQuery({ queryKey: ["customers"], queryFn: () => fetchCustomers(accessToken), enabled: !byDriver }).data ?? [];
  const routes = useQuery({ queryKey: ["routes"], queryFn: () => fetchRoutes(accessToken) });
  const [vehicleId, setVehicleId] = useState(start.vehicleId);
  const [customerId, setCustomerId] = useState(start.customerId ?? "");
  const [another, setAnother] = useState(!!added);
  const [initial] = useState<RouteDraft>(() => (change ? { ...EMPTY_DRAFT, origin: change.trip.origin, destination: change.trip.destination } : EMPTY_DRAFT));
  const [route, setRoute] = useState<TripRouteChoice>({
    id: start.routeId ?? undefined,
    reverse: start.reverse ?? false,
    drawing: !start.routeId,
  });

  const vehicle = vehicleId ?? vehicles[0]?.id;
  const saved = findRoutes(routes.data ?? [], ANY_CITY).map(({ route: found }) => found);
  const pathType = pathTypeOf(vehicles.find(({ id }) => id === vehicle));
  // A route that is only for one trip is not in the list, but its trip can be repeated.
  const routeId = route.id ?? (saved.find((other) => canUse(pathType, other)) ?? saved[0])?.id;
  const { last, near, starts } = useTripStarts(accessToken, vehicle, rows, change);
  const plan = useRoutePlan(accessToken, initial, pathType, route.drawing ? starts : []);
  // A vehicle almost never leaves again from the place where it is now, so its route is for one trip.
  const listed = !byDriver && (route.listed ?? (!change && starts.length === 0));
  const line = useDetailedLine(accessToken, change);
  const known = saved.find(({ id }) => id === routeId);
  /** Only the customer changes, so the trip keeps the path that it has. */
  const samePath = !!change && route.drawing && !plan.changed && !listed;
  const save = useSaveTrip(accessToken, change, (path) => (another ? onAnother(vehicle!, path) : onClose()));
  const ready = !!vehicle && (samePath || !!(route.drawing ? plan.input : routeId));

  function chooseVehicle(id: string) {
    setVehicleId(id);
    // The place of the vehicle before is not a good start for this one.
    if (plan.why) plan.change({ origin: null });
  }

  let when = byDriver ? t.youStart : t.driverStarts;
  if (change) when = `${change.list.vehiclePlate} · ${t.change[change.trip.status]}`;
  else if (last) when = t.goesAfter(pathLabel(last.trip));

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!ready) return;
    save.mutate({
      vehicleId: vehicle!,
      customerId: customerId || null,
      drawn: route.drawing && !samePath ? { ...plan.input!, listed } : undefined,
      routeId: route.drawing ? undefined : routeId,
      reverse: !route.drawing && route.reverse,
    });
  }

  return (
    <Dialog
      title={start.title}
      onClose={onClose}
      onSubmit={submit}
      changed={plan.changed}
      map={
        <RoutePlanMap
          {...(route.drawing ? planOnMap(plan, language, samePath ? line : undefined) : known ? savedOnMap(known, route.reverse, language) : NO_ROUTE)}
          near={near}
        />
      }
      mapView={foundIn(plan)}
      actions={
        <>
          <Button type="button" variant="secondary" onClick={onClose}>
            {SHARED_TEXTS[language].cancel}
          </Button>
          <Button type="submit" disabled={!ready || save.isPending}>
            {change ? t.saveChanges : TRIP_TEXTS[language].addTripShort}
          </Button>
        </>
      }
    >
      {added && <p role="status">{t.added(added)}</p>}
      {!byDriver && !change && (
        <label>
          {t.vehicle}
          <select value={vehicle} required onChange={(event) => chooseVehicle(event.target.value)}>
            {vehicles.map(({ id, plate }) => (
              <option key={id} value={id}>
                {plate}
              </option>
            ))}
          </select>
        </label>
      )}
      <p>{when}</p>
      <TripRouteFields accessToken={accessToken} routes={saved} routeId={routeId} pathType={pathType} drawLabel={change ? t.itsRoute : newRoute} canSave={!byDriver} listed={listed} plan={plan} value={route} onChange={setRoute} />
      {!byDriver && (
        <label>
          {t.customer}
          <select value={customerId} onChange={(event) => setCustomerId(event.target.value)}>
            <option value="">{t.noCustomer}</option>
            {customers.map(({ id, name }) => (
              <option key={id} value={id}>
                {name}
              </option>
            ))}
          </select>
        </label>
      )}
      {!change && (
        <label className="fp-panel__check">
          <input type="checkbox" checked={another} onChange={(event) => setAnother(event.target.checked)} />
          {t.another}
        </label>
      )}
      {save.isError && (
        <p className="fp-panel__error" role="alert">
          {planTripError(save.error, language, change && t.notChanged)}
        </p>
      )}
    </Dialog>
  );
}
